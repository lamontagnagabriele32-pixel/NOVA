# Advanced Example

Requires a built NOVA checkout and JDK 17. The build configuration is [nova.mod.json](nova.mod.json). From the repository root in PowerShell:

```powershell
pwsh -NoProfile -File scripts/nova.ps1 validate examples/08-dependencies/core-lib examples/advanced-example
pwsh -NoProfile -File scripts/nova.ps1 build examples/advanced-example --mod examples/08-dependencies/core-lib
```

A valid project prints `OK: load order` and `BUILD OK`. The validator must list `core_lib@1.2.0` before `advanced_example@1.0.0`. This is a load-order demonstration. The sample consumer does not import the dependency’s code.

See the [launch verification record](../../NOVA_PUBLIC_READINESS.md) for executed checks.
