@echo off
REM Nova Studio Launcher for Windows 11
REM Run this from the Nova project root directory

set PROJECT_ROOT=%~dp0..\..
cd /d "%PROJECT_ROOT%"

echo ==========================================
echo Nova Studio - Windows 11 Launcher
echo ==========================================

REM Check Java version (accept 17+)
for /f "tokens=3" %%a in ('java -version 2^>^&1 ^| findstr /r /c:"version"') do set JAVA_VER=%%a
echo [INFO] Java version: %JAVA_VER%

REM Check JavaFX SDK
if not exist "build\libs\javafx.base.jar" (
    echo [ERROR] JavaFX JARs not found in build\libs\
    echo Run build first: .\scripts\build.sh
    pause
    exit /b 1
)

if not exist "build\libs\native\glass.dll" (
    echo [ERROR] JavaFX native libraries not found in build\libs\native\
    echo Download JavaFX SDK 21 for Windows and extract native libs
    pause
    exit /b 1
)

REM Build classpath - application classes and non-modular dependencies
set CP=build\classes\nova-devtools
set CP=%CP%;build\classes\nova-compiler
set CP=%CP%;build\classes\nova-api
set CP=%CP%;build\classes\testkit
set CP=%CP%;build\classes\nova-runtime
set CP=%CP%;build\classes\nova-protocol
set CP=%CP%;build\classes\nova-launcher
set CP=%CP%;build\classes\nova-adapter
set CP=%CP%;build\libs\asm-9.7.jar
set CP=%CP%;build\libs\asm-commons-9.7.jar
set CP=%CP%;build\libs\asm-analysis-9.7.jar
set CP=%CP%;build\libs\asm-tree-9.7.jar
set CP=%CP%;build\libs\asm-util-9.7.jar
set CP=%CP%;build\libs\gson-2.10.1.jar

REM JavaFX module path - ONLY JavaFX modular jars
set MODULE_PATH=build\libs

echo [INFO] Starting Nova Studio...
echo [INFO] Module path: %MODULE_PATH%
echo [INFO] Classpath: %CP%
echo [INFO] Native library path: build\libs\native

REM Launch with proper module path and classpath separation
REM - Module path: JavaFX modules only
REM - Classpath: Application classes and non-modular deps
REM - java.library.path: JavaFX native libraries
REM - Add opens for JavaFX internals
java ^
    -Djava.library.path="build\libs\native" ^
    --module-path "%MODULE_PATH%" ^
    --add-modules javafx.controls,javafx.fxml,javafx.web,javafx.graphics,javafx.media,javafx.base ^
    --add-exports javafx.graphics/com.sun.javafx.application=ALL-UNNAMED ^
    --add-exports javafx.graphics/com.sun.javafx.scene=ALL-UNNAMED ^
    --add-exports javafx.graphics/com.sun.javafx.tk=ALL-UNNAMED ^
    --add-exports javafx.base/com.sun.javafx.reflect=ALL-UNNAMED ^
    --add-opens javafx.graphics/javafx.scene=ALL-UNNAMED ^
    --add-opens javafx.graphics/javafx.stage=ALL-UNNAMED ^
    --add-opens javafx.base/javafx.beans=ALL-UNNAMED ^
    --enable-native-access=javafx.graphics ^
    -cp "%CP%" ^
    dev.nova.devtools.NovaStudio 2>&1

set EXIT_CODE=%ERRORLEVEL%
if %EXIT_CODE% neq 0 (
    echo.
    echo [ERROR] Nova Studio exited with code %EXIT_CODE%
    echo [INFO] Check if JavaFX modules are properly downloaded in build\libs\
    echo [INFO] Required: javafx.controls, javafx.fxml, javafx.web, javafx.graphics, javafx.media, javafx.base
    pause
)