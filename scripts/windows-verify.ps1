# NOT TESTED: never executed. One command that runs the whole Windows verification and packs the evidence.
#   powershell -ExecutionPolicy Bypass -File scripts\windows-verify.ps1 -Java "C:\Program Files\Java\jdk-17\bin\java.exe"
# Java handling: preflight EXECUTES the given java.exe (or every JAVA_HOME/PATH candidate) and prints RESOLVED_JAVA=<path> only if it is
# Java 17 (and its javac.exe is 17). That path - never PATH's default java - is then exported as NOVA_JAVA for build/test/nova and passed
# with -Java to the acceptance step. If Java 17 is not resolved, steps 02-06 are BLOCKED. --allow-any-java is never used here.
# Steps (each logged to evidence\<stamp>\NN-name.{stdout,stderr}.log; exit codes in summary.txt):
#   01 preflight  02 build  03 tests  04 doctor --net  05 inspect (official JSON)  06 acceptance (real Minecraft)
# Status per step: PASS (exit 0) / FAIL (exit != 0) / BLOCKED (a required earlier step failed) / NOT TESTED (skipped).
# A failing test suite (03) or inspect (05) does NOT prevent the launch attempt, so real evidence is still collected.
param([string]$Java = "")
$repo = (Resolve-Path "$PSScriptRoot\..").Path
. "$PSScriptRoot\verify-common.ps1"
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$ev = Join-Path $repo "evidence\windows-$stamp"
New-Item -ItemType Directory -Force $ev | Out-Null
$ps = Get-PsExe
$summary = @("# Nova Windows verification $stamp", "# host: $([System.Environment]::OSVersion.VersionString)")
$status = @{}
function Step($num, $name, $scriptName, $extra, $blockedBecause) {
    $label = "$num-$name"
    if ($blockedBecause) { $script:status[$name] = "BLOCKED"; $script:summary += ("{0,-10} {1}  ({2})" -f "BLOCKED", $label, $blockedBecause); Write-Host ("{0,-10} {1}  ({2})" -f "BLOCKED", $label, $blockedBecause); return }
    $args2 = @("-NoProfile", "-ExecutionPolicy", "Bypass", "-File", "$PSScriptRoot\$scriptName") + $extra
    $code = Invoke-Logged -Name $label -File $ps -ArgList $args2 -Dir $ev
    $st = "FAIL"; if ($code -eq 0) { $st = "PASS" }
    $script:status[$name] = $st
    $script:summary += ("{0,-10} {1}  exit={2}" -f $st, $label, $code)
    Write-Host ("{0,-10} {1}  exit={2}" -f $st, $label, $code)
}

# 01: preflight (always runs; -Java is forwarded verbatim)
$pfArgs = @(); if ($Java) { $pfArgs = @("-Java", $Java) }
Step "01" "preflight" "preflight.ps1" $pfArgs $null
$pfOut = Read-Lines (Join-Path $ev "01-preflight.stdout.log")
$resolved = ""
$line = $pfOut | Where-Object { $_ -match "^RESOLVED_JAVA=" } | Select-Object -First 1
if ($line) { $resolved = ($line -replace "^RESOLVED_JAVA=", "").Trim() }
$resolvedJavac = ""
$line2 = $pfOut | Where-Object { $_ -match "^RESOLVED_JAVAC=" } | Select-Object -First 1
if ($line2) { $resolvedJavac = ($line2 -replace "^RESOLVED_JAVAC=", "").Trim() }
$javaBlock = $null
if (-not $resolved -or -not $resolvedJavac) { $javaBlock = "Java 17 (java.exe and javac.exe of the same JDK) not confirmed by preflight" }
else {
    $env:NOVA_JAVA = $resolved   # inherited by every child process below
    $summary += "# java used: $resolved"
    $summary += "# javac used: $resolvedJavac"
}
$defaultJava = ($pfOut | Where-Object { $_ -match "default 'java' on PATH is NOT 17" } | Select-Object -First 1)
if ($defaultJava) { $summary += "# note: $defaultJava" }

Step "02" "build" "build.ps1" @() $javaBlock
$testBlock = $javaBlock; if (-not $testBlock -and $status["build"] -ne "PASS") { $testBlock = "build failed" }
Step "03" "tests" "test.ps1" @() $testBlock
$cliBlock = $javaBlock; if (-not $cliBlock -and $status["build"] -ne "PASS") { $cliBlock = "build failed" }
Step "04" "doctor" "nova.ps1" @("doctor", "--net") $cliBlock
Step "05" "inspect" "nova.ps1" @("inspect", "--mc", "1.20.1") $cliBlock
$accExtra = @("-EvidenceDir", (Join-Path $ev "06-acceptance"))
if ($resolved) { $accExtra += @("-Java", $resolved) }
Step "06" "acceptance" "acceptance-real-minecraft.ps1" $accExtra $cliBlock

$verdictFile = Join-Path $ev "06-acceptance\verdict.txt"
$summary += ""
if (Test-Path $verdictFile) { $summary += "--- acceptance verdict ---"; $summary += Get-Content $verdictFile }
else {
    $why = "acceptance step did not run"
    if ($cliBlock) { $why = $cliBlock }
    $summary += "RESULT compile=NOT TESTED ($why)"
    $summary += "RESULT client_start=BLOCKED ($why)"
    $summary += "RESULT mod_loaded=BLOCKED ($why)"
    $summary += "MILESTONE=INCOMPLETE"
}
$summary | Out-File -Encoding ascii (Join-Path $ev "summary.txt")
$summary | ForEach-Object { Write-Host $_ }
$zip = "$ev.zip"
Compress-Archive -Path "$ev\*" -DestinationPath $zip -Force
Write-Host ""
Write-Host "Send back: $zip"
if ((Test-Path $verdictFile) -and ((Get-Content $verdictFile) -match "MILESTONE=COMPLETE")) { exit 0 } else { exit 1 }
