<#>
.SYNOPSIS
    Creates Nova Studio icon files (ICO, PNG) from SVG source.
    Run this on Windows 11 to generate application icons.

.DESCRIPTION
    Converts the SVG icon to multiple PNG sizes and combines into ICO.
    Requires ImageMagick (magick) or uses .NET System.Drawing as fallback.
    If neither is available, provides pre-generated icon instructions.
#>

param(
    [string]$ProjectRoot = (Resolve-Path (Join-Path $PSScriptRoot "../..")).Path,
    [switch]$UseImageMagick
)

# ==========================================
# HELPER FUNCTIONS (must be defined first)
# ==========================================

function Generate-FallbackIcon {
    param(
        [int]$Size,
        [string]$OutputPath
    )

    try {
        Add-Type -AssemblyName System.Drawing -ErrorAction Stop

        $bmp = New-Object System.Drawing.Bitmap $Size, $Size
        $graphics = [System.Drawing.Graphics]::FromImage($bmp)

        # High quality settings
        $graphics.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
        $graphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
        $graphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality

        # Clear with transparent background
        $graphics.Clear([System.Drawing.Color]::Transparent)

        # Nova Studio color scheme - Dark theme accent
        $darkBg = [System.Drawing.Color]::FromArgb(15, 23, 42)      # #0f172a
        $accentBlue = [System.Drawing.Color]::FromArgb(56, 189, 248) # #38bdf8
        $accentPurple = [System.Drawing.Color]::FromArgb(168, 85, 247) # #a855f7
        $white = [System.Drawing.Color]::White

        # Draw rounded rectangle background
        $radius = [math]::Max(2, [math]::Round($Size * 0.15))
        $rect = New-Object System.Drawing.Rectangle 0, 0, $Size, $Size
        $path = New-Object System.Drawing.Drawing2D.GraphicsPath
        $path.AddArc($rect.X, $rect.Y, $radius * 2, $radius * 2, 180, 90)
        $path.AddArc($rect.Right - $radius * 2, $rect.Y, $radius * 2, $radius * 2, 270, 90)
        $path.AddArc($rect.Right - $radius * 2, $rect.Bottom - $radius * 2, $radius * 2, $radius * 2, 0, 90)
        $path.AddArc($rect.X, $rect.Bottom - $radius * 2, $radius * 2, $radius * 2, 90, 90)
        $path.CloseFigure()

        # Fill background
        $bgBrush = New-Object System.Drawing.SolidBrush $darkBg
        $graphics.FillPath($bgBrush, $path)

        # Draw "N" letter in center
        $fontSize = [math]::Max(8, [math]::Round($Size * 0.5))
        $font = New-Object System.Drawing.Font("Segoe UI", $fontSize, [System.Drawing.FontStyle]::Bold)
        $text = "N"
        $textSize = $graphics.MeasureString($text, $font)
        $textX = ($Size - $textSize.Width) / 2
        $textY = ($Size - $textSize.Height) / 2

        # Gradient-like effect: draw twice with offset
        $shadowBrush = New-Object System.Drawing.SolidBrush $accentPurple
        $graphics.DrawString($text, $font, $shadowBrush, $textX + 1, $textY + 1)

        $mainBrush = New-Object System.Drawing.SolidBrush $accentBlue
        $graphics.DrawString($text, $font, $mainBrush, $textX, $textY)

        # Save as PNG
        $bmp.Save($OutputPath, [System.Drawing.Imaging.ImageFormat]::Png)

        # Cleanup
        $graphics.Dispose()
        $bmp.Dispose()
        $bgBrush.Dispose()
        $shadowBrush.Dispose()
        $mainBrush.Dispose()
        $font.Dispose()
        $path.Dispose()

        Write-Host "  [Fallback] Generated $OutputPath"
        return $true
    } catch {
        Write-Error "Fallback generation failed: $_"
        return $false
    }
}

function Combine-IntoIco {
    param(
        [string[]]$PngFiles,
        [string]$OutputPath
    )

    try {
        Add-Type -AssemblyName System.Drawing -ErrorAction Stop

        # Create ICO using System.Drawing (requires manual ICO structure)
        # For simplicity, we'll save the 256x256 as ICO (Windows supports PNG in ICO)
        $largestPng = $PngFiles | Where-Object { $_ -like "*256.png" } | Select-Object -First 1

        if ($largestPng -and (Test-Path $largestPng)) {
            $bmp = [System.Drawing.Image]::FromFile($largestPng)
            # Save as ICO - .NET doesn't natively support multi-image ICO well
            # But we can save single frame
            $bmp.Save($OutputPath, [System.Drawing.Imaging.ImageFormat]::Icon)
            $bmp.Dispose()
            Write-Host "  [Fallback] Created ICO: $OutputPath"
            return $true
        }

        Write-Warning "Could not create ICO via .NET fallback"
        return $false
    } catch {
        Write-Error "ICO combination failed: $_"
        return $false
    }
}

# ==========================================
# MAIN SCRIPT
# ==========================================

$IconSource = Join-Path $ProjectRoot "nova-devtools\src\main\resources\icons\nova-studio-icon.svg"
$IconDir = Join-Path $ProjectRoot "nova-devtools\src\main\resources\icons"
$OutputIco = Join-Path $IconDir "nova-studio.ico"

$Sizes = @(16, 24, 32, 48, 64, 128, 256)

Write-Host "=========================================="
Write-Host "Nova Studio Icon Generator"
Write-Host "=========================================="
Write-Host "Source: $IconSource"
Write-Host "Output: $OutputIco"
Write-Host ""

if (-not (Test-Path $IconSource)) {
    Write-Error "SVG source not found: $IconSource"
    exit 1
}

# Check for ImageMagick
$HasImageMagick = $UseImageMagick -and (Get-Command magick -ErrorAction SilentlyContinue)

# Check for .NET System.Drawing (PowerShell 5.1+ has it)
$HasDotNet = $false
try {
    Add-Type -AssemblyName System.Drawing -ErrorAction Stop
    $HasDotNet = $true
} catch {
    $HasDotNet = $false
}

if (-not $HasImageMagick -and -not $HasDotNet) {
    Write-Warning "Neither ImageMagick nor .NET System.Drawing available."
    Write-Host ""
    Write-Host "Options:"
    Write-Host "  1. Install ImageMagick: winget install ImageMagick"
    Write-Host "     Then re-run with -UseImageMagick"
    Write-Host "  2. Use pre-generated icons (copy from release artifacts)"
    Write-Host "  3. Ensure .NET Framework 4.7.2+ is installed (Windows 11 includes it)"
    exit 1
}

# Create PNG sizes
$PngFiles = @()
$TempDir = [System.IO.Path]::GetTempPath()
$TempSvg = Join-Path $TempDir "nova-studio-temp.svg"
Copy-Item $IconSource $TempSvg -Force

foreach ($size in $Sizes) {
    $png = Join-Path $IconDir "nova-studio-${size}.png"
    $PngFiles += $png
    Write-Host "Generating ${size}x${size}..."

    if ($HasImageMagick) {
        $result = magick convert -background none -resize ${size}x${size} $TempSvg $png 2>&1
        if ($LASTEXITCODE -ne 0) {
            Write-Error "ImageMagick failed: $result"
            $HasImageMagick = $false
        }
    } elseif ($HasDotNet) {
        # Use .NET System.Drawing with a simple rasterization
        # Since we can't easily rasterize SVG in pure .NET, we'll create
        # a simple colored icon programmatically as fallback
        $fallbackPng = Generate-FallbackIcon -Size $size -OutputPath $png
        if (-not $fallbackPng) {
            Write-Error "Failed to generate fallback icon for size $size"
            break
        }
    }
}

if ($PngFiles.Count -eq $Sizes.Count) {
    Write-Host "Combining into ICO..."

    if ($HasImageMagick) {
        $result = magick convert $PngFiles $OutputIco 2>&1
        if ($LASTEXITCODE -eq 0) {
            Write-Host "ICO created: $OutputIco"
        } else {
            Write-Error "ImageMagick ICO creation failed: $result"
            # Try .NET fallback for ICO
            if ($HasDotNet) {
                Write-Host "Trying .NET fallback for ICO..."
                Combine-IntoIco -PngFiles $PngFiles -OutputPath $OutputIco
            }
        }
    } elseif ($HasDotNet) {
        Combine-IntoIco -PngFiles $PngFiles -OutputPath $OutputIco
    }

    # Also create a 256x256 PNG for Linux/macOS
    $png256 = Join-Path $IconDir "nova-studio-256.png"
    if (Test-Path $png256) {
        Copy-Item $png256 (Join-Path $IconDir "nova-studio.png") -Force
        Write-Host "PNG created: nova-studio.png"
    }

    Write-Host ""
    Write-Host "Done! Icon files generated in $IconDir"
} else {
    Write-Host ""
    Write-Host "Generation incomplete. Some sizes failed."
    if (-not $HasImageMagick) {
        Write-Host "Install ImageMagick for best results: winget install ImageMagick"
    }
}

# Cleanup temp
if (Test-Path $TempSvg) { Remove-Item $TempSvg -Force }