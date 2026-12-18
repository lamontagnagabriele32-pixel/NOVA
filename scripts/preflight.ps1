# NOT TESTED on Windows (written on Linux). Prints PASS / FAIL / BLOCKED / NOT TESTED / INFO for each prerequisite and exits 1 if any
# item is FAIL or BLOCKED, or if a check itself crashed. JAVA_HOME, PATH and -Java are NOT assumed to be equivalent: every candidate is
# executed and reported separately; the Java that is used is the one resolved here (printed as RESOLVED_JAVA=...).
#   powershell -ExecutionPolicy Bypass -File scripts\preflight.ps1 [-Java "C:\Program Files\Java\jdk-17\bin\java.exe"]
param([string]$Java = "")
$ErrorActionPreference = "Stop"
$repo = (Resolve-Path "$PSScriptRoot\..").Path
. "$PSScriptRoot\verify-common.ps1"
$script:bad = 0

function Write-PreflightResult([string]$Status, [string]$What, [string]$Detail = "") {
    if ($Status -eq "FAIL" -or $Status -eq "BLOCKED") { $script:bad++ }
    Write-Host ("{0,-10} {1}  {2}" -f $Status, $What, $Detail)
}
# Runs a program capturing stdout+stderr WITHOUT PowerShell's native-stderr error semantics (java -version prints to stderr).
function Get-ProcessOutput([string]$File, [string[]]$ArgList) {
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $File
    $psi.Arguments = ($ArgList | ForEach-Object { Quote-Arg $_ }) -join " "
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.UseShellExecute = $false
    $psi.CreateNoWindow = $true
    $p = [System.Diagnostics.Process]::Start($psi)
    $o = $p.StandardOutput.ReadToEnd()
    $e = $p.StandardError.ReadToEnd()
    $p.WaitForExit()
    return [pscustomobject]@{ ExitCode = $p.ExitCode; Text = ($o + $e).Trim() }
}
function Get-JavaMajor([string]$text) {
    if ($text -match 'version "(\d+)(?:\.(\d+))?') {
        $m = [int]$Matches[1]
        if ($m -eq 1 -and $Matches[2]) { return [int]$Matches[2] }
        return $m
    }
    return -1
}
function Get-JavacMajor([string]$text) {
    if ($text -match 'javac (\d+)(?:\.(\d+))?') {
        $m = [int]$Matches[1]
        if ($m -eq 1 -and $Matches[2]) { return [int]$Matches[2] }
        return $m
    }
    return -1
}
# Executes a java.exe and returns @{Path; Major; Text} (Major -1 when it cannot be run or parsed).
function Test-JavaExe([string]$path) {
    try {
        $r = Get-ProcessOutput $path @("-version")
        $first = ($r.Text -split "`r?`n" | Select-Object -First 1)
        return [pscustomobject]@{ Path = $path; Major = (Get-JavaMajor $r.Text); Text = $first }
    } catch { return [pscustomobject]@{ Path = $path; Major = -1; Text = "cannot execute: " + $_.Exception.Message } }
}

$resolved = ""
$resolvedJavac = ""
try {
    try {
        $os = Get-CimInstance Win32_OperatingSystem
        Write-PreflightResult "INFO" "OS" ($os.Caption + " " + $os.Version)
    } catch { Write-PreflightResult "NOT TESTED" "OS" $_.Exception.Message }

    # ---- Java selection ----
    if ($Java) {
        if (-not (Test-Path -LiteralPath $Java -PathType Leaf)) {
            Write-PreflightResult "FAIL" "-Java path exists" "$Java does not exist (not falling back to JAVA_HOME or PATH)"
        } else {
            $j = Test-JavaExe $Java
            if ($j.Major -eq 17) { Write-PreflightResult "PASS" "Java 17 selected (-Java)" "$($j.Path) : $($j.Text)"; $resolved = $j.Path }
            else { Write-PreflightResult "FAIL" "Java 17 selected (-Java)" "$($j.Path) is Java $($j.Major) ($($j.Text)), not 17; not substituting another Java" }
        }
    } else {
        $cands = @()
        foreach ($v in @("NOVA_JAVA_HOME", "JAVA_HOME")) {
            $h = [Environment]::GetEnvironmentVariable($v)
            if ($h) { $cands += [pscustomobject]@{ Source = $v; Path = (Join-Path $h "bin\java.exe") } }
        }
        foreach ($c in @(Get-Command java -All -ErrorAction SilentlyContinue)) { $cands += [pscustomobject]@{ Source = "PATH"; Path = $c.Source } }
        if ($cands.Count -eq 0) { Write-PreflightResult "FAIL" "any java executable found" "NOVA_JAVA_HOME, JAVA_HOME and PATH are all empty" }
        foreach ($c in $cands) {
            if (-not (Test-Path -LiteralPath $c.Path -PathType Leaf)) { Write-PreflightResult "INFO" "candidate from $($c.Source)" "$($c.Path) does not exist"; continue }
            $j = Test-JavaExe $c.Path
            Write-PreflightResult "INFO" "candidate from $($c.Source)" "$($j.Path) -> Java major $($j.Major) ($($j.Text))"
            if ($j.Major -eq 17 -and -not $resolved) { $resolved = $j.Path; $resolvedFrom = $c.Source }
        }
        if ($resolved) { Write-PreflightResult "PASS" "Java 17 selected" "$resolved (from $resolvedFrom)" }
        else { Write-PreflightResult "FAIL" "Java 17 selected" "no candidate is Java 17; install a JDK 17 and pass -Java <path>" }
        $dflt = Get-Command java -ErrorAction SilentlyContinue
        if ($dflt) {
            $d = Test-JavaExe $dflt.Source
            if ($d.Major -ne 17) { Write-PreflightResult "INFO" "default 'java' on PATH is NOT 17" "major $($d.Major); Nova scripts use the resolved path through NOVA_JAVA, not PATH" }
        }
    }

    # ---- javac of the SAME JDK ----
    if ($resolved) {
        $javac = Join-Path (Split-Path $resolved -Parent) "javac.exe"
        if (-not (Test-Path -LiteralPath $javac -PathType Leaf)) { Write-PreflightResult "FAIL" "javac.exe next to the selected java" "$javac not found: this looks like a JRE, install a JDK" }
        else {
            $r = Get-ProcessOutput $javac @("-version")
            $jm = Get-JavacMajor $r.Text
            if ($jm -eq 17) { Write-PreflightResult "PASS" "javac 17 (same JDK)" "$javac : $($r.Text)"; $resolvedJavac = $javac }
            else { Write-PreflightResult "FAIL" "javac 17 (same JDK)" "$javac reports '$($r.Text)' (major $jm)" }
        }
    } else { Write-PreflightResult "BLOCKED" "javac of the selected JDK" "no Java 17 resolved" }

    # ---- repository / tooling ----
    if (Test-Path -LiteralPath "$repo\gradlew.bat") { Write-PreflightResult "PASS" "Gradle Wrapper present" "gradlew.bat" }
    else { Write-PreflightResult "FAIL" "Gradle Wrapper present" "missing: see wiki\Windows-Verification.md (not needed for scripts\build.ps1)" }
    if (Get-Command git -ErrorAction SilentlyContinue) {
        $g = Get-ProcessOutput "git" @("-C", $repo, "status", "--short")
        if ($g.ExitCode -ne 0) { Write-PreflightResult "NOT TESTED" "git working tree" $g.Text }
        elseif ($g.Text) { Write-PreflightResult "INFO" "git working tree" "has local changes" } else { Write-PreflightResult "PASS" "git working tree" "clean" }
    } else { Write-PreflightResult "NOT TESTED" "git" "not installed" }

    # ---- network ----
    foreach ($u in @("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json", "https://libraries.minecraft.net/", "https://resources.download.minecraft.net/", "https://piston-data.mojang.com/")) {
        try { $r = Invoke-WebRequest -Uri $u -UseBasicParsing -Method Get -TimeoutSec 20; Write-PreflightResult "PASS" "reachable $u" "HTTP $($r.StatusCode)" }
        catch {
            if ($_.Exception.Response) { Write-PreflightResult "PASS" "reachable $u" "HTTP $([int]$_.Exception.Response.StatusCode) (host answered)" }
            else { Write-PreflightResult "BLOCKED" "reachable $u" $_.Exception.Message }
        }
    }
    try {
        $drive = $env:USERPROFILE.Substring(0, 1)
        $free = (Get-PSDrive -Name $drive).Free / 1GB
        if ($free -gt 3) { Write-PreflightResult "PASS" "free disk on ${drive}: (>3 GB)" ("{0:N1} GB" -f $free) } else { Write-PreflightResult "FAIL" "free disk on ${drive}: (>3 GB)" ("{0:N1} GB" -f $free) }
    } catch { Write-PreflightResult "NOT TESTED" "free disk" $_.Exception.Message }
    Write-PreflightResult "NOT TESTED" "display/GPU" "check manually: Minecraft needs an OpenGL-capable GPU/driver"
} catch {
    Write-PreflightResult "FAIL" "preflight crashed (a check raised an unexpected error)" $_.Exception.Message
}
Write-Host "RESOLVED_JAVA=$resolved"
Write-Host "RESOLVED_JAVAC=$resolvedJavac"
if ($script:bad -gt 0) { Write-Host "PREFLIGHT: $($script:bad) FAIL/BLOCKED item(s)"; exit 1 }
Write-Host "PREFLIGHT: no FAIL/BLOCKED items"
exit 0
