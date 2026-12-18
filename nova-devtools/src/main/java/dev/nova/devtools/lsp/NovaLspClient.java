package dev.nova.devtools.lsp;

import dev.nova.devtools.editor.NovaSyntaxEditor;
import javafx.application.Platform;
import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * LSP Client for connecting Nova Studio editor to Nova Language Server.
 * Handles JSON-RPC communication over stdio or TCP.
 */
public class NovaLspClient {

    private static final String JSONRPC_VERSION = "2.0";

    private final NovaSyntaxEditor editor;
    private final String fileUri;
    private final Map<String, CompletableFuture<String>> pendingRequests = new ConcurrentHashMap<>();
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

    private Process serverProcess;
    private BufferedWriter serverOut;
    private BufferedReader serverIn;
    private Socket tcpSocket;
    private int requestId = 0;
    private boolean initialized = false;
    private boolean shutdown = false;

    // Callbacks
    private Consumer<List<Diagnostic>> diagnosticsHandler;
    private Consumer<HoverInfo> hoverHandler;
    private Consumer<List<CompletionItem>> completionHandler;
    private Consumer<List<Location>> definitionHandler;
    private Consumer<List<DocumentSymbol>> documentSymbolHandler;

    public NovaLspClient(NovaSyntaxEditor editor, String filePath) {
        this.editor = editor;
        this.fileUri = Paths.get(filePath).toUri().toString();
    }

    public void startStdio(String serverJar) {
        ioExecutor.submit(() -> {
            try {
                ProcessBuilder pb = new ProcessBuilder("java", "-jar", serverJar);
                pb.redirectErrorStream(true);
                serverProcess = pb.start();

                serverOut = new BufferedWriter(new OutputStreamWriter(serverProcess.getOutputStream(), StandardCharsets.UTF_8));
                serverIn = new BufferedReader(new InputStreamReader(serverProcess.getInputStream(), StandardCharsets.UTF_8));

                // Start reading responses
                readLoop();

                // Initialize
                initialize();

            } catch (IOException e) {
                System.err.println("[LSP Client] Failed to start server: " + e);
            }
        });
    }

    public void startTcp(int port) {
        ioExecutor.submit(() -> {
            try {
                tcpSocket = new Socket("localhost", port);
                serverOut = new BufferedWriter(new OutputStreamWriter(tcpSocket.getOutputStream(), StandardCharsets.UTF_8));
                serverIn = new BufferedReader(new InputStreamReader(tcpSocket.getInputStream(), StandardCharsets.UTF_8));

                readLoop();
                initialize();

            } catch (IOException e) {
                System.err.println("[LSP Client] Failed to connect to TCP server: " + e);
            }
        });
    }

    private void initialize() {
        sendRequest("initialize", Map.of(
            "processId", ProcessHandle.current().pid(),
            "rootUri", fileUri.substring(0, fileUri.lastIndexOf('/') + 1),
            "capabilities", Map.of(
                "textDocument", Map.of(
                    "synchronization", Map.of("didSave", true),
                    "hover", Map.of("dynamicRegistration", true),
                    "completion", Map.of("dynamicRegistration", true, "completionItem", Map.of("snippetSupport", true)),
                    "definition", Map.of("dynamicRegistration", true),
                    "documentSymbol", Map.of("dynamicRegistration", true),
                    "diagnostic", Map.of("dynamicRegistration", true)
                ),
                "workspace", Map.of()
            )
        ), result -> {
            initialized = true;
            // Send initialized notification
            sendNotification("initialized", Map.of());
            // Notify server we opened the document
            didOpen();
        });
    }

    private void readLoop() {
        try {
            String line;
            StringBuilder headers = new StringBuilder();
            int contentLength = 0;

            while (!shutdown && (line = serverIn.readLine()) != null) {
                if (line.isEmpty()) {
                    // End of headers, read body
                    if (contentLength > 0) {
                        char[] body = new char[contentLength];
                        serverIn.read(body, 0, contentLength);
                        String json = new String(body);
                        handleResponse(json);
                    }
                    headers.setLength(0);
                    contentLength = 0;
                } else if (line.startsWith("Content-Length: ")) {
                    contentLength = Integer.parseInt(line.substring("Content-Length: ".length()).trim());
                }
            }
        } catch (IOException e) {
            if (!shutdown) System.err.println("[LSP Client] Read error: " + e);
        }
    }

    private void handleResponse(String json) {
        // Parse JSON-RPC response
        String id = extractJsonValue(json, "id");
        String method = extractJsonValue(json, "method");

        if (method != null) {
            // Notification from server
            handleNotification(method, json);
        } else if (id != null) {
            // Response to our request
            CompletableFuture<String> future = pendingRequests.remove(id);
            if (future != null) {
                future.complete(json);
            }
        }
    }

    private void handleNotification(String method, String json) {
        switch (method) {
            case "textDocument/publishDiagnostics" -> {
                String uri = extractJsonValue(json, "params.uri");
                String diagnosticsJson = extractJsonValue(json, "params.diagnostics");
                if (diagnosticsHandler != null) {
                    List<Diagnostic> diagnostics = parseDiagnostics(diagnosticsJson);
                    Platform.runLater(() -> diagnosticsHandler.accept(diagnostics));
                }
            }
            case "window/showMessage" -> {
                // Could show message to user
            }
            case "window/logMessage" -> {
                // Log message
            }
        }
    }

    private void didOpen() {
        sendNotification("textDocument/didOpen", Map.of(
            "textDocument", Map.of(
                "uri", fileUri,
                "languageId", "nova",
                "version", 1,
                "text", editor.getText()
            )
        ));
    }

    public void didChange(String text, int version) {
        if (!initialized) return;
        sendNotification("textDocument/didChange", Map.of(
            "textDocument", Map.of(
                "uri", fileUri,
                "version", version
            ),
            "contentChanges", List.of(Map.of("text", text))
        ));
    }

    public void didClose() {
        if (!initialized) return;
        sendNotification("textDocument/didClose", Map.of(
            "textDocument", Map.of("uri", fileUri)
        ));
    }

    public void didSave() {
        if (!initialized) return;
        sendNotification("textDocument/didSave", Map.of(
            "textDocument", Map.of("uri", fileUri)
        ));
    }

    public void requestHover(int line, int character, Consumer<HoverInfo> handler) {
        if (!initialized) { handler.accept(null); return; }
        this.hoverHandler = handler;
        sendRequest("textDocument/hover", Map.of(
            "textDocument", Map.of("uri", fileUri),
            "position", Map.of("line", line, "character", character)
        ), result -> {
            HoverInfo info = parseHover(result);
            Platform.runLater(() -> handler.accept(info));
        });
    }

    public void requestCompletion(int line, int character, Consumer<List<CompletionItem>> handler) {
        if (!initialized) { handler.accept(List.of()); return; }
        this.completionHandler = handler;
        sendRequest("textDocument/completion", Map.of(
            "textDocument", Map.of("uri", fileUri),
            "position", Map.of("line", line, "character", character)
        ), result -> {
            List<CompletionItem> items = parseCompletions(result);
            Platform.runLater(() -> handler.accept(items));
        });
    }

    public void requestDefinition(int line, int character, Consumer<List<Location>> handler) {
        if (!initialized) { handler.accept(List.of()); return; }
        this.definitionHandler = handler;
        sendRequest("textDocument/definition", Map.of(
            "textDocument", Map.of("uri", fileUri),
            "position", Map.of("line", line, "character", character)
        ), result -> {
            List<Location> locs = parseLocations(result);
            Platform.runLater(() -> handler.accept(locs));
        });
    }

    public void requestDocumentSymbols(Consumer<List<DocumentSymbol>> handler) {
        if (!initialized) { handler.accept(List.of()); return; }
        this.documentSymbolHandler = handler;
        sendRequest("textDocument/documentSymbol", Map.of(
            "textDocument", Map.of("uri", fileUri)
        ), result -> {
            List<DocumentSymbol> symbols = parseDocumentSymbols(result);
            Platform.runLater(() -> handler.accept(symbols));
        });
    }

    public void setDiagnosticsHandler(Consumer<List<Diagnostic>> handler) {
        this.diagnosticsHandler = handler;
    }

    public void shutdown() {
        shutdown = true;
        if (initialized) {
            sendRequest("shutdown", Map.of(), result -> {
                sendNotification("exit", Map.of());
                cleanup();
            });
        } else {
            cleanup();
        }
    }

    private void cleanup() {
        try {
            if (serverOut != null) serverOut.close();
            if (serverIn != null) serverIn.close();
            if (tcpSocket != null) tcpSocket.close();
            if (serverProcess != null) serverProcess.destroy();
        } catch (IOException e) {
            // Ignore
        }
        ioExecutor.shutdownNow();
        scheduler.shutdownNow();
    }

    private void sendRequest(String method, Object params, Consumer<String> callback) {
        String id = String.valueOf(++requestId);
        String json = buildRequest(id, method, params);
        CompletableFuture<String> future = new CompletableFuture<>();
        pendingRequests.put(id, future);
        future.thenAccept(callback);
        writeJson(json);
    }

    private void sendNotification(String method, Object params) {
        String json = buildNotification(method, params);
        writeJson(json);
    }

    private void writeJson(String json) {
        try {
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            String header = "Content-Length: " + bytes.length + "\r\n\r\n";
            serverOut.write(header);
            serverOut.write(json);
            serverOut.flush();
        } catch (IOException e) {
            System.err.println("[LSP Client] Write error: " + e);
        }
    }

    private String buildRequest(String id, String method, Object params) {
        return "{\"jsonrpc\":\"" + JSONRPC_VERSION + "\"," +
                "\"id\":" + id + "," +
                "\"method\":\"" + method + "\"," +
                "\"params\":" + toJson(params) + "}";
    }

    private String buildNotification(String method, Object params) {
        return "{\"jsonrpc\":\"" + JSONRPC_VERSION + "\"," +
                "\"method\":\"" + method + "\"," +
                "\"params\":" + toJson(params) + "}";
    }

    // JSON parsing helpers (simplified)
    private String extractJsonValue(String json, String path) {
        String[] parts = path.split("\\.");
        String current = json;
        for (String part : parts) {
            if (part.contains("[")) {
                String key = part.substring(0, part.indexOf('['));
                int index = Integer.parseInt(part.substring(part.indexOf('[') + 1, part.indexOf(']')));
                current = extractArrayElement(current, key, index);
            } else {
                current = extractObjectField(current, part);
            }
            if (current == null) return null;
        }
        return current;
    }

    private String extractObjectField(String json, String field) {
        String pattern = "\"" + field + "\"\\s*:\\s*";
        int idx = json.indexOf(pattern);
        if (idx < 0) return null;
        idx += pattern.length();
        return extractJsonValueAt(json, idx);
    }

    private String extractArrayElement(String json, String arrayField, int index) {
        String fieldJson = extractObjectField(json, arrayField);
        if (fieldJson == null || !fieldJson.startsWith("[")) return null;
        int count = 0;
        int pos = 1;
        while (pos < fieldJson.length() && count <= index) {
            if (fieldJson.charAt(pos) == '"') {
                pos = skipString(fieldJson, pos + 1);
                if (count == index) {
                    // Extract the string value
                    int start = fieldJson.indexOf('"', pos - (fieldJson.length() - pos)) + 1;
                    // This is simplified - in production use a JSON library
                    return fieldJson.substring(start, pos - 1);
                }
                count++;
            }
            pos++;
        }
        return null;
    }

    private int skipString(String s, int start) {
        for (int i = start; i < s.length(); i++) {
            if (s.charAt(i) == '"' && (i == 0 || s.charAt(i-1) != '\\')) return i + 1;
        }
        return s.length();
    }

    private String extractJsonValueAt(String json, int start) {
        if (start >= json.length()) return null;
        char c = json.charAt(start);
        if (c == '"') {
            int end = skipString(json, start + 1);
            return json.substring(start + 1, end - 1);
        } else if (c == '{' || c == '[') {
            int depth = 1;
            for (int i = start + 1; i < json.length(); i++) {
                if (json.charAt(i) == c) depth++;
                else if ((c == '{' && json.charAt(i) == '}') || (c == '[' && json.charAt(i) == ']')) {
                    depth--;
                    if (depth == 0) return json.substring(start, i + 1);
                }
            }
        } else {
            int end = start;
            while (end < json.length() && " \t\r\n,}]".indexOf(json.charAt(end)) < 0) end++;
            return json.substring(start, end).trim();
        }
        return null;
    }

    private List<Diagnostic> parseDiagnostics(String json) {
        // Simplified parsing - in production use a JSON library
        List<Diagnostic> diagnostics = new ArrayList<>();
        return diagnostics;
    }

    private HoverInfo parseHover(String json) {
        String contents = extractJsonValue(json, "result.contents.value");
        if (contents == null) return null;
        return new HoverInfo(contents);
    }

    private List<CompletionItem> parseCompletions(String json) {
        // Parse completion items from JSON
        return List.of();
    }

    private List<Location> parseLocations(String json) {
        return List.of();
    }

    private List<DocumentSymbol> parseDocumentSymbols(String json) {
        return List.of();
    }

    private String toJson(Object obj) {
        if (obj == null) return "null";
        if (obj instanceof String) return "\"" + escapeJson((String) obj) + "\"";
        if (obj instanceof Number || obj instanceof Boolean) return obj.toString();
        if (obj instanceof List) {
            List<?> list = (List<?>) obj;
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append(toJson(list.get(i)));
            }
            return sb.append("]").toString();
        }
        if (obj instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) obj;
            StringBuilder sb = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (!first) sb.append(",");
                first = false;
                sb.append("\"").append(escapeJson(e.getKey().toString())).append("\":");
                sb.append(toJson(e.getValue()));
            }
            return sb.append("}").toString();
        }
        return "{}";
    }

    private String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
    }

    // Data classes
    public static class Diagnostic {
        public final int line, column, endLine, endColumn;
        public final int severity; // 1=Error, 2=Warning, 3=Info, 4=Hint
        public final String message;
        public final String code;
        public final String source;

        public Diagnostic(int line, int column, int endLine, int endColumn, int severity, String message, String code, String source) {
            this.line = line; this.column = column; this.endLine = endLine; this.endColumn = endColumn;
            this.severity = severity; this.message = message; this.code = code; this.source = source;
        }
    }

    public static class HoverInfo {
        public final String markdown;
        public HoverInfo(String markdown) { this.markdown = markdown; }
    }

    public static class CompletionItem {
        public final String label;
        public final String detail;
        public final int kind;
        public final String insertText;
        public CompletionItem(String label, String detail, int kind, String insertText) {
            this.label = label; this.detail = detail; this.kind = kind; this.insertText = insertText;
        }
    }

    public static class Location {
        public final String uri;
        public final int startLine, startColumn, endLine, endColumn;
        public Location(String uri, int sl, int sc, int el, int ec) {
            this.uri = uri; this.startLine = sl; this.startColumn = sc; this.endLine = el; this.endColumn = ec;
        }
    }

    public static class DocumentSymbol {
        public final String name;
        public final String detail;
        public final int kind;
        public final int startLine, startColumn, endLine, endColumn;
        public final List<DocumentSymbol> children;
        public DocumentSymbol(String name, String detail, int kind, int sl, int sc, int el, int ec, List<DocumentSymbol> children) {
            this.name = name; this.detail = detail; this.kind = kind;
            this.startLine = sl; this.startColumn = sc; this.endLine = el; this.endColumn = ec;
            this.children = children;
        }
    }
}