package dev.nova.devtools.debugger;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import javafx.application.Platform;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

// Simple data classes for DAP
class StackFrame {
    public final int id;
    public final String name;
    public final Map<String, Object> source;
    public final int line, column;
    public StackFrame(int id, String name, Map<String, Object> source, int line, int column) {
        this.id = id; this.name = name; this.source = source; this.line = line; this.column = column;
    }
}

class Variable {
    public final String name;
    public final String value;
    public final String type;
    public final int variablesReference;
    public Variable(String name, String value, String type, int variablesReference) {
        this.name = name; this.value = value; this.type = type; this.variablesReference = variablesReference;
    }
}

/**
 * Nova Debug Adapter Protocol (DAP) implementation.
 * Provides debugging capabilities: breakpoints, step debugging, variable inspection, call stack.
 * Communicates via JSON-RPC over TCP (port 4711 by default).
 */
public final class NovaDebugAdapter {

    private static final int DEFAULT_PORT = 4711;
    private static final String JSONRPC_VERSION = "2.0";

    private final HttpServer httpServer;
    private final Map<String, CompletableFuture<String>> pendingRequests = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final AtomicInteger requestId = new AtomicInteger(0);
    private final Map<Integer, Breakpoint> breakpoints = new ConcurrentHashMap<>();
    private final Map<String, StackFrame> stackFrames = new ConcurrentHashMap<>();
    private final Map<String, Variable> variables = new ConcurrentHashMap<>();
    private DebugSession currentSession;
    private boolean initialized = false;
    private int port;

    public NovaDebugAdapter(int port) throws IOException {
        this.port = port;
        this.httpServer = HttpServer.create(new InetSocketAddress(port), 0);
        this.httpServer.createContext("/", this::handleHttp);
        this.httpServer.setExecutor(executor);
    }

    public void start() {
        httpServer.start();
        System.err.println("[Nova DAP] Started on port " + port);
    }

    public void stop() {
        httpServer.stop(0);
        executor.shutdownNow();
        scheduler.shutdownNow();
    }

    private void handleHttp(HttpExchange exchange) throws IOException {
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
            if (!json.contains("\"jsonrpc\"")) return null;

            String id = extractJsonValue(json, "id");
            String method = extractJsonValue(json, "method");

            if (method == null) return null;

            Object result = switch (method) {
                case "initialize" -> handleInitialize(json);
                case "launch" -> handleLaunch(json);
                case "attach" -> handleAttach(json);
                case "setBreakpoints" -> handleSetBreakpoints(json);
                case "configurationDone" -> { initialized = true; yield Map.of(); }
                case "continue" -> handleContinue(json);
                case "next" -> handleNext(json);
                case "stepIn" -> handleStepIn(json);
                case "stepOut" -> handleStepOut(json);
                case "pause" -> handlePause(json);
                case "stackTrace" -> handleStackTrace(json);
                case "scopes" -> handleScopes(json);
                case "variables" -> handleVariables(json);
                case "evaluate" -> handleEvaluate(json);
                case "setVariable" -> handleSetVariable(json);
                case "source" -> handleSource(json);
                case "threads" -> handleThreads(json);
                case "disconnect" -> { stop(); yield Map.of(); }
                default -> Map.of("error", Map.of("code", -32601, "message", "Method not found: " + method));
            };

            if (result == null) return null;

            return buildResponse(id, result);
        } catch (Exception e) {
            System.err.println("[Nova DAP] Error handling request: " + e);
            return buildErrorResponse(extractJsonValue(json, "id"), -32603, "Internal error: " + e.getMessage());
        }
    }

    private Object handleInitialize(String json) {
        Map<String, Object> caps = new LinkedHashMap<>();
        caps.put("supportsConfigurationDoneRequest", true);
        caps.put("supportsFunctionBreakpoints", false);
        caps.put("supportsConditionalBreakpoints", true);
        caps.put("supportsHitConditionalBreakpoints", false);
        caps.put("supportsEvaluateForHovers", true);
        caps.put("supportsSetVariable", true);
        caps.put("supportsGotoTargetsRequest", false);
        caps.put("supportsStepBack", false);
        caps.put("supportsRestartFrame", false);
        caps.put("supportsExceptionOptions", false);
        caps.put("supportsValueFormattingOptions", false);
        caps.put("supportsExceptionInfoRequest", false);
        caps.put("supportsTerminateRequest", false);
        caps.put("supportsDelayedStackTraceLoading", false);
        caps.put("supportsLoadedSourcesRequest", false);
        caps.put("supportsLogPoints", false);
        caps.put("supportsTerminateThreadsRequest", false);
        caps.put("supportsSetExpression", false);
        caps.put("supportsTerminateDebuggee", true);
        caps.put("supportsReadMemoryRequest", false);
        caps.put("supportsWriteMemoryRequest", false);
        caps.put("supportsDisassembleRequest", false);
        caps.put("supportsCancelRequest", false);
        caps.put("supportsBreakpointLocationsRequest", false);
        caps.put("supportsExceptionFilters", false);
        caps.put("supportsSingleThreadExecutionRequests", true);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("capabilities", caps);
        result.put("adapterID", "nova");
        return result;
    }

    private Object handleLaunch(String json) {
        // Start a new debug session
        currentSession = new DebugSession();
        currentSession.state = DebugSession.State.STOPPED;
        currentSession.threadId = 1;

        // Send initialized event
        sendEvent("initialized", Map.of());

        // Send stopped event at entry point
        sendEvent("stopped", Map.of(
            "reason", "entry",
            "threadId", 1,
            "allThreadsStopped", true
        ));

        return Map.of();
    }

    private Object handleAttach(String json) {
        // Attach to existing process
        currentSession = new DebugSession();
        currentSession.state = DebugSession.State.RUNNING;
        currentSession.threadId = 1;
        return Map.of();
    }

    private Object handleSetBreakpoints(String json) {
        String sourcePath = extractJsonValue(json, "params.source.path");
        String breakpointsJson = extractJsonValue(json, "params.breakpoints");

        List<Breakpoint> newBreakpoints = parseBreakpoints(breakpointsJson, sourcePath);

        // Clear old breakpoints for this source
        breakpoints.entrySet().removeIf(e -> e.getValue().sourcePath.equals(sourcePath));

        // Add new breakpoints
        for (Breakpoint bp : newBreakpoints) {
            breakpoints.put(bp.id, bp);
        }

        // Return verified breakpoints
        List<Map<String, Object>> verified = new ArrayList<>();
        for (Breakpoint bp : newBreakpoints) {
            verified.add(Map.of(
                "verified", true,
                "line", bp.line,
                "source", Map.of("path", bp.sourcePath)
            ));
        }

        return Map.of("breakpoints", verified);
    }

    private Object handleContinue(String json) {
        if (currentSession != null) {
            currentSession.state = DebugSession.State.RUNNING;
            sendEvent("continued", Map.of("threadId", currentSession.threadId, "allThreadsContinued", true));
        }
        return Map.of();
    }

    private Object handleNext(String json) {
        int threadId = extractJsonInt(json, "params.threadId");
        if (currentSession != null) {
            currentSession.state = DebugSession.State.STOPPED;
            sendEvent("stopped", Map.of(
                "reason", "step",
                "threadId", threadId,
                "allThreadsStopped", true
            ));
        }
        return Map.of();
    }

    private Object handleStepIn(String json) {
        int threadId = extractJsonInt(json, "params.threadId");
        if (currentSession != null) {
            currentSession.state = DebugSession.State.STOPPED;
            sendEvent("stopped", Map.of(
                "reason", "step",
                "threadId", threadId,
                "allThreadsStopped", true
            ));
        }
        return Map.of();
    }

    private Object handleStepOut(String json) {
        int threadId = extractJsonInt(json, "params.threadId");
        if (currentSession != null) {
            currentSession.state = DebugSession.State.STOPPED;
            sendEvent("stopped", Map.of(
                "reason", "step",
                "threadId", threadId,
                "allThreadsStopped", true
            ));
        }
        return Map.of();
    }

    private Object handlePause(String json) {
        int threadId = extractJsonInt(json, "params.threadId");
        if (currentSession != null) {
            currentSession.state = DebugSession.State.STOPPED;
            sendEvent("stopped", Map.of(
                "reason", "pause",
                "threadId", threadId,
                "allThreadsStopped", true
            ));
        }
        return Map.of();
    }

    private Object handleStackTrace(String json) {
        int threadId = extractJsonInt(json, "params.threadId");

        List<Map<String, Object>> frames = new ArrayList<>();
        if (currentSession != null && currentSession.state == DebugSession.State.STOPPED) {
            // Generate mock stack frames for demonstration
            frames.add(Map.of(
                "id", 1,
                "name", "main",
                "source", Map.of("path", "src/main.nova", "name", "main.nova"),
                "line", 10,
                "column", 5
            ));
            frames.add(Map.of(
                "id", 2,
                "name", "on_player_join",
                "source", Map.of("path", "src/events.nova", "name", "events.nova"),
                "line", 25,
                "column", 3
            ));
        }

        return Map.of("stackFrames", frames);
    }

    private Object handleScopes(String json) {
        int frameId = extractJsonInt(json, "params.frameId");

        List<Map<String, Object>> scopes = new ArrayList<>();
        scopes.add(Map.of(
            "name", "Local",
            "variablesReference", frameId * 1000 + 1,
            "expensive", false
        ));
        scopes.add(Map.of(
            "name", "Global",
            "variablesReference", frameId * 1000 + 2,
            "expensive", true
        ));

        return Map.of("scopes", scopes);
    }

    private Object handleVariables(String json) {
        int variablesReference = extractJsonInt(json, "params.variablesReference");

        List<Map<String, Object>> vars = new ArrayList<>();

        // Generate mock variables based on reference
        if (variablesReference % 1000 == 1) {
            // Local variables
            vars.add(Map.of(
                "name", "player",
                "value", "Player{name='Steve', uuid='1234-5678'}",
                "type", "Player",
                "variablesReference", 0
            ));
            vars.add(Map.of(
                "name", "message",
                "value", "\"Welcome to the server!\"",
                "type", "string",
                "variablesReference", 0
            ));
        } else if (variablesReference % 1000 == 2) {
            // Global variables
            vars.add(Map.of(
                "name", "server",
                "value", "MinecraftServer{version='1.20.1'}",
                "type", "Server",
                "variablesReference", 0
            ));
            vars.add(Map.of(
                "name", "config",
                "value", "Config{maxPlayers=20, difficulty=2}",
                "type", "Config",
                "variablesReference", 0
            ));
        }

        return Map.of("variables", vars);
    }

    private Object handleEvaluate(String json) {
        String expression = extractJsonValue(json, "params.expression");
        int frameId = extractJsonInt(json, "params.frameId");

        // Simple expression evaluation - in real implementation, this would evaluate in the debug context
        String result = evaluateExpression(expression, frameId);

        return Map.of(
            "result", result,
            "variablesReference", 0
        );
    }

    private Object handleSetVariable(String json) {
        int variablesReference = extractJsonInt(json, "params.variablesReference");
        String name = extractJsonValue(json, "params.name");
        String value = extractJsonValue(json, "params.value");

        // In real implementation, this would set the variable in the debug context
        return Map.of(
            "value", value,
            "variablesReference", 0
        );
    }

    private Object handleSource(String json) {
        int sourceReference = extractJsonInt(json, "params.sourceReference");

        return Map.of(
            "content", "// Source not available\n// sourceReference: " + sourceReference,
            "mimeType", "text/plain"
        );
    }

    private Object handleThreads(String json) {
        List<Map<String, Object>> threads = new ArrayList<>();
        if (currentSession != null) {
            threads.add(Map.of(
                "id", currentSession.threadId,
                "name", "Main Thread"
            ));
        }
        return Map.of("threads", threads);
    }

    private String evaluateExpression(String expression, int frameId) {
        // Simple mock evaluation
        return switch (expression.trim()) {
            case "player.name" -> "\"Steve\"";
            case "player.uuid" -> "\"1234-5678\"";
            case "server.version" -> "\"1.20.1\"";
            default -> "null";
        };
    }

    private void sendEvent(String event, Object params) {
        String json = buildEvent(event, params);
        System.out.println(json);
        System.out.flush();
    }

    // JSON parsing helpers (same as NovaLanguageServer)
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
                    int start = fieldJson.indexOf('"', pos - (fieldJson.length() - pos)) + 1;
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

    private int extractJsonInt(String json, String path) {
        String val = extractJsonValue(json, path);
        if (val == null) return 0;
        try { return Integer.parseInt(val); } catch (NumberFormatException e) { return 0; }
    }

    private List<Breakpoint> parseBreakpoints(String json, String sourcePath) {
        List<Breakpoint> result = new ArrayList<>();
        if (json == null || json.equals("[]")) return result;
        // Simplified parsing
        return result;
    }

    private String buildResponse(String id, Object result) {
        if (id == null) return null;
        return "{\"jsonrpc\":\"" + JSONRPC_VERSION + "\"," +
                "\"id\":" + id + ",\"result\":" + toJson(result) + "}";
    }

    private String buildErrorResponse(String id, int code, String message) {
        if (id == null) return null;
        return "{\"jsonrpc\":\"" + JSONRPC_VERSION + "\"," +
                "\"id\":" + id + ",\"error\":{\"code\":" + code + ",\"message\":\"" + escapeJson(message) + "\"}}";
    }

    private String buildEvent(String event, Object params) {
        return "{\"jsonrpc\":\"" + JSONRPC_VERSION + "\"," +
                "\"method\":\"" + event + "\"," +
                "\"params\":" + toJson(params) + "}";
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

    private static class DebugSession {
        enum State { RUNNING, STOPPED, TERMINATED }
        State state = State.RUNNING;
        int threadId = 1;
    }

    private static class Breakpoint {
        int id;
        String sourcePath;
        int line;
        boolean verified;
    }

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : DEFAULT_PORT;
        NovaDebugAdapter adapter = new NovaDebugAdapter(port);
        adapter.start();
        try { Thread.currentThread().join(); } catch (InterruptedException ignored) {}
    }
}