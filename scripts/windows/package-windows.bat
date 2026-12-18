@echo off
REM Nova Studio - Windows Packaging Script (jpackage)
REM Creates .exe installer and/or portable package

set PROJECT_ROOT=%~dp0..\..
cd /d "%PROJECT_ROOT%"

echo ==========================================
echo Nova Studio - Windows Packager (jpackage)
echo ==========================================

REM Check for jpackage
where jpackage >nul 2>nul
if errorlevel 1 (
    echo [ERROR] jpackage not found in PATH
    echo Install JDK 17+ with jpackage (Oracle JDK, Temurin, Liberica, etc.)
    pause
    exit /b 1
)

REM Check build artifacts
if not exist "build\classes\nova-devtools" (
    echo [ERROR] Build artifacts not found. Run build first.
    pause
    exit /b 1
)

REM Check icon
if not exist "nova-devtools\src\main\resources\icons\nova-studio.ico" (
    echo [WARN] Custom icon not found. Generating...
    powershell -ExecutionPolicy Bypass -File "scripts\windows\generate-icons.ps1" -UseImageMagick
    if not exist "nova-devtools\src\main\resources\icons\nova-studio.ico" (
        echo [ERROR] Icon generation failed. Install ImageMagick first.
        pause
        exit /b 1
    )
)

REM Create runtime image with jlink first (optional but recommended)
echo [INFO] Creating runtime image with jlink...
set JLINK_OUT=build\nova-studio-runtime
if exist "%JLINK_OUT%" rmdir /s /q "%JLINK_OUT%"

jlink ^
    --module-path "build\libs" ^
    --add-modules javafx.controls,javafx.fxml,javafx.web,javafx.graphics,javafx.media,javafx.base,java.logging,java.xml,java.sql,java.naming,java.management,java.instrument,java.security.jgss,java.rmi ^
    --strip-debug ^
    --compress 2 ^
    --no-header-files ^
    --no-man-pages ^
    --output "%JLINK_OUT%"

if errorlevel 1 (
    echo [WARN] jlink failed, will use system JDK for jpackage
    set USE_JLINK=
) else (
    echo [INFO] Runtime image created at %JLINK_OUT%
    set USE_JLINK=--runtime-image "%JLINK_OUT%"
)

REM Build classpath for jpackage
set APP_JARS=build\libs\asm-9.7.jar;build\libs\asm-commons-9.7.jar;build\libs\asm-analysis-9.7.jar;build\libs\asm-tree-9.7.jar;build\libs\asm-util-9.7.jar;build\libs\gson-2.10.1.jar

echo [INFO] Creating installer with jpackage...
set JP_OUT=build\nova-studio-installer
if exist "%JP_OUT%" rmdir /s /q "%JP_OUT%"

jpackage ^
    %USE_JLINK% ^
    --type exe ^
    --name "Nova Studio" ^
    --app-version "1.0.0" ^
    --vendor "Nova Mod Loader Team" ^
    --description "Professional IDE for NOVA mod development" ^
    --copyright "Copyright (c) 2024 Nova Mod Loader Team" ^
    --icon "nova-devtools\src\main\resources\icons\nova-studio.ico" ^
    --input "build\classes" ^
    --main-class dev.nova.devtools.NovaStudio ^
    --main-jar nova-devtools ^
    --java-options "-Djava.library.path=build\libs\native --enable-native-access=javafx.graphics" ^
    --win-shortcut ^
    --win-menu ^
    --win-dir-chooser ^
    --resource-dir "nova-devtools\src\main\resources\nsis" ^
    --dest "%JP_OUT%" ^
    --verbose

if errorlevel 1 (
    echo [ERROR] jpackage failed
    pause
    exit /b 1
)

echo.
echo ==========================================
echo [SUCCESS] Installer created in %JP_OUT%
echo ==========================================
dir "%JP_OUT%"
pause