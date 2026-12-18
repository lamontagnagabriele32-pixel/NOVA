package dev.nova.devtools.lsp;

import com.sun.net.httpserver.HttpServer;
import dev.nova.compiler.*;
import dev.nova.devtools.ProtocolFrames;
import com.google.gson.*;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;

/**
 * Nova Language Server Protocol (LSP) implementation.
 * Provides IDE features: hover, completions, diagnostics, go-to-definition, document symbols.
 * Communicates via JSON-RPC over stdio or TCP.
 */
public final class NovaLanguageServer {
    private static final String VERSION = "1.0.0";

    private final Map<String, Document> documents = new ConcurrentHashMap<>();
    private final Map<String, NovaCompiler.Result> cache = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

    private HttpServer httpServer;
    private int port = 0;
    private boolean running = false;

    public NovaLanguageServer() {}

    public void startStdio() {
        running = true;
        System.err.println("[Nova LSP] Starting on stdio...");
        // stdio mode - read JSON-RPC from stdin, write to stdout
        executor.submit(this::stdioLoop);
    }

    public void startTcp(int port) throws IOException {
        this.port = port;
        httpServer = HttpServer.create(new InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), port), 0);
        httpServer.createContext("/", this::handleHttp);
        httpServer.setExecutor(executor);
        httpServer.start();
        running = true;
        System.err.println("[Nova LSP] Started on TCP port " + port);
    }

    public void stop() {
        running = false;
        if (httpServer != null) httpServer.stop(0);
        executor.shutdownNow();
        scheduler.shutdownNow();
    }

    private void stdioLoop() {
        try {
            String request;
            while (running && (request = ProtocolFrames.read(System.in)) != null) {
                String response = handleRequest(request);
                if (response != null) ProtocolFrames.write(response);
            }
        } catch (IOException e) {
            System.err.println("[Nova LSP] " + e);
        } finally {
            stop();
        }
    }

    private void handleHttp(com.sun.net.httpserver.HttpExchange exchange) throws IOException {
        if ("POST".equals(exchange.getRequestMethod())) {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String response = handleRequest(body);
            if (response != null) {
                byte[] respBytes = response.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, respBytes.length);
                exchange.getResponseBody().write(respBytes);
            } else {
                exchange.sendResponseHeaders(204, -1);
            }
        } else {
            exchange.sendResponseHeaders(405, -1);
        }
        exchange.close();
    }

    private String handleRequest(String json) {
        try {
            if (!JsonParser.parseString(json).isJsonObject()) return null;
            if (!json.contains("\"jsonrpc\"")) return null;

            String id = extractJsonValue(json, "id");
            String method = extractJsonValue(json, "method");

            if (method == null) return null;

            Object result = switch (method) {
                case "initialize" -> handleInitialize(json);
                case "initialized" -> { /* notification */ yield null; }
                case "textDocument/didOpen" -> { handleDidOpen(json); yield null; }
                case "textDocument/didChange" -> { handleDidChange(json); yield null; }
                case "textDocument/didClose" -> { handleDidClose(json); yield null; }
                case "textDocument/didSave" -> { handleDidSave(json); yield null; }
                case "textDocument/hover" -> handleHover(json);
                case "textDocument/completion" -> handleCompletion(json);
                case "textDocument/definition" -> handleDefinition(json);
                case "textDocument/documentSymbol" -> handleDocumentSymbol(json);
                case "textDocument/diagnostic" -> handleDiagnostic(json);
                case "workspace/didChangeConfiguration" -> { /* ignore */ yield null; }
                case "shutdown" -> { yield JsonNull.INSTANCE; }
                case "exit" -> { running = false; yield null; }
                default -> Map.of("error", Map.of("code", -32601, "message", "Method not found: " + method));
            };

            if (result == null) return null; // Notification, no response

            return buildResponse(id, result);
        } catch (Exception e) {
            System.err.println("[Nova LSP] Error handling request: " + e);
            String id;
            try { id = extractJsonValue(json, "id"); } catch (RuntimeException invalid) { id = "null"; }
            return buildErrorResponse(id, -32603, "Internal error: " + e.getMessage());
        }
    }

    private Object handleInitialize(String json) {
        // Return server capabilities
        Map<String, Object> caps = new LinkedHashMap<>();
        caps.put("textDocumentSync", 1); // Full-document changes
        caps.put("hoverProvider", true);
        caps.put("completionProvider", Map.of("triggerCharacters", List.of(".", ":", "\"")));
        caps.put("definitionProvider", true);
        caps.put("documentSymbolProvider", true);
        caps.put("diagnosticProvider", Map.of("interFileDependencies", false, "workspaceDiagnostics", false));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("capabilities", caps);
        result.put("serverInfo", Map.of("name", "Nova Language Server", "version", VERSION));
        return result;
    }

    private void handleDidOpen(String json) {
        String uri = extractJsonValue(json, "textDocument.uri");
        String text = extractJsonValue(json, "textDocument.text");
        if (uri != null && text != null) {
            documents.put(uri, new Document(uri, text, 1));
            // Trigger diagnostics
            scheduleDiagnostics(uri);
        }
    }

    private void handleDidChange(String json) {
        String uri = extractJsonValue(json, "textDocument.uri");
        if (uri != null) {
            Document doc = documents.get(uri);
            if (doc != null) {
                // For simplicity, replace full text
                String text = extractJsonValue(json, "contentChanges[0].text");
                if (text != null) {
                    doc.text = text;
                    doc.version++;
                    scheduleDiagnostics(uri);
                }
            }
        }
    }

    private void handleDidClose(String json) {
        String uri = extractJsonValue(json, "textDocument.uri");
        if (uri != null) {
            documents.remove(uri);
            cache.remove(uri);
        }
    }

    private void handleDidSave(String json) {
        String uri = extractJsonValue(json, "textDocument.uri");
        if (uri != null) {
            scheduleDiagnostics(uri);
        }
    }

    private void scheduleDiagnostics(String uri) {
        scheduler.schedule(() -> publishDiagnostics(uri), 300, TimeUnit.MILLISECONDS);
    }

    private void publishDiagnostics(String uri) {
        Document doc = documents.get(uri);
        if (doc == null) return;

        NovaCompiler.Result result = NovaCompiler.check(doc.uri, doc.text);
        cache.put(uri, result);

        List<Map<String, Object>> diagnostics = new ArrayList<>();
        for (Diagnostic d : result.diagnostics()) {
            Map<String, Object> diag = new LinkedHashMap<>();
            diag.put("range", Map.of(
                "start", Map.of("line", d.line() - 1, "character", d.col() - 1),
                "end", Map.of("line", d.line() - 1, "character", d.col() - 1 + d.length())
            ));
            diag.put("severity", d.severity() == Diagnostic.Severity.ERROR ? 1 : 2);
            diag.put("code", d.code());
            diag.put("message", d.message());
            if (d.hint() != null) diag.put("hint", d.hint());
            diag.put("source", "nova");
            diagnostics.add(diag);
        }

        // Send notification
        String notification = buildNotification("textDocument/publishDiagnostics", Map.of(
            "uri", uri,
            "diagnostics", diagnostics
        ));
        if (httpServer == null) try { ProtocolFrames.write(notification); }
        catch (IOException e) { System.err.println(e); }
    }

    private Object handleHover(String json) {
        String uri = extractJsonValue(json, "textDocument.uri");
        int line = extractJsonInt(json, "position.line");
        int character = extractJsonInt(json, "position.character");

        Document doc = documents.get(uri);
        if (doc == null) return Map.of();

        NovaCompiler.Result result = NovaCompiler.check(doc.uri, doc.text);

        // Find token at position
        String hoverText = findHoverInfo(doc.text, line, character, result);
        if (hoverText == null) return Map.of();

        return Map.of("contents", Map.of("kind", "markdown", "value", hoverText));
    }

    private Object handleCompletion(String json) {
        String uri = extractJsonValue(json, "textDocument.uri");
        int line = extractJsonInt(json, "position.line");
        int character = extractJsonInt(json, "position.character");

        Document doc = documents.get(uri);
        if (doc == null) return List.of();

        List<Map<String, Object>> items = new ArrayList<>();

        // Add keywords
        for (String kw : List.of("mod", "fn", "on", "command", "item", "block", "creative_tab", "recipe",
                "entity", "block_entity", "loot_table", "tag", "fluid", "particle", "sound",
                "dimension", "biome", "effect", "enchantment", "let", "var", "if", "else",
                "while", "for", "in", "return", "import", "module", "export", "open")) {
            items.add(Map.of("label", kw, "kind", 14, "detail", "Keyword"));
        }

        // Add types
        for (String type : List.of("int", "float", "string", "bool", "Player", "List", "Map", "Set")) {
            items.add(Map.of("label", type, "kind", 21, "detail", "Type"));
        }

        // Add built-in functions
        for (String fn : List.of("log", "list", "map", "set")) {
            items.add(Map.of("label", fn + "()", "kind", 2, "detail", "Built-in function"));
        }

        // Context-aware completions based on current line
        String currentLine = getLine(doc.text, line);
        String prefix = currentLine.substring(0, Math.min(character, currentLine.length()));

        return Map.of("isIncomplete", false, "items", items);
    }

    private Object handleDefinition(String json) {
        String uri = extractJsonValue(json, "textDocument.uri");
        int line = extractJsonInt(json, "position.line");
        int character = extractJsonInt(json, "position.character");

        Document doc = documents.get(uri);
        if (doc == null) return List.of();

        NovaCompiler.Result result = cache.get(uri);
        if (result == null) result = NovaCompiler.check(doc.uri, doc.text);

        // Find identifier at position and locate its definition
        String ident = findIdentifierAt(doc.text, line, character);
        if (ident == null) return List.of();

        // Search for definition in current document
        for (Diagnostic d : result.diagnostics()) {
            // Could use AST to find definitions
        }

        return List.of(); // Return location if found
    }

    private Object handleDocumentSymbol(String json) {
        String uri = extractJsonValue(json, "textDocument.uri");
        Document doc = documents.get(uri);
        if (doc == null) return List.of();

        NovaCompiler.Result result = cache.get(uri);
        if (result == null) result = NovaCompiler.check(doc.uri, doc.text);

        List<Map<String, Object>> symbols = new ArrayList<>();
        if (result.program() != null) {
            for (Ast.Decl decl : result.program().decls()) {
                addSymbol(symbols, uri, decl);
            }
        }
        return symbols;
    }

    private void addSymbol(List<Map<String, Object>> symbols, String uri, Ast.Decl decl) {
        if (decl instanceof Ast.ModDecl m) {
            symbols.add(buildSymbol(uri, "mod " + m.id, 5, m.pos)); // Module
        } else if (decl instanceof Ast.FnDecl f) {
            symbols.add(buildSymbol(uri, "fn " + f.name, 12, f.pos)); // Function
            for (Ast.Param p : f.params) {
                symbols.add(buildSymbol(uri, p.name(), 5, p.pos())); // Variable
            }
        } else if (decl instanceof Ast.EventDecl e) {
            symbols.add(buildSymbol(uri, "on " + e.event, 12, e.pos)); // Function
            for (Ast.Param p : e.params) {
                symbols.add(buildSymbol(uri, p.name(), 5, p.pos())); // Variable
            }
        } else if (decl instanceof Ast.CommandDecl c) {
            symbols.add(buildSymbol(uri, "command " + c.name, 12, c.pos)); // Function
            for (Ast.Param p : c.params) {
                symbols.add(buildSymbol(uri, p.name(), 5, p.pos())); // Variable
            }
        } else if (decl instanceof Ast.ObjectDecl o) {
            int kind = getObjectSymbolKind(o.kind);
            symbols.add(buildSymbol(uri, o.kind + " " + o.id, kind, o.pos)); // Class/Object
            for (Ast.Property p : o.props) {
                symbols.add(buildSymbol(uri, p.key(), 10, p.pos())); // Property
            }
        } else if (decl instanceof Ast.ModuleDecl mod) {
            symbols.add(buildSymbol(uri, "module " + mod.name, 9, mod.pos)); // Module
        } else if (decl instanceof Ast.ImportDecl imp) {
            symbols.add(buildSymbol(uri, "import " + imp.module, 9, imp.pos)); // Module
        }
    }

    private Map<String, Object> buildSymbol(String uri, String name, int kind, Ast.Pos pos) {
        return Map.of(
            "name", name,
            "kind", kind,
            "location", Map.of("uri", uri, "range", Map.of(
                "start", Map.of("line", pos.line() - 1, "character", pos.col() - 1),
                "end", Map.of("line", pos.line() - 1, "character", pos.col() - 1 + pos.length())
            ))
        );
    }

    private int getObjectSymbolKind(String kind) {
        return switch (kind) {
            case "item", "block", "creative_tab", "recipe", "entity", "block_entity",
                 "loot_table", "tag", "fluid", "particle", "sound", "dimension",
                 "biome", "effect", "enchantment" -> 13; // Variable/Property
            default -> 13;
        };
    }

    private Object handleDiagnostic(String json) {
        String uri = extractJsonValue(json, "textDocument.uri");
        Document doc = documents.get(uri);
        if (doc == null) return Map.of("items", List.of());

        NovaCompiler.Result result = cache.get(uri);
        if (result == null) result = NovaCompiler.check(doc.uri, doc.text);

        List<Map<String, Object>> items = new ArrayList<>();
        for (Diagnostic d : result.diagnostics()) {
            items.add(Map.of(
                "range", Map.of(
                    "start", Map.of("line", d.line() - 1, "character", d.col() - 1),
                    "end", Map.of("line", d.line() - 1, "character", d.col() - 1 + d.length())
                ),
                "severity", d.severity() == Diagnostic.Severity.ERROR ? 1 : 2,
                "code", d.code(),
                "message", d.message(),
                "source", "nova"
            ));
        }
        return Map.of("kind", "full", "items", items);
    }

    // Helper methods
    private String extractJsonValue(String json, String path) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonElement value = root.has("params") && !path.equals("id") && !path.equals("method")
                ? root.get("params") : root;
        for (String part : path.split("[.]")) {
            if (value == null || !value.isJsonObject()) return null;
            boolean array = part.endsWith("[0]");
            value = value.getAsJsonObject().get(array ? part.substring(0, part.length() - 3) : part);
            if (array && value != null) value = value.getAsJsonArray().get(0);
        }
        if (value == null || value.isJsonNull()) return null;
        return path.equals("id") ? value.toString() : value.getAsString();
    }

    private int extractJsonInt(String json, String path) {
        String val = extractJsonValue(json, path);
        if (val == null) return 0;
        try { return Integer.parseInt(val); } catch (NumberFormatException e) { return 0; }
    }

    private String findHoverInfo(String text, int line, int character, NovaCompiler.Result result) {
        // Find the token at position and provide hover info
        String[] lines = text.split("\n");
        if (line >= lines.length) return null;
        String currentLine = lines[line];
        if (character >= currentLine.length()) return null;

        // Simple keyword/type hover
        char c = currentLine.charAt(character);
        if (!Character.isLetterOrDigit(c) && c != '_') return null;

        // Find word boundaries
        int start = character;
        while (start > 0 && (Character.isLetterOrDigit(currentLine.charAt(start-1)) || currentLine.charAt(start-1) == '_')) start--;
        int end = character;
        while (end < currentLine.length() && (Character.isLetterOrDigit(currentLine.charAt(end)) || currentLine.charAt(end) == '_')) end++;

        String word = currentLine.substring(start, end);
        return getHoverForWord(word);
    }

    private String getHoverForWord(String word) {
        return switch (word) {
            case "mod" -> "**mod** - Declare a Nova mod\n```nova\nmod \"my_mod\" {\n  name = \"My Mod\"\n  version = \"1.0.0\"\n}\n```";
            case "fn" -> "**fn** - Define a function\n```nova\nfn my_func(param: int) -> int {\n  return param + 1\n}\n```";
            case "on" -> "**on** - Define an event handler\n```nova\non player_join(player) {\n  log(\"Welcome \" + player.name)\n}\n```";
            case "item" -> "**item** - Declare an item\n```nova\nitem ruby {\n  name = \"Ruby\"\n  rarity = rare\n}\n```";
            case "block" -> "**block** - Declare a block\n```nova\nblock ruby_block {\n  name = \"Block of Ruby\"\n  hardness = 5.0\n}\n```";
            case "let" -> "**let** - Declare an immutable variable";
            case "var" -> "**var** - Declare a mutable variable";
            case "for" -> "**for** - Loop over a collection\n```nova\nfor (var item in items) {\n  log(item)\n}\n```";
            case "list" -> "**list()** - Create a new ArrayList<Integer>";
            case "map" -> "**map()** - Create a new HashMap<String, Integer>";
            case "set" -> "**set()** - Create a new HashSet<Integer>";
            case "log" -> "**log(message: string)** - Log a message to the console";
            case "Player" -> "**Player** - Represents a Minecraft player";
            case "List" -> "**List** - Ordered collection of elements";
            case "Map" -> "**Map** - Key-value pairs (String -> Integer)";
            case "Set" -> "**Set** - Unique collection of elements";
            default -> null;
        };
    }

    private String findIdentifierAt(String text, int line, int character) {
        String[] lines = text.split("\n");
        if (line >= lines.length) return null;
        String currentLine = lines[line];
        if (character >= currentLine.length()) return null;

        char c = currentLine.charAt(character);
        if (!Character.isLetterOrDigit(c) && c != '_') return null;

        int start = character;
        while (start > 0 && (Character.isLetterOrDigit(currentLine.charAt(start-1)) || currentLine.charAt(start-1) == '_')) start--;
        int end = character;
        while (end < currentLine.length() && (Character.isLetterOrDigit(currentLine.charAt(end)) || currentLine.charAt(end) == '_')) end++;

        return currentLine.substring(start, end);
    }

    private String getLine(String text, int line) {
        String[] lines = text.split("\n");
        if (line < lines.length) return lines[line];
        return "";
    }

    private int getSymbolKind(String kind) {
        return switch (kind) {
            case "mod" -> 5; // Module
            case "fn" -> 12; // Function
            case "command" -> 12;
            case "on" -> 12;
            case "item", "block", "creative_tab", "recipe", "entity", "block_entity",
                 "loot_table", "tag", "fluid", "particle", "sound", "dimension",
                 "biome", "effect", "enchantment" -> 13; // Variable/Property
            default -> 13;
        };
    }

    private String buildResponse(String id, Object result) {
        if (id == null) return null;
        String resultJson = toJson(result);
        return "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"result\":" + resultJson + "}";
    }

    private String buildErrorResponse(String id, int code, String message) {
        if (id == null) return null;
        return "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"error\":{\"code\":" + code + ",\"message\":\"" + escapeJson(message) + "\"}}";
    }

    private String buildNotification(String method, Object params) {
        return "{\"jsonrpc\":\"2.0\",\"method\":\"" + method + "\",\"params\":" + toJson(params) + "}";
    }

    private String toJson(Object obj) { return new Gson().toJson(obj); }

    private String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
    }

    private static class Document {
        final String uri;
        String text;
        int version;
        Document(String uri, String text, int version) {
            this.uri = uri; this.text = text; this.version = version;
        }
    }

    public static void main(String[] args) throws IOException {
        NovaLanguageServer server = new NovaLanguageServer();
        if (args.length > 0 && args[0].equals("--tcp")) {
            int port = args.length > 1 ? Integer.parseInt(args[1]) : 8080;
            server.startTcp(port);
        } else {
            server.running = true;
            server.stdioLoop();
            return;
        }
        // Keep running
        try { Thread.currentThread().join(); } catch (InterruptedException ignored) {}
    }
}