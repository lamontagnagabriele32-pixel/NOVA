# NOVA source examples

These examples require a separate, built NOVA source checkout and JDK 17. They target the offline Minecraft 1.20.1 development path. Copy the selected project directory into the checkout or pass its absolute path to the CLI. Run the following from the checkout root, replacing the argument with the example directory’s location:

```powershell
pwsh -NoProfile -File scripts/nova.ps1 validate examples/hello-world
pwsh -NoProfile -File scripts/nova.ps1 build examples/hello-world
```

For Advanced Example, pass both advanced-example and core-lib to the same validation call. The existing core_lib version is 1.2.0. Content Example compiles an item declaration. Hello World logs a message on startup when launched from the source checkout. These files carry the MIT license in the archive’s root LICENSE file.
