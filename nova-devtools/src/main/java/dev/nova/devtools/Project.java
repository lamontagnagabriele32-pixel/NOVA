package dev.nova.devtools;

import dev.nova.api.ModManifest;
import java.io.IOException;
import java.nio.file.*;

/** A Nova mod project directory: nova.mod.json + the .nova main file. */
public record Project(Path dir, ModManifest manifest, Path mainFile) {
    public static final class ProjectException extends Exception { public ProjectException(String m) { super(m); } }

    public static Project open(Path dir) throws ProjectException {
        try { dir = dir.toRealPath(); }
        catch (IOException e) { throw new ProjectException("not a Nova project: " + dir + " does not exist or is inaccessible"); }
        Path mf = dir.resolve("nova.mod.json");
        if (!Files.isRegularFile(mf)) throw new ProjectException("not a Nova project: " + mf + " does not exist");
        try {
            ProjectBuild.checkedPath(dir, mf);
            ModManifest m = ModManifest.parse(Files.readString(mf));
            if (m.main() == null) throw new ProjectException(mf + ": this tool needs a 'main' .nova file in the manifest");
            Path source = Path.of(m.main());
            if (source.isAbsolute()) throw new ProjectException(mf + ": main must be relative to the project");
            Path main = dir.resolve(source).normalize();
            ProjectBuild.checkedPath(dir, main);
            if (!main.startsWith(dir.normalize())) throw new ProjectException(mf + ": 'main' must stay inside the project directory");
            if (!Files.isRegularFile(main)) throw new ProjectException(mf + ": main file not found: " + main);
            return new Project(dir, m, main);
        } catch (ModManifest.ManifestException e) { throw new ProjectException(mf + ": " + e.getMessage()); }
        catch (IOException e) { throw new ProjectException("cannot read " + mf + ": " + e.getMessage()); }
    }

    public Path sessionFile() { return dir.resolve(".nova").resolve("session.properties"); }
}
