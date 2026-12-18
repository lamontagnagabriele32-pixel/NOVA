# NOVA Mod Development Kit

The kit bundles the loader, runtime, API, compiler, adapter, CLI, launcher, development host, ASM, Gson, examples and command reference. Use JDK 17 and Minecraft: Java Edition 1.20.1.

1. Compare the ZIP's SHA-256 against a checksum obtained through a trusted channel.
2. Extract into a new directory. Add its `bin` directory to PATH. Linux and macOS can run `chmod +x bin/nova` if their ZIP extractor drops permission bits.
3. Run `nova doctor --verify-mdk` to check the extracted files, then `nova doctor` for diagnostics. Set `JAVA_HOME` to JDK 17 or `NOVA_JAVA` to its Java executable if needed.
4. To update, verify and extract a new archive alongside the old one and switch PATH. If you set `NOVA_HOME`, update it too. Store projects and game files outside the kit.

~~~text
nova create ExampleMod
cd ExampleMod
nova doctor
nova validate
nova build
nova test
nova runClient
~~~

Creation, validation, compilation, project tests and source packaging run locally. For debugging without Minecraft, run `nova devHost` in the project, then `nova reload .` in another terminal. Structural changes can require restarting. Use `nova build --release` for a source candidate.

Use `nova install` for official Mojang game downloads and `nova install --offline` or `nova runClient --offline` for a populated cache. JDK 17 and licensed Minecraft are external prerequisites. The verified game workflow uses an offline development client. The package contains no Minecraft, Forge, JavaFX or JDK binaries. Dedicated servers, automatic updates and binary mod distribution are outside the current contract. `nova test --loader` needs the source checkout.

See CLI reference in `docs/CLI.md` inside the ZIP, [third-party notices](THIRD_PARTY_NOTICES.md) and [project source](https://github.com/lamontagnagabriele32-pixel/NOVA).
