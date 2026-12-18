@echo off
cd /d "%~dp0..\.."

set CP=build\classes\nova-devtools;build\classes\nova-compiler;build\classes\nova-api;build\classes\testkit;build\classes\nova-runtime;build\classes\nova-protocol;build\classes\nova-launcher;build\classes\nova-adapter;build\libs\asm-9.7.jar;build\libs\asm-commons-9.7.jar;build\libs\asm-analysis-9.7.jar;build\libs\asm-tree-9.7.jar;build\libs\asm-util-9.7.jar;build\libs\gson-2.10.1.jar

java ^
    -Djava.library.path="build\libs\native" ^
    --module-path "build\libs" ^
    --add-modules javafx.controls,javafx.fxml,javafx.web,javafx.graphics,javafx.media,javafx.base ^
    --add-exports javafx.graphics/com.sun.javafx.application=ALL-UNNAMED ^
    --add-exports javafx.graphics/com.sun.javafx.scene=ALL-UNNAMED ^
    --add-exports javafx.graphics/com.sun.javafx.tk=ALL-UNNAMED ^
    --add-exports javafx.base/com.sun.javafx.reflect=ALL-UNNAMED ^
    --add-opens javafx.graphics/javafx.scene=ALL-UNNAMED ^
    --add-opens javafx.graphics/javafx.stage=ALL-UNNAMED ^
    --add-opens javafx.base/javafx.beans=ALL-UNNAMED ^
    --enable-native-access=javafx.graphics,javafx.web ^
    -cp "%CP%" ^
    dev.nova.devtools.NovaStudio