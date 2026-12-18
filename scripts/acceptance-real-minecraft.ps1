# NOT TESTED: never executed (the authoring environment had no network, no Java 17, no PowerShell, no display).
# Real acceptance test. Starts Minecraft 1.20.1 through Nova's launcher with the Nova-compiled mod examples\09-minecraft-hello,
# then judges FOUR things SEPARATELY: (1) compilation of the mod, (2) the Minecraft client starting, (3) the Nova mod actually
# loading, (4) orderly shutdown. Requires: JDK 17, internet, an owned Minecraft Java Edition license (EULA), a desktop session.
# Output: evidence\<stamp>\ with launch.stdout.log, launch.stderr.log, launch.command.txt, verdict.txt. Exit: 0 only if MILESTONE=COMPLETE.
#
# Parameters
#   -Java        full path to a Java 17 java.exe (optional; otherwise NOVA_JAVA_HOME, JAVA_HOME, PATH are searched)
#   -StopOn      regex of a Minecraft-printed line after which the game is stopped (default: "Backend library")  [ASSUMPTION about the log text]
#   -MainPattern regex proving Minecraft's own main() ran (default: "Setting user: NovaDev")                       [ASSUMPTION]
#   -MaxSeconds  limit for the running game, after downloads (default 900)
#   -Root        Minecraft files directory (default %USERPROFILE%\.nova\minecraft)
#   -EvidenceDir output directory (default <repo>\evidence\launch-<timestamp>)
param([string]$Java = "", [string]$StopOn = "Backend library", [string]$MainPattern = "Setting user: NovaDev", [int]$MaxSeconds = 900,
      [string]$Root = "$env:USERPROFILE\.nova\minecraft", [string]$EvidenceDir = "")
$repo = (Resolve-Path "$PSScriptRoot\..").Path
. "$PSScriptRoot\verify-common.ps1"
if (-not $EvidenceDir) { $EvidenceDir = Join-Path $repo ("evidence\launch-" + (Get-Date -Format "yyyyMMdd-HHmmss")) }
New-Item -ItemType Directory -Force $EvidenceDir | Out-Null

$a = @("-NoProfile", "-ExecutionPolicy", "Bypass", "-File", "$PSScriptRoot\nova.ps1", "launch", "--mc", "1.20.1", "--root", $Root,
       "--mod", "$repo\examples\09-minecraft-hello", "--stop-on", $StopOn, "--grace-ms", "5000", "--max-seconds", "$MaxSeconds")
if ($Java) { $a += @("--java", $Java) }
$exit = Invoke-Logged -Name "launch" -File (Get-PsExe) -ArgList $a -Dir $EvidenceDir

$out = Read-Lines (Join-Path $EvidenceDir "launch.stdout.log")
$err = (Read-Lines (Join-Path $EvidenceDir "launch.stderr.log")) -join "`n"
$res = [ordered]@{}
function Add-Check($name, $status, $detail) { $script:res[$name] = @($status, $detail) }

# Classify a failure to start: BLOCKED (missing prerequisite) vs FAIL (our bug / bad data)
$prereq = ""
if ($exit -eq 7) { $prereq = "Java 17 not found (launcher exit 7)" }
elseif ($exit -eq 8 -and $err -match "cannot reach|cannot obtain the version JSON") { $prereq = "network/Mojang hosts unreachable (launcher exit 8)" }

# ---- Stage 1: compilation of the Nova mod ----
$classFile = Join-Path $repo "examples\09-minecraft-hello\build\nova\classes\nova_gen\M_mc_hello.class"
if ((Index-Of $out "BUILD OK: \d+ class") -ge 0 -and (Test-Path $classFile)) { Add-Check "compile_mod" "PASS" "BUILD OK and $classFile exists" }
elseif ($prereq -and $exit -eq 7) { Add-Check "compile_mod" "NOT TESTED" "launcher stopped at the Java check before compiling" }
else { Add-Check "compile_mod" "FAIL" "no 'BUILD OK' line or class file missing" }

# ---- Stage 2: Minecraft client start (lines printed by MINECRAFT, not by Nova) ----
if ($prereq) {
    Add-Check "client_main_reached" "BLOCKED" $prereq
    Add-Check "client_rendering" "BLOCKED" $prereq
} else {
    $iHand = Index-Of $out "handing over to net\.minecraft\.client\.main\.Main"
    $iMain = Index-Of $out $MainPattern
    $iRend = Index-Of $out $StopOn
    if ($iMain -gt $iHand -and $iHand -ge 0) { Add-Check "client_main_reached" "PASS" "line $($iMain + 1): $($out[$iMain])" }
    else { Add-Check "client_main_reached" "FAIL" "no Minecraft line matching '$MainPattern' after hand-over (pattern is an ASSUMPTION: inspect launch.stdout.log)" }
    if ($iRend -gt $iHand -and $iHand -ge 0) { Add-Check "client_rendering" "PASS" "line $($iRend + 1): $($out[$iRend])" }
    else { Add-Check "client_rendering" "FAIL" "no Minecraft line matching '$StopOn' (pattern is an ASSUMPTION)" }
}

# ---- Stage 3: Nova mod actually loaded (independent of whether Minecraft started) ----
$iInit = Index-Of $out "\[nova-bootstrap\] runtime initialized"
$iLoad = Index-Of $out "\[nova-bootstrap\] mod mc_hello: LOADED"
$iMsg = Index-Of $out "\[MOD mc_hello\] NOVA-MOD-LOADED"
$iHand2 = Index-Of $out "handing over to net\.minecraft\.client\.main\.Main"
if ($prereq) { Add-Check "mod_loaded" "BLOCKED" $prereq }
elseif ($iInit -ge 0 -and $iLoad -gt $iInit -and $iMsg -gt $iLoad) { Add-Check "mod_loaded" "PASS" "runtime initialized (line $($iInit + 1)), mod LOADED (line $($iLoad + 1)), NOVA-MOD-LOADED (line $($iMsg + 1))" }
else { Add-Check "mod_loaded" "FAIL" "bootstrap/mod lines missing or out of order (init=$iInit load=$iLoad msg=$iMsg)" }
if (-not $prereq) {
    if ($iMsg -ge 0 -and $iHand2 -gt $iMsg) { Add-Check "mod_message_before_handover" "PASS" "the message is printed by the Nova bootstrap in the game JVM, before Minecraft's main; it is NOT shown inside the game window or in Minecraft's latest.log" }
    else { Add-Check "mod_message_before_handover" "FAIL" "message not printed before hand-over" }
}

# ---- Stage 4: shutdown ----
$ev = ($out | Where-Object { $_ -match "\[nova-launcher\] EVIDENCE" } | Select-Object -First 1)
if ($prereq) { Add-Check "shutdown" "BLOCKED" $prereq }
elseif ($ev) {
    $gamePid = 0
    if ($ev -match "pid=(\d+)") { $gamePid = [int]$Matches[1] }
    $alive = $false
    if ($gamePid -gt 0) { $alive = [bool](Get-Process -Id $gamePid -ErrorAction SilentlyContinue) }
    if (-not $alive -and $exit -eq 0) { Add-Check "shutdown" "PASS" "$ev ; launcher exit $exit ; game pid $gamePid is gone (Windows stop is forceful: game_stop not required)" }
    else { Add-Check "shutdown" "FAIL" "launcher exit $exit ; game pid $gamePid alive=$alive ; $ev" }
} else { Add-Check "shutdown" "FAIL" "no EVIDENCE line (launcher exit $exit)" }

$lines = @("# acceptance verdict, launcher exit code = $exit", "# logs: launch.stdout.log (CLI + game output merged by the launcher), launch.stderr.log (CLI stderr)")
foreach ($k in $res.Keys) { $lines += ("{0,-11} {1}  {2}" -f $res[$k][0], $k, $res[$k][1]) }
$clientOk = ($res["client_main_reached"][0] -eq "PASS")
$modOk = ($res["mod_loaded"][0] -eq "PASS")
$compOk = ($res["compile_mod"][0] -eq "PASS")
function Roll($names) {
    $s = @($names | ForEach-Object { $res[$_][0] })
    if ($s -contains "FAIL") { return "FAIL" }
    if ($s -contains "BLOCKED") { return "BLOCKED" }
    if ($s -contains "NOT TESTED") { return "NOT TESTED" }
    return "PASS"
}
$lines += "RESULT compile=" + (Roll @("compile_mod"))
$lines += "RESULT client_start=" + (Roll @("client_main_reached", "client_rendering"))
$lines += "RESULT mod_loaded=" + (Roll @("mod_loaded", "mod_message_before_handover"))
$lines += "RESULT shutdown=" + (Roll @("shutdown"))
$complete = $compOk -and $clientOk -and $modOk -and ($res["shutdown"][0] -eq "PASS") -and ($exit -eq 0)
if ($complete) { $lines += "MILESTONE=COMPLETE (Minecraft main reached AND a Nova-compiled mod loaded; online auth/Realms NOT supported)" } else { $lines += "MILESTONE=INCOMPLETE" }
$lines | Out-File -Encoding ascii (Join-Path $EvidenceDir "verdict.txt")
$lines | ForEach-Object { Write-Host $_ }
Write-Host "evidence: $EvidenceDir"
if ($complete) { exit 0 } else { exit 1 }
