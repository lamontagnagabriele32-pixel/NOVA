# UNVERIFIED on Windows. Builds, then compiles and runs every suite listed in scripts\suites.txt (same as scripts/test.sh).
$ErrorActionPreference = "Stop"
$root = Resolve-Path "$PSScriptRoot\.."
& "$PSScriptRoot\build.ps1"
$classes = (Get-ChildItem "$root\build\classes" -Directory | Where-Object { $_.Name -notlike 'tests-*' } | ForEach-Object { $_.FullName }) -join ';'
$libraries = (Get-ChildItem "$root\build\libs" -Filter *.jar | Where-Object { $_.Name -match '^(asm|gson)-' } | ForEach-Object { $_.FullName }) -join ';'
$classes = "$classes;$libraries"
$javaExe = "java"; $javacExe = "javac"
if ($env:NOVA_JAVA) { $javaExe = $env:NOVA_JAVA; $javacExe = Join-Path (Split-Path $env:NOVA_JAVA -Parent) "javac.exe" }
Write-Host "java: $javaExe ; javac: $javacExe"
$status = 0
foreach ($line in Get-Content "$PSScriptRoot\suites.txt") {
    if (-not $line.Trim()) { continue }
    $name, $main, $srcdir = $line -split ':', 3
    $out = Join-Path $root "build\classes\tests-$name"
    if (Test-Path $out) { Remove-Item -Recurse -Force $out }
    New-Item -ItemType Directory -Force $out | Out-Null
    $files = Get-ChildItem -Recurse -Filter *.java (Join-Path $root $srcdir) | ForEach-Object { $_.FullName }
    & $javacExe --release 17 -encoding UTF-8 -d $out -cp $classes $files
    if ($LASTEXITCODE -ne 0) { $status = 1; continue }
    & $javaExe -cp "$out;$classes" $main $root
    if ($LASTEXITCODE -ne 0) { $status = 1 }
}
if ($status -eq 0) { Write-Host "ALL SUITES PASSED" } else { Write-Host "SOME SUITES FAILED" }
exit $status
