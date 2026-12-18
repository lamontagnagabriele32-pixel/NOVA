# NOVA loader architecture

![Flow from Nova CLI through launcher and Nova runtime to Minecraft](docs/images/loader-flow.svg)

1. **CLI and compiler** validate project directories and translate Nova source through the lexer, parser, checker and Java backend. The compiler uses the JDK to emit JVM classes.
2. **Launcher** selects Java 17, resolves Minecraft files and constructs a child JVM launch plan. The adapter agent is included on the Windows script build path.
3. **Bootstrap and runtime** initialize the host, read manifests for explicitly selected project directories and load their compiled programs in dependency order. The loader exposes failure statuses and unloads in reverse order. Bootstrap hands off to Minecraft’s main after firing the startup handler.
4. **Adapter** binds version-specific hooks and works with registries and resources. The existence of a hook does not establish in-game behavior.
5. **Developer tools** provide an offline simulated host and a local authenticated reload protocol. Studio and IntelliJ tooling have independent verification needs.

See the [technical baseline](docs/architecture/BASELINE.md) and [current API surfaces](docs/api/README.md).
