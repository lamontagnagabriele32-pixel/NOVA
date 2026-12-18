# Run after build.ps1. Exercises the real CLI validator and compiler.
$ErrorActionPreference = "Stop"
$root = (Resolve-Path "$PSScriptRoot\..").Path
$nova = Join-Path $PSScriptRoot "nova.ps1"
$exe = (Get-Process -Id $PID).Path
function Confirm-Nova([int] $ExpectedExit, [string] $ExpectedText, [string[]] $Arguments) {
    $output = & $exe -NoProfile -ExecutionPolicy Bypass -File $nova @Arguments
    $code = $LASTEXITCODE
    $output | Write-Output
    if ($code -ne $ExpectedExit -or ($output -join [Environment]::NewLine) -notmatch $ExpectedText) {
        throw "Unexpected CLI result (exit $code): $($Arguments -join ' ')"
    }
}
Push-Location $root
try {
    Confirm-Nova 0 'OK: load order: hello_world@1\.0\.0' @('validate','examples/hello-world')
    Confirm-Nova 0 'OK: load order: content_example@1\.0\.0' @('validate','examples/content-example')
    Confirm-Nova 0 'core_lib@1\.2\.0 -> advanced_example@1\.0\.0' @('validate','examples/advanced-example','examples/08-dependencies/core-lib')
    Confirm-Nova 1 'RES003' @('validate','examples/advanced-example')
    Confirm-Nova 1 "unknown field 'minecraft'" @('validate','examples/metadata-fixtures/unknown-field')
    foreach ($project in 'hello-world', 'content-example') {
        Confirm-Nova 0 'BUILD OK: [1-9]\d* class' @('build',"examples/$project")
    }
    Confirm-Nova 0 'BUILD OK: [1-9]\d* class' @('build','examples/advanced-example','--mod','examples/08-dependencies/core-lib')
    Write-Output 'NOVA examples and manifest fixtures verified.'
} finally {
    Pop-Location
}
