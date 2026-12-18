param([Parameter(ValueFromRemainingArguments = $true)][string[]]$NovaArgs)
$root = if ($env:NOVA_HOME) { $env:NOVA_HOME } else { (Resolve-Path "$PSScriptRoot\..").Path }
$stage = if (Test-Path -LiteralPath (Join-Path $root 'mdk.json')) { Join-Path $root 'lib' } else { Join-Path $root 'build/cli/lib' }
$staged = Test-Path -LiteralPath $stage -PathType Container
if ($staged) {
    $cp = Join-Path $stage '*'
} else {
    $classes = Join-Path $root 'build/classes'
    if (-not (Test-Path -LiteralPath $classes -PathType Container)) {
        Write-Error '[NOVA] Run gradlew.bat -PwithDevTools :nova-devtools:stageCli first.'
        exit 1
    }
    $folders = Get-ChildItem -LiteralPath $classes -Directory | Where-Object { $_.Name -notlike 'tests-*' }
    $cp = (@($folders.FullName) + (Join-Path $root 'build/libs/*')) -join [IO.Path]::PathSeparator
}
$j = 'java'
if ($env:JAVA_HOME) { $j = Join-Path $env:JAVA_HOME 'bin/java' }
if ($env:NOVA_JAVA) { $j = $env:NOVA_JAVA }
& $j "-Dnova.root=$root" "-Dnova.cli.staged=$($staged.ToString().ToLowerInvariant())" -cp $cp dev.nova.devtools.NovaCli @NovaArgs
exit $LASTEXITCODE
