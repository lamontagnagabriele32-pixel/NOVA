# Release preparation

From the repository root, use JDK 17, PowerShell 7 and Python 3.12 or later:

```powershell
pwsh -NoProfile -File scripts/test.ps1
pwsh -NoProfile -File scripts/verify-examples.ps1
python scripts/launch-artifacts.py
```

The validator opens seven local module JARs, checks archive integrity and agent metadata, builds deterministic `build/public-launch/nova-examples-0.1.0-dev.1-source.zip`, and writes `build/public-launch/SHA256SUMS.txt`. The manifest paths are relative to the repository root. Use `Get-FileHash -Algorithm SHA256 <path>` to compare a file with its listed digest. Module JARs are development outputs, not a standalone installer.

Copy the [release notes template](RELEASE_NOTES_TEMPLATE.md), select verified entries from the [changelog](../../CHANGELOG.md) and confirm the [release checklist](../../NOVA_RELEASE_CHECKLIST.md) before distributing any artifact.
