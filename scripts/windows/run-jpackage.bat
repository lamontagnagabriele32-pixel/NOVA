@echo off
set JAVA_HOME=C:\Program Files\Java\jdk-17
set PATH=%JAVA_HOME%\bin;%PATH%

jpackage ^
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
    --dest "build\nova-studio-installer" ^
    --verbose

pause