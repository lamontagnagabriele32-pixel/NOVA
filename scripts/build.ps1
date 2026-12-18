# JDK-only build for Windows. Equivalent of scripts/build.sh. Requires a JDK 17+ (javac) on PATH.
$ErrorActionPreference = "Stop"
$root = Resolve-Path "$PSScriptRoot\.."
$javac = "javac"
$jarExecutable = "jar"
if ($env:NOVA_JAVA) {
    $javac = Join-Path (Split-Path $env:NOVA_JAVA -Parent) "javac.exe"
    $jarExecutable = Join-Path (Split-Path $env:NOVA_JAVA -Parent) "jar.exe"
    if (-not (Test-Path -LiteralPath $javac)) { throw "javac.exe not found next to $env:NOVA_JAVA (is it a JRE?)" }
}
$jarExecutable = (Get-Command -CommandType Application -Name $jarExecutable -ErrorAction Stop | Select-Object -First 1).Source
Write-Host "javac: $javac"
New-Item -ItemType Directory -Force (Join-Path $root "build\libs") | Out-Null

# Helper function to convert path separators for Windows Java
function ToWinPath($p) { return $p.Replace('/', '\') }

# Helper to join classpath with semicolon
function JoinCP($paths) { return $paths -join ";" }

# Build classpath
$CP = @()

# Compile modules in dependency order
$modules = @(
    @{ name = "nova-protocol"; deps = @() },
    @{ name = "nova-api"; deps = @("nova-protocol") },
    @{ name = "testkit"; deps = @("nova-api") },
    @{ name = "nova-compiler"; deps = @("nova-api") }
)

# First pass: modules without external dependencies
foreach ($m in $modules) {
    $out = Join-Path $root "build\classes\$($m.name)"
    if (Test-Path $out) { Remove-Item -Recurse -Force $out }
    New-Item -ItemType Directory -Force $out | Out-Null
    $files = Get-ChildItem -Recurse -Filter *.java (Join-Path $root "$($m.name)\src\main\java") | ForEach-Object FullName
    $cpArg = "."
    if ($CP.Count -gt 0) { $cpArg = $CP -join ";" }
    & $javac --release 17 -encoding UTF-8 -d $out -cp $cpArg $files
    if ($LASTEXITCODE -ne 0) { throw "compile failed: $($m.name)" }
    $CP = ,$out + $CP
}

# Add Gson to classpath for nova-runtime
$gsonJar = Join-Path $root "build\libs\gson-2.10.1.jar"
if (-not (Test-Path $gsonJar)) {
    Write-Host "Downloading Gson..."
    $wc = New-Object System.Net.WebClient
    $wc.DownloadFile("https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.10.1/gson-2.10.1.jar", $gsonJar)
}
$CP = $CP + $gsonJar

# Compile nova-runtime
$m = "nova-runtime"
$out = Join-Path $root "build\classes\$m"
if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Force $out | Out-Null
$files = Get-ChildItem -Recurse -Filter *.java (Join-Path $root "$m\src\main\java") | ForEach-Object FullName
$cpArg = $CP -join ";"
& $javac --release 17 -encoding UTF-8 -d $out -cp $cpArg $files
if ($LASTEXITCODE -ne 0) { throw "compile failed: $m" }
$CP = ,$out + $CP

# Add ASM to classpath for nova-adapter
$asmJars = @(
    "build\libs\asm-9.7.jar",
    "build\libs\asm-commons-9.7.jar",
    "build\libs\asm-analysis-9.7.jar",
    "build\libs\asm-tree-9.7.jar",
    "build\libs\asm-util-9.7.jar"
)
$asmPaths = $asmJars | ForEach-Object { Join-Path $root $_ }
$missingAsm = $asmPaths | Where-Object { -not (Test-Path $_) }
if ($missingAsm.Count -gt 0) {
    Write-Host "Downloading ASM..."
    $wc = New-Object System.Net.WebClient
    foreach ($libraryFile in $missingAsm) {
        $name = [IO.Path]::GetFileName($libraryFile)
        $artifact = $name -replace '-9\.7\.jar$', ''
        $url = "https://repo.maven.apache.org/maven2/org/ow2/asm/$artifact/9.7/$name"
        $wc.DownloadFile($url, $libraryFile)
    }
}
$asmCP = $asmPaths -join ";"
$CPWithAsm = $asmCP + ";" + ($CP -join ";")

# Compile nova-adapter
$m = "nova-adapter"
$out = Join-Path $root "build\classes\$m"
if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Force $out | Out-Null
$files = Get-ChildItem -Recurse -Filter *.java (Join-Path $root "$m\src\main\java") | ForEach-Object FullName
& $javac --release 17 -encoding UTF-8 -d $out -cp $CPWithAsm $files
if ($LASTEXITCODE -ne 0) { throw "compile failed: $m" }
$CP = $CP + $out

# Compile nova-launcher
$m = "nova-launcher"
$out = Join-Path $root "build\classes\$m"
if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Force $out | Out-Null
$files = Get-ChildItem -Recurse -Filter *.java (Join-Path $root "$m\src\main\java") | ForEach-Object FullName
$cpArg = $CP -join ";"
& $javac --release 17 -encoding UTF-8 -d $out -cp $cpArg $files
if ($LASTEXITCODE -ne 0) { throw "compile failed: $m" }
$CP = ,$out + $CP

# Add JavaFX to classpath for nova-devtools
$javafxJars = @(
    "build\libs\javafx.base.jar",
    "build\libs\javafx.controls.jar",
    "build\libs\javafx.fxml.jar",
    "build\libs\javafx.graphics.jar",
    "build\libs\javafx.media.jar",
    "build\libs\javafx.web.jar"
)
$javafxPaths = $javafxJars | ForEach-Object { Join-Path $root $_ }
$missingFx = $javafxPaths | Where-Object { -not (Test-Path $_) }
if ($missingFx.Count -gt 0) {
    Write-Host "Downloading JavaFX..."
    $wc = New-Object System.Net.WebClient
    foreach ($libraryFile in $missingFx) {
        $name = [IO.Path]::GetFileName($libraryFile)
        $artifact = ($name -replace '\.jar$', '') -replace '\.', '-'
        $url = "https://repo.maven.apache.org/maven2/org/openjfx/$artifact/21.0.4/$artifact-21.0.4-win.jar"
        $wc.DownloadFile($url, $libraryFile)
    }
}
$javafxCP = $javafxPaths -join ";"
$CPWithJavaFx = $javafxCP + ";" + ($CP -join ";")

# Compile nova-devtools
$m = "nova-devtools"
$out = Join-Path $root "build\classes\$m"
if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Force $out | Out-Null
$files = Get-ChildItem -Recurse -Filter *.java (Join-Path $root "$m\src\main\java") | ForEach-Object FullName
& $javac --release 17 -encoding UTF-8 -d $out -cp $CPWithJavaFx $files
if ($LASTEXITCODE -ne 0) { throw "compile failed: $m" }
$CP = $CP + $out

# Copy resources for nova-devtools
$resSrc = Join-Path $root "nova-devtools\src\main\resources"
$resDst = Join-Path $root "build\classes\nova-devtools"
if (Test-Path $resSrc) {
    Copy-Item $resSrc\* $resDst -Recurse -Force
}

# Create JARs for all modules
$jarsDir = Join-Path $root "build\jars"
if (-not (Test-Path $jarsDir)) { New-Item -ItemType Directory -Force $jarsDir | Out-Null }
$allModules = @("nova-protocol","nova-api","testkit","nova-compiler","nova-runtime","nova-adapter","nova-launcher","nova-devtools")
foreach ($m in $allModules) {
    $classDir = Join-Path $root "build\classes\$m"
    if (Test-Path $classDir) {
        Write-Host "Creating JAR for $m..."
        $jarPath = Join-Path $jarsDir "$m.jar"
        if ($m -eq "nova-adapter") {
            # Create agent JAR with proper manifest for javaagent
            $manifestPath = Join-Path $jarsDir "nova-adapter-agent.mf"
            @"
Manifest-Version: 1.0
Premain-Class: dev.nova.adapter.agent.NovaAgent
Agent-Class: dev.nova.adapter.agent.NovaAgent
Can-Redefine-Classes: true
Can-Retransform-Classes: true
"@ | Out-File -Encoding ascii $manifestPath
            & $jarExecutable -cfm $jarPath $manifestPath -C $classDir .
            if ($LASTEXITCODE -ne 0) { throw "packaging failed: $m" }
            Remove-Item $manifestPath
        } else {
            & $jarExecutable -cf $jarPath -C $classDir .
            if ($LASTEXITCODE -ne 0) { throw "packaging failed: $m" }
        }
    }
}

# A cold build must produce an actual Java agent, even when dependencies were just downloaded.
Add-Type -AssemblyName System.IO.Compression.FileSystem
foreach ($module in $allModules) {
    $artifact = Join-Path $jarsDir "$module.jar"
    $archive = [System.IO.Compression.ZipFile]::OpenRead($artifact)
    try {
        if (-not ($archive.Entries | Where-Object { $_.FullName.EndsWith('.class') } | Select-Object -First 1)) {
            throw "No compiled classes in $artifact"
        }
        if ($module -eq 'nova-adapter') {
            $reader = [System.IO.StreamReader]::new($archive.GetEntry('META-INF/MANIFEST.MF').Open())
            try { $manifest = $reader.ReadToEnd() } finally { $reader.Dispose() }
            if ($manifest -notmatch '(?m)^Premain-Class: dev\.nova\.adapter\.agent\.NovaAgent\s*$' -or
                -not $archive.GetEntry('dev/nova/adapter/agent/NovaAgent.class')) {
                throw "Missing agent declaration or entry class in $artifact"
            }
        }
    } finally { $archive.Dispose() }
}
Write-Host "BUILD OK -> $root\build\classes"
Write-Host "JARs created -> $root\build\jars"
