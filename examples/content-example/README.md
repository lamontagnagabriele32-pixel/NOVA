# Content Example

Requires a built NOVA checkout and JDK 17. The build configuration is [nova.mod.json](nova.mod.json). From the repository root in PowerShell:

```powershell
pwsh -NoProfile -File scripts/nova.ps1 validate examples/content-example
pwsh -NoProfile -File scripts/nova.ps1 build examples/content-example
```

A valid project prints `OK: load order` and `BUILD OK`. The compiler fixture declares a stack-size-16 item. In-game registry insertion and texture rendering are outside this example’s build check.

See the [launch verification record](../../NOVA_PUBLIC_READINESS.md) for executed checks.
