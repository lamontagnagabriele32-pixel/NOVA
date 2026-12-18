# NOVA API guide

| Area | Source and current scope |
| --- | --- |
| Modules and lifecycle | [NovaModule](../../nova-runtime/src/main/java/dev/nova/runtime/NovaModule.java) defines `onLoad` and `onUnload`. The normal game path uses [PrecompiledModModule](../../nova-runtime/src/main/java/dev/nova/runtime/PrecompiledModModule.java). |
| Runtime context | [ModContext](../../nova-api/src/main/java/dev/nova/api/ModContext.java) exposes the manifest, program host, root, event bus and resources. |
| Events | [ProgramHost](../../nova-api/src/main/java/dev/nova/api/ProgramHost.java) dispatches compiled handlers. [EventBus](../../nova-api/src/main/java/dev/nova/api/EventBus.java) has Java-side event subscriptions. Start with a `game_start` handler in the [Hello World project](../../examples/hello-world/README.md). |
| Registries | [RegistryManager](../../nova-adapter/src/main/java/dev/nova/adapter/registry/RegistryManager.java) provides version-dependent integration. Compilation and simulated declarations do not establish in-game insertion. |
| Resources | [ResourceManager](../../nova-api/src/main/java/dev/nova/api/ResourceManager.java) exposes resource lookups. The implementation checks `assets/<id>/` and `data/<id>/` at the project root or under `resources/` for directories. Test resource behavior in the target client. |
| Metadata | [ModManifest](../../nova-api/src/main/java/dev/nova/api/ModManifest.java) is the parser the CLI and runtime use. |

See the [modding guide](../../MODDING_GUIDE.md) for the verified workflows. Public API stability and comprehensive game hook support are development goals.
