package dev.nova.devtools.debugger;

import com.google.gson.*;
import com.sun.jdi.*;
import com.sun.jdi.event.*;
import com.sun.jdi.request.EventRequest;
import dev.nova.devtools.ProtocolFrames;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Local DAP subset for an actual devHost JVM. Only launches the current project. */
public final class HostDebugAdapter implements AutoCloseable {
    private final Gson gson = new Gson();
    private VirtualMachine vm;
    private Process child;
    private ThreadReference stopped;
    private int sequence;

    private void send(JsonObject request, Object body, String error) throws IOException {
        var response = new LinkedHashMap<String,Object>();
        response.put("seq", ++sequence);
        response.put("type", "response");
        response.put("request_seq", request.get("seq"));
        response.put("command", request.get("command"));
        response.put("success", error == null);
        if (error == null) response.put("body", body);
        else response.put("message", error);
        ProtocolFrames.write(gson.toJson(response));
    }

    private void event(String event, Object body) throws IOException {
        ProtocolFrames.write(gson.toJson(Map.of("seq", ++sequence, "type", "event", "event", event, "body", body)));
    }

    private void launch() throws Exception {
        if (child != null) throw new IllegalStateException("Start a new adapter for each launch");
        var connector = Bootstrap.virtualMachineManager().defaultConnector();
        var args = connector.defaultArguments();
        args.get("main").setValue("dev.nova.devtools.NovaCli devHost --ticks 3");
        args.get("options").setValue("-cp \"" + System.getProperty("java.class.path") + "\"");
        vm = connector.launch(args);
        child = vm.process();
        for (var stream : List.of(child.getInputStream(), child.getErrorStream())) {
            Thread pump = new Thread(() -> {
                try (stream) { stream.transferTo(System.err); } catch (IOException ignored) { /* process closed */ }
            });
            pump.setDaemon(true);
            pump.start();
        }
        var entries = vm.eventRequestManager().createMethodEntryRequest();
        entries.addClassFilter("nova_gen.*");
        entries.setSuspendPolicy(EventRequest.SUSPEND_ALL);
        entries.enable();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
        while (System.nanoTime() < deadline) {
            EventSet batch = vm.eventQueue().remove(500);
            if (batch == null) continue;
            for (Event event : batch) {
                if (event instanceof MethodEntryEvent hit && hit.method().name().equals("dispatch")) {
                    stopped = hit.thread();
                    entries.disable();
                    return;
                }
                if (event instanceof VMDeathEvent || event instanceof VMDisconnectEvent)
                    throw new IOException("Host exited before generated dispatch. Check project diagnostics.");
            }
            batch.resume();
        }
        throw new IOException("Timed out waiting for generated dispatch");
    }

    private void run() throws Exception {
        String frame;
        while ((frame = ProtocolFrames.read(System.in)) != null) {
            JsonObject request = JsonParser.parseString(frame).getAsJsonObject();
            String command = request.get("command").getAsString();
            try {
                switch (command) {
                    case "initialize" -> {
                        send(request, Map.of("supportsTerminateRequest", true), null);
                        event("initialized", Map.of());
                    }
                    case "launch" -> {
                        launch();
                        send(request, Map.of(), null);
                        event("stopped", Map.of("reason","entry","threadId",1,"allThreadsStopped",true));
                    }
                    case "threads" -> send(request, Map.of("threads", stopped == null ? List.of() :
                            List.of(Map.of("id",1,"name",stopped.name()))), null);
                    case "stackTrace" -> {
                        if (stopped == null) throw new IllegalStateException("Host is not suspended");
                        var frames = new ArrayList<Object>();
                        for (var frameInfo : stopped.frames()) {
                            var location = frameInfo.location();
                            frames.add(Map.of("id", frames.size() + 1, "line", Math.max(0, location.lineNumber()),
                                "column", 0, "name", location.declaringType().name() + "." + location.method().name()));
                        }
                        send(request, Map.of("stackFrames",frames,"totalFrames",frames.size()), null);
                    }
                    case "continue" -> {
                        if (stopped == null) throw new IllegalStateException("Host is not suspended");
                        stopped = null;
                        vm.resume();
                        if (!child.waitFor(15, TimeUnit.SECONDS)) throw new IOException("Host timed out");
                        if (child.exitValue() != 0) throw new IOException("Host failed with exit " + child.exitValue());
                        send(request, Map.of("allThreadsContinued",true), null);
                        event("terminated", Map.of());
                    }
                    case "disconnect", "terminate" -> { send(request, Map.of(), null); return; }
                    default -> send(request, null, "Unsupported DAP request: " + command);
                }
            } catch (Exception e) {
                send(request, null, e.toString());
                if (command.equals("launch") || command.equals("continue")) return;
            }
        }
    }

    public void close() {
        if (child != null && child.isAlive()) child.destroyForcibly();
    }

    public static void main(String[] args) throws Exception {
        try (HostDebugAdapter adapter = new HostDebugAdapter()) { adapter.run(); }
    }
}
