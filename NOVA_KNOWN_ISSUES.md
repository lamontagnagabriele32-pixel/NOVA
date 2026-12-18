# NOVA known issues and limitations

See the [current qualification boundaries](docs/FINAL_ENGINEERING_REPORT.md) for Studio, the MDK installer and the pinned dependency importer.

| Area | Issue and next verification |
| --- | --- |
| Player distribution | Use the source workflow until a standalone loader package and the intended install/uninstall procedure are qualified. |
| Game behavior | Windows smoke reaches the render backend and proves mod load. World events, registries, resources and graceful game shutdown need separate checks. |
| Discovery and manifests | Launch consumes explicit project directories. Keep game version, environment and distribution fields outside the strict runtime manifest. |
| Reload | Some changes require a restart. Keep session files private. |
| Mod trust | Mods execute with the user's JVM permissions. File and resource loading assumes trusted inputs. |
| Documentation | The legacy wiki contains snippets the current compiler rejects. Use the [launch docs](docs/index.md). |
| POSIX scripts | Historic Bash scripts mix Windows paths and classpath conventions and expect cached dependencies. Java core has a separate Gradle build. |
| Tooling | IntelliJ packaging hit a disk-space failure. Studio and debugger UI behavior need interactive verification. |
| Adapter | Registry reflection compiles with ambiguous varargs warnings. Check those paths with targeted game regressions. |
| Platform recognition | Nova loader, file types and app profile eligibility await written decisions. |

See the [compatibility matrix](NOVA_COMPATIBILITY_MATRIX.md) and [security policy](SECURITY.md).
