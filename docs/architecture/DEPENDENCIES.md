# Dependencies and licenses

| Dependency | Declaration and distribution scope | License to verify for shipped files |
| --- | --- | --- |
| ASM modules at 9.7 | Adapter Gradle build and Windows build cache | BSD-3-Clause |
| Gson 2.10.1 | Runtime Gradle build and Windows build cache | Apache-2.0 |
| OpenJFX 21.0.4 | Windows development tool build | GPL-2.0 with Classpath Exception, and component notices |
| Gradle wrapper 8.5 | Wrapper code and configured binary distribution | Apache-2.0 |
| Rust Studio workspace | `Cargo.toml` and `Cargo.lock` contain direct and resolved dependencies | Collect per-crate licenses and notices for the exact build |
| JDK and runtime bundles | Use a separately installed JDK 17 for source evaluation | Verify the vendor’s license and included legal notices before bundling |
| Minecraft game files and libraries | Fetched separately through Mojang metadata | Record rights per file and keep them out of Nova artifacts |

Use `gradlew :nova-adapter:dependencies` and `gradlew :nova-runtime:dependencies` for Java resolution and `cargo metadata --locked --format-version 1` from the Rust workspace for crate metadata. This inventory covers direct core dependencies and identifies bundled areas needing review. The root [MIT license](../../LICENSE) applies to Nova’s own files.
