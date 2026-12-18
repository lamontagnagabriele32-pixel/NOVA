# NOT TESTED: written on Linux without network/Gradle. Creates a reproducible Gradle Wrapper from an OFFICIAL distribution.
# It deliberately takes the Gradle version as a REQUIRED parameter (no version is assumed to be compatible; choose one that your
# IntelliJ Platform Gradle Plugin documents as supported). It downloads the official zip and its published SHA-256 from
# services.gradle.org, verifies them, then generates the wrapper pinning that checksum.
# Usage: powershell -ExecutionPolicy Bypass -File scripts\make-gradle-wrapper.ps1 -GradleVersion <x.y[.z]>
param([Parameter(Mandatory = $true)][string]$GradleVersion)
$ErrorActionPreference = "Stop"
$repo = Resolve-Path "$PSScriptRoot\.."
$tmp = Join-Path $env:TEMP "nova-gradle-$GradleVersion"; New-Item -ItemType Directory -Force $tmp | Out-Null
$base = "https://services.gradle.org/distributions/gradle-$GradleVersion-bin.zip"
$zip = Join-Path $tmp "gradle-$GradleVersion-bin.zip"
Invoke-WebRequest -Uri $base -OutFile $zip -UseBasicParsing
$expected = (Invoke-WebRequest -Uri "$base.sha256" -UseBasicParsing).Content.Trim().Split()[0].ToLower()
$actual = (Get-FileHash $zip -Algorithm SHA256).Hash.ToLower()
if ($expected -ne $actual) { throw "SHA-256 mismatch for $base : expected $expected got $actual (refusing to continue)" }
Write-Host "distribution verified: $actual"
Expand-Archive -Path $zip -DestinationPath $tmp -Force
$gradle = Join-Path $tmp "gradle-$GradleVersion\bin\gradle.bat"
Push-Location $repo
& $gradle wrapper --gradle-version $GradleVersion --gradle-distribution-sha256-sum $actual
if ($LASTEXITCODE -ne 0) { Pop-Location; throw "gradle wrapper failed" }
Pop-Location
Write-Host "Wrapper created. It is NOT yet proven to build Nova: now run  .\gradlew.bat build  and record the result in wiki\Verification-Log.md"
