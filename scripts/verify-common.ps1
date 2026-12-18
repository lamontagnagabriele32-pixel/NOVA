# NOT TESTED (never executed). Shared helpers, dot-sourced by windows-verify.ps1 and acceptance-real-minecraft.ps1.
function Quote-Arg([string]$s) {
    if ($s -eq "") { return '""' }
    if ($s -match '[\s"]') { return '"' + ($s -replace '"', '\"') + '"' }
    return $s
}
function Get-PsExe { return (Get-Process -Id $PID).Path }
# Runs a program with stdout and stderr captured to SEPARATE files in $Dir. Returns the exit code (124 on timeout).
function Invoke-Logged {
    param([string]$Name, [string]$File, [string[]]$ArgList, [string]$Dir, [int]$TimeoutSec = 0)
    $out = Join-Path $Dir "$Name.stdout.log"
    $err = Join-Path $Dir "$Name.stderr.log"
    $argLine = ($ArgList | ForEach-Object { Quote-Arg $_ }) -join " "
    "$File $argLine" | Out-File -Encoding ascii (Join-Path $Dir "$Name.command.txt")
    $p = Start-Process -FilePath $File -ArgumentList $argLine -RedirectStandardOutput $out -RedirectStandardError $err -NoNewWindow -PassThru
    $null = $p.Handle   # keeps the process handle so ExitCode is populated
    if ($TimeoutSec -gt 0) {
        if (-not $p.WaitForExit($TimeoutSec * 1000)) { $p.Kill(); "TIMEOUT after $TimeoutSec s" | Out-File -Append $err; return 124 }
    } else { $p.WaitForExit() }
    return $p.ExitCode
}
function Read-Lines([string]$path) { if (Test-Path $path) { return @(Get-Content $path) } else { return @() } }
function Index-Of([string[]]$lines, [string]$pattern) {
    for ($i = 0; $i -lt $lines.Count; $i++) { if ($lines[$i] -match $pattern) { return $i } }
    return -1
}
