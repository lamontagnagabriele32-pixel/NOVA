package dev.nova.runtime;

import dev.nova.api.*;
import dev.nova.compiler.NovaCompiler;
import dev.nova.protocol.*;
import dev.nova.testkit.T;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static dev.nova.testkit.T.*;

/** Core runtime tests (no devtools dependency). */
public class RuntimeTests {
    static ModManifest mf(String id, String ver, String... deps) throws Exception {
        StringBuilder d = new StringBuilder();
        for (String s : deps) { String[] p = s.split("@"); d.append(d.length() == 0 ? "" : ",").append("{\"id\":\"").append(p[0]).append("\",\"version\":\"").append(p.length > 1 ? p[1] : "*").append("\"}"); }
        return ModManifest.parse("{\"id\":\"" + id + "\",\"version\":\"" + ver + "\",\"novaVersion\":\"^0.1.0\",\"main\":\"m.nova\",\"dependencies\":[" + d + "]}");
    }
    static String prog(String body) { return "mod \"live\" { name = \"L\" version = \"1.0.0\" }\n" + body; }
    static Map<String, byte[]> classes(String src) {
        NovaCompiler.Result r = NovaCompiler.compile("t.nova", src);
        yes(r.ok(), r.renderDiagnostics());
        return r.classes();
    }
    static NovaProgram instantiate(Map<String, byte[]> c) throws Exception { return dev.nova.testkit.Loaders.instantiate(c); }
    static PatchRequest patch(long seq, String src) {
        NovaCompiler.Result r = NovaCompiler.compile("t.nova", src);
        return new PatchRequest(seq, "live", r.generated().signature(), r.classes());
    }
    static String sig(String src) { return NovaCompiler.compile("t.nova", src).generated().signature(); }

    public static void main(String[] args) throws Exception {
        test("content descriptors retain values and operation order", () -> {
            Version v = Version.parse("1.2.0");
            var pack = ContentPack.builder().id("gems").name("Gems").version(v)
                    .description("A test pack").dependency("base")
                    .entry("item", "ruby", Map.of("name", "Ruby")).build();
            eq("Ruby", pack.entries().get("ruby").properties().get("name"));
            eq(List.of("base"), pack.dependencies());
            var patch = ContentUpdate.builder().id("polish").version(v).targetPackId(pack.id())
                    .add("item", "opal", Map.of()).modify("item", "ruby", Map.of("name","Gem"))
                    .remove("item", "opal").build();
            eq(ContentUpdate.UpdateOperation.Type.MODIFY, patch.operations().get(1).type());
            eq("ruby", patch.operations().get(1).entryId());
            throwsEx(IllegalArgumentException.class, () -> ContentPack.builder().build());
            throwsEx(IllegalArgumentException.class, () -> ContentUpdate.builder().build());
        });
        test("Java event payloads preserve typed data and cancellation", () -> {
            NovaPlayer player = new NovaPlayer() {
                public String name() { return "test"; }
                public double health() { return 12; }
                public void sendMessage(String message) { throw new UnsupportedOperationException(); }
                public void heal(double amount) { throw new UnsupportedOperationException(); }
            };
            var position = new BlockPos(1,2,3).offset(0,1,0);
            eq(3, new BlockEvent("place", position, "stone").pos().y());
            eq(player, new PlayerEvent("join", player).player());
            eq("item", new ItemEvent("use", "item", player).itemId());
            eq("mob", new EntityEvent("spawn", "mob", player).entityId());
            eq("menu", new ScreenEvent("open","menu",player).screenClass());
            eq(10L, new TickEvent("tick",10L,1).tickTime());
            ChatEvent chat = new ChatEvent("chat",player,"hello");
            chat.setModifiedMessage("hi");
            eq("hi", chat.modifiedMessage());
            Event data = new SimpleEvent("demo", Map.of("key","value"));
            data.setCancelled(true);
            yes(data.isCancelled(), "cancelled flag");
            eq("value", data.get("key", String.class));
            eq(null, data.get("key", Integer.class));
        });
        test("event subscriptions survive reentry, cancellation and repeated callbacks", () -> {
            EventBus bus = EventBus.getInstance();
            List<String> seen = new ArrayList<>();
            java.util.function.Consumer<Event> listener = e -> seen.add("regular");
            var first = bus.subscribe("probe", listener);
            var second = bus.subscribe("probe", listener);
            first.cancel();
            first.cancel();
            bus.subscribeOnce("probe", e -> {
                seen.add("once");
                bus.subscribeOnce("probe", nested -> seen.add("nested"));
                bus.fire("probe", "again");
            });
            bus.fire("probe", "start");
            eq(List.of("regular", "once", "regular", "nested"), seen);
            second.cancel();
            eq(0, bus.listenerCount("probe"));
        });
        test("directory mod config rejects invalid, oversized and nested data", () -> {
            Path root = Files.createTempDirectory("nova-config");
            Path config = root.resolve("config.json");
            try {
                var ctx = new ModContext(mf("settings", "1.0.0"), new ProgramHost(s -> {}), root);
                eq(Map.of(), ctx.configuration());
                Files.writeString(config, "{\"enabled\":true}");
                eq(true, ctx.configuration().get("enabled"));
                for (String invalid : List.of("[]", "{\"n\":01}", "{\"n\":1e900}", "[".repeat(150), " ".repeat(1048577))) {
                    Files.writeString(config, invalid);
                    throwsEx(IOException.class, ctx::configuration);
                }
            } finally { Files.deleteIfExists(config); Files.delete(root); }
        });
        test("failed initialization rolls back installed program", () -> {
            ProgramHost host = new ProgramHost(s -> {});
            ModLoader loader = new ModLoader(host, s -> {});
            var program = instantiate(classes(prog("")));
            var mod = new ModLoader.Candidate(mf("live","1.0.0"), null, () -> ctx -> {
                ctx.host().install(program);
                throw new IOException("init failed");
            });
            eq(ModLoader.State.FAILED, loader.loadAll(List.of(mod)).get(0).state());
            yes(host.program("live") == null, "failed program left behind");
            eq(List.of(), loader.shutdown());
        });
        System.out.println("== Versions & manifests ==");
        test("version ordering and ranges", () -> {
            yes(Version.parse("1.2.10").compareTo(Version.parse("1.2.9")) > 0, "numeric compare");
            yes(VersionRange.parse("^1.2.0").contains(Version.parse("1.9.0")), "caret in");
            yes(!VersionRange.parse("^1.2.0").contains(Version.parse("2.0.0")), "caret out");
            yes(!VersionRange.parse("^0.1.0").contains(Version.parse("0.2.0")), "caret 0.x");
            yes(VersionRange.parse(">=1.0.0").contains(Version.parse("7.0.0")), "gte");
            yes(VersionRange.parse("1.0.0").contains(Version.parse("1.0.0")) && !VersionRange.parse("1.0.0").contains(Version.parse("1.0.1")), "exact");
            throwsEx(IllegalArgumentException.class, () -> Version.parse("1.x"));
        });
        test("manifest parses; unknown field, bad id, missing fields are errors", () -> {
            ModManifest m = mf("a_mod", "1.0.0", "b@^1.0.0");
            eq("a_mod", m.id()); eq(1, m.dependencies().size());
            contains(throwsEx(ModManifest.ManifestException.class, () -> ModManifest.parse("{\"id\":\"ab\",\"version\":\"1.0.0\",\"novaVersion\":\"*\",\"main\":\"x\",\"extra\":1}")).getMessage(), "unknown field 'extra'");
            contains(throwsEx(ModManifest.ManifestException.class, () -> ModManifest.parse("{\"id\":\"A\",\"version\":\"1.0.0\",\"novaVersion\":\"*\",\"main\":\"x\"}")).getMessage(), "invalid id");
            contains(throwsEx(ModManifest.ManifestException.class, () -> ModManifest.parse("{\"id\":\"ab\",\"novaVersion\":\"*\",\"main\":\"x\"}")).getMessage(), "missing required field 'version'");
            contains(throwsEx(ModManifest.ManifestException.class, () -> ModManifest.parse("{\"id\":\"ab\",\"version\":\"1.0.0\",\"novaVersion\":\"*\"}")).getMessage(), "'main'");
            contains(throwsEx(ModManifest.ManifestException.class, () -> ModManifest.parse("{bad json")).getMessage(), "invalid JSON");
        });

        System.out.println("== Dependency resolution ==");
        Version RT = new Version(0, 1, 0);
        test("transitive dependencies load first (deterministic order)", () -> {
            var r = DependencyResolver.resolve(List.of(mf("app", "1.0.0", "mid"), mf("mid", "1.0.0", "base"), mf("base", "1.0.0"), mf("other", "1.0.0")), RT);
            yes(r.ok(), r.problems().toString());
            eq(List.of("base", "mid", "app", "other"), r.order().stream().map(ModManifest::id).toList());
        });
        test("circular dependency is detected and the cycle path is reported", () -> {
            var r = DependencyResolver.resolve(List.of(mf("aa", "1.0.0", "bb"), mf("bb", "1.0.0", "cc"), mf("cc", "1.0.0", "aa"), mf("free", "1.0.0")), RT);
            eq("RES005", r.problems().get(0).code()); contains(r.problems().get(0).message(), "aa -> bb -> cc -> aa");
            eq(List.of("free"), r.order().stream().map(ModManifest::id).toList());
        });
        test("missing dependency (RES003) rejects the mod and its dependents (RES006)", () -> {
            var r = DependencyResolver.resolve(List.of(mf("aa", "1.0.0", "ghost"), mf("bb", "1.0.0", "aa")), RT);
            eq(List.of("RES003", "RES006"), r.problems().stream().map(DependencyResolver.Problem::code).toList());
            eq(0, r.order().size());
        });
        test("version conflict (RES004) and incompatible Nova version (RES002), duplicate id (RES001)", () -> {
            var r = DependencyResolver.resolve(List.of(mf("lib", "2.0.0"), mf("app", "1.0.0", "lib@^1.0.0")), RT);
            eq("RES004", r.problems().get(0).code());
            var old = ModManifest.parse("{\"id\":\"oldmod\",\"version\":\"1.0.0\",\"novaVersion\":\">=0.2.0\",\"main\":\"x\"}");
            eq("RES002", DependencyResolver.resolve(List.of(old), RT).problems().get(0).code());
            eq("RES001", DependencyResolver.resolve(List.of(mf("dup", "1.0.0"), mf("dup", "1.1.0")), RT).problems().get(0).code());
        });

        System.out.println("== Loader lifecycle ==");
        test("load order, failure isolation, dependents skipped, reverse-order shutdown", () -> {
            List<String> ev = new ArrayList<>();
            java.util.function.Function<String, java.util.function.Supplier<NovaModule>> f = id -> () -> new NovaModule() {
                public void onLoad(ModContext c) throws Exception { ev.add("load:" + id); if (id.equals("bad")) throw new IllegalStateException("boom"); }
                public void onUnload(ModContext c) throws Exception { ev.add("unload:" + id); if (id.equals("good2")) throw new IllegalStateException("unload boom"); }
            };
            ModLoader.Candidate[] cs = {
                new ModLoader.Candidate(mf("good1", "1.0.0"), null, f.apply("good1")),
                new ModLoader.Candidate(mf("bad", "1.0.0", "good1"), null, f.apply("bad")),
                new ModLoader.Candidate(mf("child", "1.0.0", "bad"), null, f.apply("child")),
                new ModLoader.Candidate(mf("good2", "1.0.0", "good1"), null, f.apply("good2")),
            };
            ModLoader l = new ModLoader(new ProgramHost(s -> {}), s -> {});
            Map<String, ModLoader.State> st = new HashMap<>();
            for (ModLoader.Status s : l.loadAll(List.of(cs))) st.put(s.modId(), s.state());
            eq(ModLoader.State.LOADED, st.get("good1")); eq(ModLoader.State.FAILED, st.get("bad"));
            eq(ModLoader.State.SKIPPED, st.get("child")); eq(ModLoader.State.LOADED, st.get("good2"));
            eq(List.of("load:good1", "load:bad", "load:good2"), ev); // child's entrypoint never runs
            ev.clear();
            l.shutdown();
            eq(List.of("unload:good2", "unload:good1"), ev); // reverse order; good2's failure did not stop good1
        });

        System.out.println("== ProgramHost: in-process live patching ==");
        String V1 = prog("fn msg() -> string { return \"one\" }\non tick(n) { log(msg()) }");
        String V2 = prog("fn msg() -> string { return \"two\" }\non tick(n) { log(msg()) }");
        test("applied patch changes behaviour of the already-installed program", () -> {
            List<String> out = new ArrayList<>(); Nova.setLogSink((m, s) -> out.add(s));
            try {
                ProgramHost h = new ProgramHost(s -> {});
                h.install(instantiate(classes(V1)));
                h.fire("tick", 1);
                var p = h.submitPatch(patch(1, V2));
                h.fire("tick", 2);            // not applied before the safe point
                h.safePoint();
                h.fire("tick", 3);
                eq(List.of("one", "one", "two"), out);
                eq(PatchStatus.APPLIED, p.future().get().status());
            } finally { Nova.setLogSink(null); }
        });
        test("corrupt class bytes are rejected and the old version keeps running", () -> {
            List<String> out = new ArrayList<>(); Nova.setLogSink((m, s) -> out.add(s));
            try {
                ProgramHost h = new ProgramHost(s -> {});
                h.install(instantiate(classes(V1)));
                Map<String, byte[]> bad = new LinkedHashMap<>(classes(V2));
                for (var e : bad.entrySet()) e.setValue(Arrays.copyOf(e.getValue(), e.getValue().length / 2));
                var p = h.submitPatch(new PatchRequest(1, "live", sig(V2), bad));
                h.safePoint(); h.fire("tick", 1);
                eq(PatchStatus.REJECTED, p.future().get().status()); eq(List.of("one"), out);
            } finally { Nova.setLogSink(null); }
        });
        test("patch for another mod / illegal class name / unknown mod are rejected", () -> {
            ProgramHost h = new ProgramHost(s -> {});
            h.install(instantiate(classes(V1)));
            var other = new PatchRequest(1, "live", "", Map.of("java.lang.Evil", new byte[]{1}));
            var p1 = h.submitPatch(other);
            var p2 = h.submitPatch(new PatchRequest(2, "nobody", "", classes(V2)));
            h.safePoint();
            eq(PatchStatus.REJECTED, p1.future().get().status()); contains(p1.future().get().message(), "illegal class name");
            eq(PatchStatus.REJECTED, p2.future().get().status()); contains(p2.future().get().message(), "not loaded");
        });
        test("changing an item requires restart and is NOT applied", () -> {
            List<String> out = new ArrayList<>(); Nova.setLogSink((m, s) -> out.add(s));
            try {
                ProgramHost h = new ProgramHost(s -> {});
                h.install(instantiate(classes(V1)));
                String V3 = V2 + "\nitem gem { name = \"Gem\" }";
                var p = h.submitPatch(patch(1, V3));
                h.safePoint(); h.fire("tick", 1);
                eq(PatchStatus.RESTART_REQUIRED, p.future().get().status());
                // RegistryManager logs are emitted when the patched class is loaded (even if patch is rejected)
                // Filter to just the Nova program logs
                List<String> programLogs = out.stream().filter(s -> !s.contains("[RegistryManager]")).toList();
                eq(List.of("one"), programLogs);
            } finally { Nova.setLogSink(null); }
        });
        test("a throwing handler is isolated (host survives, error logged)", () -> {
            List<String> hostLog = new ArrayList<>();
            ProgramHost h = new ProgramHost(hostLog::add);
            h.install(instantiate(classes(prog("on tick(n) { log(\"\" + (1 / 0)) }"))));
            h.fire("tick", 1);
            yes(hostLog.size() == 1 && hostLog.get(0).contains("ArithmeticException"), hostLog.toString());
        });

        test("an unavailable dependency rejects a long chain once and leaves independent mods loadable", () -> {
            List<ModManifest> graph = new ArrayList<>();
            var version = new Version(1, 0, 0);
            var any = VersionRange.parse("*");
            for (int i = 0; i < 512; i++) {
                String id = String.format(Locale.ROOT, "chain_%04d", i);
                String dependency = String.format(Locale.ROOT, "chain_%04d", i + 1);
                graph.add(new ModManifest(id, version, any, "main.nova", null,
                        List.of(new ModManifest.Dependency(dependency, any))));
            }
            graph.add(mf("independent", "1.0.0"));
            var result = DependencyResolver.resolve(graph, ModLoader.NOVA_VERSION);
            eq(512, result.problems().size());
            eq(511L, result.problems().stream().filter(p -> p.code().equals("RES006")).count());
            eq(List.of("independent"), result.order().stream().map(ModManifest::id).toList());
        });
        test("resource pack reload invalidates cached bytes and retains override order", () -> {
            var resources = ResourceManagerImpl.getInstance();
            Path one = Files.createTempDirectory("nova-resource-one");
            Path two = Files.createTempDirectory("nova-resource-two");
            Path file = Files.createDirectories(one.resolve("assets/resource_mod")).resolve("message.txt");
            Files.writeString(file, "old");
            Path replacement = Files.createDirectories(two.resolve("resources/assets/resource_mod")).resolve("message.txt");
            Files.writeString(replacement, "new");
            try {
                resources.registerMod("resource_mod", one);
                byte[] bytes = resources.getResource("resource_mod", "message.txt").orElseThrow();
                bytes[0] = 0;
                eq("old", new String(resources.getResource("resource_mod", "message.txt").orElseThrow(), java.nio.charset.StandardCharsets.UTF_8));
                resources.registerMod("resource_mod", two);
                eq("new", new String(resources.getResource("resource_mod", "message.txt").orElseThrow(), java.nio.charset.StandardCharsets.UTF_8));
                eq(List.of("message.txt"), resources.listResources("resource_mod", ""));
                eq(replacement.toRealPath().toUri().toURL(), resources.getResourceUrl("resource_mod", "message.txt").orElseThrow());
                yes(resources.getResource("resource_mod", "../unrelated.txt").isEmpty(), "invalid resource path accepted");
                yes(resources.listResources("resource_mod", "..").isEmpty(), "invalid prefix accepted");
            } finally {
                resources.unregisterMod("resource_mod");
                for (Path root : List.of(one, two)) {
                    try (var paths = Files.walk(root)) {
                        for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
                    }
                }
            }
        });
        test("resource JAR lists namespace paths and releases its file on unregister", () -> {
            Path jar = Files.createTempFile("nova-resource-pack", ".jar");
            try (var out = new java.util.jar.JarOutputStream(Files.newOutputStream(jar))) {
                out.putNextEntry(new java.util.jar.JarEntry("assets/as/notes/read me.txt"));
                out.write(65);
                out.closeEntry();
            }
            var resources = ResourceManagerImpl.getInstance();
            try {
                resources.registerModJar("as", jar);
                eq(List.of("notes/read me.txt"), resources.listResources("as", "notes/"));
                var connection = resources.getResourceUrl("as", "notes/read me.txt").orElseThrow().openConnection();
                connection.setUseCaches(false);
                try (var stream = connection.getInputStream()) {
                    eq(65, stream.read());
                }
            } finally {
                resources.unregisterMod("as");
                Files.delete(jar);
            }
        });

        System.exit(T.summary("runtime"));
    }

    static String firstLog(ProgramHost h) throws Exception {
        List<String> out = new ArrayList<>(); Nova.setLogSink((m, s) -> out.add(s));
        try { h.fire("tick", 1); } finally { Nova.setLogSink(null); }
        return out.get(0);
    }
}
