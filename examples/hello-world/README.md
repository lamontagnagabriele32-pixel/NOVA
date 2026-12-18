# Hello World

Requires a built NOVA checkout and JDK 17. The build configuration is [nova.mod.json](nova.mod.json). From the repository root in PowerShell:

```powershell
pwsh -NoProfile -File scripts/nova.ps1 validate examples/hello-world
pwsh -NoProfile -File scripts/nova.ps1 build examples/hello-world
```

A valid project prints `OK: load order` and `BUILD OK`. Expected game output is `Hello from NOVA!` in the Nova launcher log when the startup handler fires.

See the [launch verification record](../../NOVA_PUBLIC_READINESS.md) for executed checks.
