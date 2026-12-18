# NOT TESTED on Windows (uses $env:NOVA_JAVA = full path of java.exe when set, otherwise java from PATH). Starts the simulated dev host (NOT Minecraft).
param([Parameter(ValueFromRemainingArguments = $true)][string[]]$HostArgs)
$root = Resolve-Path "$PSScriptRoot\.."
$cp = (Get-ChildItem "$root\build\classes" -Directory | Where-Object { $_.Name -notlike 'tests-*' } | ForEach-Object { $_.FullName }) -join ';'
$j = "java"; if ($env:NOVA_JAVA) { $j = $env:NOVA_JAVA }
& $j -cp $cp dev.nova.devtools.DevHost @HostArgs
exit $LASTEXITCODE
