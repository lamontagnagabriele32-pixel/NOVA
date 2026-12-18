package dev.nova.devtools;

import dev.nova.api.ModContext;
import dev.nova.api.NovaProgram;
import dev.nova.compiler.NovaCompiler;
import dev.nova.runtime.NovaModule;
import java.nio.file.Files;
import java.util.Map;

/** Built-in module type: compiles the manifest's 'main' .nova file and installs the resulting program into the host. */
public final class NovaScriptModule implements NovaModule {
    @Override public void onLoad(ModContext ctx) throws Exception {
        java.nio.file.Path main = ctx.root().resolve(ctx.manifest().main()).normalize();
        NovaCompiler.Result r = NovaCompiler.compile(main.toString(), Files.readString(main));
        if (!r.ok()) throw new IllegalStateException("compile errors:\n" + r.renderDiagnostics());
        NovaProgram p = instantiate(r.classes());
        if (!p.modId().equals(ctx.manifest().id()))
            throw new IllegalStateException("mod id '" + p.modId() + "' in " + main.getFileName() + " does not match nova.mod.json id '" + ctx.manifest().id() + "'");
        ctx.host().install(p);
    }

    @Override public void onUnload(ModContext ctx) { ctx.host().uninstall(ctx.manifest().id()); }

    static NovaProgram instantiate(Map<String, byte[]> classes) throws Exception {
        ClassLoader cl = new ClassLoader(NovaProgram.class.getClassLoader()) {
            @Override protected Class<?> findClass(String n) throws ClassNotFoundException {
                byte[] b = classes.get(n);
                if (b == null) throw new ClassNotFoundException(n);
                return defineClass(n, b, 0, b.length);
            }
        };
        for (String n : classes.keySet()) {
            Class<?> c = cl.loadClass(n);
            if (NovaProgram.class.isAssignableFrom(c)) return (NovaProgram) c.getDeclaredConstructor().newInstance();
        }
        throw new IllegalStateException("compiler produced no NovaProgram class");
    }
}
