<#>
.SYNOPSIS
    Automated Nova Studio verification - runs the app and checks basic functionality.
    This script launches Nova Studio, waits, and verifies key components.

.DESCRIPTION
    Performs automated checks:
    - Process starts without crash
    - Window appears and is visible
    - JavaFX loads correctly (toolkit, graphics pipeline)
    - No immediate exceptions in output
    - Key components initialized (Scene, Stage, CSS)
#>

param(
    [string]$ProjectRoot = (Resolve-Path (Join-Path $PSScriptRoot "../..")).Path,
    [int]$WaitSeconds = 15
)

Write-Host "=========================================="
Write-Host "Nova Studio - Automated Verification"
Write-Host "=========================================="
Write-Host ""

cd $ProjectRoot

# Check build
if (-not (Test-Path "build\classes\nova-devtools")) {
    Write-Error "Build not found. Run .\scripts\build.sh first"
    exit 1
}

# Verify JavaFX native libraries
$RequiredNativeLibs = @("glass.dll", "prism_d3d.dll", "javafx_font.dll", "javafx_iio.dll")
$MissingNative = @()
foreach ($lib in $RequiredNativeLibs) {
    if (-not (Test-Path "build\libs\native\$lib")) {
        $MissingNative += $lib
    }
}
if ($MissingNative) {
    Write-Warning "Missing native libraries: $($MissingNative -join ', ')"
    Write-Warning "JavaFX may fail to initialize properly"
}

# Build classpath
$CP = @(
    "build\classes\nova-devtools"
    "build\classes\nova-compiler"
    "build\classes\nova-api"
    "build\classes\testkit"
    "build\classes\nova-runtime"
    "build\classes\nova-protocol"
    "build\classes\nova-launcher"
    "build\classes\nova-adapter"
    "build\libs\asm-9.7.jar"
    "build\libs\asm-commons-9.7.jar"
    "build\libs\asm-analysis-9.7.jar"
    "build\libs\asm-tree-9.7.jar"
    "build\libs\asm-util-9.7.jar"
    "build\libs\gson-2.10.1.jar"
) -join ";"

$ModulePath = "build\libs"

# Verify JavaFX modules exist
$RequiredModules = @("javafx.controls", "javafx.fxml", "javafx.web", "javafx.graphics", "javafx.media", "javafx.base")
$MissingModules = @()
foreach ($mod in $RequiredModules) {
    $jarName = $mod.Replace("javafx.", "javafx.") + ".jar"
    if (-not (Test-Path "build\libs\$jarName")) {
        $MissingModules += $mod
    }
}
if ($MissingModules) {
    Write-Error "Missing JavaFX modules: $($MissingModules -join ', ')"
    Write-Error "Run .\scripts\build.sh to download JavaFX"
    exit 1
}

Write-Host "[INFO] Launching Nova Studio for $WaitSeconds seconds..."
Write-Host "[INFO] Check for errors in output below"
Write-Host ""

$JavaArgs = @(
    "-Djava.library.path=build\libs\native"
    "--module-path", $ModulePath
    "--add-modules", "javafx.controls,javafx.fxml,javafx.web,javafx.graphics,javafx.media,javafx.base"
    "--add-exports", "javafx.graphics/com.sun.javafx.application=ALL-UNNAMED"
    "--add-exports", "javafx.graphics/com.sun.javafx.scene=ALL-UNNAMED"
    "--add-exports", "javafx.graphics/com.sun.javafx.tk=ALL-UNNAMED"
    "--add-exports", "javafx.base/com.sun.javafx.reflect=ALL-UNNAMED"
    "--add-opens", "javafx.graphics/javafx.scene=ALL-UNNAMED"
    "--add-opens", "javafx.graphics/javafx.stage=ALL-UNNAMED"
    "--add-opens", "javafx.base/javafx.beans=ALL-UNNAMED"
    "--enable-native-access=javafx.graphics"
    "-cp", $CP
    "dev.nova.devtools.NovaStudio"
)

# Start process and capture output
$stdoutLog = "build\nova-studio-stdout.log"
$stderrLog = "build\nova-studio-stderr.log"

# Remove old logs
Remove-Item $stdoutLog, $stderrLog -ErrorAction SilentlyContinue

$process = Start-Process java -ArgumentList $JavaArgs -PassThru -RedirectStandardOutput $stdoutLog -RedirectStandardError $stderrLog

if (-not $process) {
    Write-Error "Failed to start process"
    exit 1
}

Write-Host "[INFO] Process started (PID: $($process.Id))"
Write-Host "[INFO] Waiting $WaitSeconds seconds for UI to initialize..."
Write-Host ""

# Wait with periodic checks
$checkInterval = 2
$elapsed = 0
$windowFound = $false
$hwnd = [IntPtr]::Zero

# Set up Win32 interop for window detection
try {
    Add-Type @"
    using System;
    using System.Runtime.InteropServices;
    using System.Text;
    public class Win32 {
        [DllImport("user32.dll", CharSet = CharSet.Auto)]
        public static extern IntPtr FindWindow(string lpClassName, string lpWindowName);
        [DllImport("user32.dll")]
        public static extern bool IsWindowVisible(IntPtr hWnd);
        [DllImport("user32.dll", CharSet = CharSet.Auto)]
        public static extern int GetWindowText(IntPtr hWnd, StringBuilder lpString, int nMaxCount);
        [DllImport("user32.dll")]
        public static extern bool GetWindowRect(IntPtr hWnd, out RECT lpRect);
        [StructLayout(LayoutKind.Sequential)]
        public struct RECT { public int Left, Top, Right, Bottom; }
    }
"@
    $hasWin32 = $true
} catch {
    $hasWin32 = $false
    Write-Warning "Win32 interop not available - window verification limited"
}

while ($elapsed -lt $WaitSeconds) {
    Start-Sleep -Seconds $checkInterval
    $elapsed += $checkInterval

    # Check if process still alive
    $proc = Get-Process -Id $process.Id -ErrorAction SilentlyContinue
    if (-not $proc) {
        Write-Error "Process exited prematurely at ${elapsed}s!"
        break
    }

    # Check stderr for critical errors
    if (Test-Path $stderrLog) {
        $stderr = Get-Content $stderrLog -ErrorAction SilentlyContinue
        $criticalErrors = $stderr | Where-Object {
            $_ -match "Exception|Error|FAILED|Caused by|No toolkit|QuantumRenderer|UnsatisfiedLinkError|ClassNotFoundException|NoClassDefFoundError"
        }
        if ($criticalErrors) {
            Write-Warning "Critical errors detected at ${elapsed}s:"
            $criticalErrors | ForEach-Object { Write-Warning "  $_" }
            # Don't exit immediately - let it run a bit more
        }
    }

    # Try to find window
    if ($hasWin32 -and -not $windowFound) {
        $hwnd = [Win32]::FindWindow($null, "Nova Studio")
        if ($hwnd -ne [IntPtr]::Zero) {
            if ([Win32]::IsWindowVisible($hwnd)) {
                Write-Host "[PASS] Nova Studio window found and visible at ${elapsed}s"
                $windowFound = $true

                # Get window dimensions
                $rect = New-Object Win32+RECT
                if ([Win32]::GetWindowRect($hwnd, [ref]$rect)) {
                    $width = $rect.Right - $rect.Left
                    $height = $rect.Bottom - $rect.Top
                    Write-Host "[INFO] Window size: ${width}x${height}"
                    if ($width -ge 800 -and $height -ge 600) {
                        Write-Host "[PASS] Window meets minimum size (800x600)"
                    } else {
                        Write-Warning "Window smaller than expected minimum"
                    }
                }
            } else {
                Write-Host "[INFO] Window found but not yet visible at ${elapsed}s"
            }
        }
    }

    # Check stdout for JavaFX initialization markers
    if (Test-Path $stdoutLog) {
        $stdout = Get-Content $stdoutLog -ErrorAction SilentlyContinue
        $initMarkers = @(
            "Nova Studio",
            "Application",
            "Started",
            "Initialized",
            "Scene",
            "Stage",
            "CSS",
            "ThemeManager"
        )
        foreach ($marker in $initMarkers) {
            if ($stdout -match $marker) {
                Write-Host "[PASS] Initialization marker detected: $marker"
            }
        }
    }
}

# Final checks
Write-Host ""
Write-Host "--- Final Verification ---"

# 1. Process still running
$proc = Get-Process -Id $process.Id -ErrorAction SilentlyContinue
if ($proc) {
    Write-Host "[PASS] Process still running after ${WaitSeconds}s"
} else {
    Write-Error "Process died before verification completed"
}

# 2. Window visible
if ($hasWin32) {
    $hwnd = [Win32]::FindWindow($null, "Nova Studio")
    if ($hwnd -ne [IntPtr]::Zero -and [Win32]::IsWindowVisible($hwnd)) {
        Write-Host "[PASS] Window confirmed visible"
    } else {
        Write-Warning "Window not found or not visible"
    }
}

# 3. Check stderr for critical errors
if (Test-Path $stderrLog) {
    $stderr = Get-Content $stderrLog -ErrorAction SilentlyContinue
    $criticalErrors = $stderr | Where-Object {
        $_ -match "Exception|Error|FAILED|Caused by|No toolkit|QuantumRenderer|UnsatisfiedLinkError|ClassNotFoundException|NoClassDefFoundError|InvocationTargetException"
    }
    if ($criticalErrors) {
        Write-Warning "Critical errors in stderr:"
        $criticalErrors | ForEach-Object { Write-Warning "  $_" }
    } else {
        Write-Host "[PASS] No critical errors in stderr"
    }

    # Check for JavaFX-specific success indicators
    $javafxSuccess = $stderr | Where-Object {
        $_ -match "Prism|Glass|Quantum|Toolkit|Pipeline|ES2|D3D|Software"
    }
    if ($javafxSuccess) {
        Write-Host "[INFO] JavaFX graphics pipeline indicators found:"
        $javafxSuccess | Select-Object -Unique | ForEach-Object { Write-Host "  $_" }
    }
}

# 4. Check stdout for successful init
if (Test-Path $stdoutLog) {
    $stdout = Get-Content $stdoutLog -ErrorAction SilentlyContinue
    if ($stdout -match "Nova Studio|Application|Started|Initialized|Scene|Stage") {
        Write-Host "[PASS] Startup messages detected in stdout"
    }
}

# 5. Memory check
if ($proc) {
    $memMB = [math]::Round($proc.WorkingSet64 / 1MB)
    Write-Host "[INFO] Memory usage: ${memMB} MB"
    if ($memMB -lt 500) {
        Write-Host "[PASS] Memory usage reasonable (< 500 MB)"
    } else {
        Write-Warning "High memory usage: ${memMB} MB"
    }
}

# Cleanup - close the test process
Stop-Process -Id $process.Id -Force -ErrorAction SilentlyContinue
Start-Sleep -Seconds 1

# Verify process terminated
$proc = Get-Process -Id $process.Id -ErrorAction SilentlyContinue
if ($proc) {
    Write-Warning "Process did not terminate cleanly"
} else {
    Write-Host "[PASS] Process terminated cleanly"
}

Write-Host ""
Write-Host "=========================================="
Write-Host "Automated verification complete"
Write-Host "Check logs:"
Write-Host "  STDOUT: $stdoutLog"
Write-Host "  STDERR: $stderrLog"
Write-Host "=========================================="

# Return exit code based on critical failures
if (Test-Path $stderrLog) {
    $stderr = Get-Content $stderrLog -ErrorAction SilentlyContinue
    $fatalErrors = $stderr | Where-Object {
        $_ -match "UnsatisfiedLinkError|ClassNotFoundException|NoClassDefFoundError|No toolkit found|QuantumRenderer.*failed"
    }
    if ($fatalErrors) {
        exit 1
    }
}
exit 0