# Troubleshooting

| Symptom | Check |
| --- | --- |
| Java exit 7 | Run `java -version` and `nova doctor`. Select JDK 17 using `NOVA_JAVA` for the tool and `--java` for the game. |
| Download or install exit 8 | Check the selected version, network and isolated cache. For `--offline`, verify the game files are already present. Keep integrity verification enabled. |
| `RES003` | Pass the missing project as `--mod DIR` to `nova validate`, `nova build` and `nova runClient`. |
| Manifest parse error | Use the fields in the [manifest reference](docs/mod-distribution/METADATA.md). |
| Compiler failure | Run `nova check` on the specific `.nova` file and fix its first diagnostic before launching. |
| Reload requires restart | Restart the development client for registry or other incompatible changes. |
| No expected mod output | Check the explicit project path and load status in the launcher log. Startup logs precede Minecraft’s main. |

Use the [support guide](SUPPORT.md) to prepare a redacted report.
