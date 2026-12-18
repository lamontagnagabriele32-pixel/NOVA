package dev.nova.devtools;

import dev.nova.compiler.NovaCompiler;
import dev.nova.protocol.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicLong;

/** Compile -> build patch -> send -> report. The IDE plugin and the CLI both use this single entry point. */
public final class ReloadService {
    public enum Kind { COMPILE_ERROR, NO_SESSION, SENT }
    public record Outcome(Kind kind, String message, PatchResult result) {
        public boolean applied() { return kind == Kind.SENT && result.applied(); }
    }
    private static final AtomicLong SEQ = new AtomicLong();

    private ReloadService() {}

    public static Outcome reloadOnce(Project p, int timeoutMs) {
        String src;
        try { src = Files.readString(p.mainFile()); } catch (IOException e) { return new Outcome(Kind.COMPILE_ERROR, "cannot read " + p.mainFile() + ": " + e.getMessage(), null); }
        NovaCompiler.Result r = NovaCompiler.compile(p.mainFile().toString(), src);
        if (!r.ok()) return new Outcome(Kind.COMPILE_ERROR, r.renderDiagnostics(), null);
        String modId = r.generated().className().substring(r.generated().className().indexOf("M_") + 2);
        if (!modId.equals(p.manifest().id()))
            return new Outcome(Kind.COMPILE_ERROR, "mod id in " + p.mainFile().getFileName() + " ('" + modId + "') does not match nova.mod.json ('" + p.manifest().id() + "')\n", null);
        SessionInfo s;
        try { s = SessionInfo.read(p.sessionFile()); }
        catch (IOException e) { return new Outcome(Kind.NO_SESSION, "no running client found (" + p.sessionFile() + " missing or unreadable). Start the client first.", null); }
        long seq = System.currentTimeMillis() * 1000 + SEQ.incrementAndGet() % 1000;
        PatchRequest req = new PatchRequest(seq, modId, r.generated().signature(), r.classes());
        PatchResult res = ReloadClient.send(s, req, timeoutMs);
        return new Outcome(Kind.SENT, res.status() + ": " + res.message(), res);
    }
}
