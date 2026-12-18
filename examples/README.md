# Nova examples

Every `src/main.nova` here is compiled by the test suite (`scripts/test.sh`). Each example is an independent project with a `nova.mod.json`.

| Example | Shows | Status |
|---|---|---|
| `01-hello-world` | `on tick`, `if`, `log` | VERIFIED (compiled + executed in tests) |
| `02-join-message` | `fn`, `on player_join`, `Player` API | VERIFIED |
| `03-custom-item` | `item` declaration | VERIFIED as declaration (registered in the DevHost list; not yet an in-game item) |
| `04-custom-block` | `block` declaration | same as above |
| `05-custom-command` | `command` with `execute` | VERIFIED in DevHost; not yet a Minecraft chat command |
| `06-game-events` | `var`, `while`, `else if`, `&&`/`||` | VERIFIED |
| `07-live-update` | live reload target | VERIFIED across two processes (DevHost, not Minecraft) |
| `08-dependencies` | two mods with a dependency | VERIFIED by the loader tests |
| `09-minecraft-hello` | `game_start`/`game_stop` nel JVM di Minecraft | compilato e caricato da `GameMain`: contro uno **stub** VERIFICATO; dentro **Minecraft 1.20.1 reale** VERIFICATO (1 esecuzione, Windows 11): `NOVA-MOD-LOADED` stampato dal bootstrap prima del `main` di Minecraft (non è integrazione col gioco) |
| *config modification* | — | NOT IMPLEMENTED (no config API yet) |
| *JVM extension* | — | NOT IMPLEMENTED (manifest `entrypoint` is loaded by ModLoader, but there is no example/API surface yet) |
