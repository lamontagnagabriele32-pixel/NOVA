@echo off
setlocal
if not defined NOVA_HOME set "NOVA_HOME=%~dp0.."
set "NOVA_LIB=%NOVA_HOME%\build\cli\lib"
if exist "%NOVA_HOME%\mdk.json" set "NOVA_LIB=%NOVA_HOME%\lib"
if not exist "%NOVA_LIB%\." (
    echo [NOVA] CLI is not staged. Run gradlew.bat -PwithDevTools :nova-devtools:stageCli. 1>&2
    exit /b 1
)
if not defined NOVA_JAVA (
    if defined JAVA_HOME (set "NOVA_JAVA=%JAVA_HOME%\bin\java.exe") else (set "NOVA_JAVA=java.exe")
)
"%NOVA_JAVA%" "-Dnova.root=%NOVA_HOME%" -Dnova.cli.staged=true -cp "%NOVA_LIB%\*" dev.nova.devtools.NovaCli %*
exit /b %errorlevel%
