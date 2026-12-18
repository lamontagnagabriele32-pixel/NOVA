@echo off
REM Nova Studio - Test Project Creator
REM Creates sample NOVA projects for testing the IDE

set PROJECT_ROOT=%~dp0..\..
cd /d "%PROJECT_ROOT%"

set TEST_DIR=%USERPROFILE%\NovaTestProjects
if not exist "%TEST_DIR%" mkdir "%TEST_DIR%"

echo ==========================================
echo Creating Test Projects for Nova Studio
echo ==========================================
echo Output directory: %TEST_DIR%
echo.

REM ===== BASIC MOD =====
set BASIC_DIR=%TEST_DIR%\BasicMod
if exist "%BASIC_DIR%" rmdir /s /q "%BASIC_DIR%"
mkdir "%BASIC_DIR%\src"

echo Creating Basic Mod...

REM Write nova.mod.json line by line
echo { > "%BASIC_DIR%\nova.mod.json"
echo   "id": "basicmod", >> "%BASIC_DIR%\nova.mod.json"
echo   "version": "1.0.0", >> "%BASIC_DIR%\nova.mod.json"
echo   "novaVersion": "^1.0.0", >> "%BASIC_DIR%\nova.mod.json"
echo   "main": "main.nova", >> "%BASIC_DIR%\nova.mod.json"
echo   "entrypoint": "dev.nova.runtime.NovaModule" >> "%BASIC_DIR%\nova.mod.json"
echo } >> "%BASIC_DIR%\nova.mod.json"

REM Write main.nova line by line
echo mod "basicmod" { > "%BASIC_DIR%\src\main.nova"
echo     name = "Basic Mod" >> "%BASIC_DIR%\src\main.nova"
echo     version = "1.0.0" >> "%BASIC_DIR%\src\main.nova"
echo } >> "%BASIC_DIR%\src\main.nova"
echo. >> "%BASIC_DIR%\src\main.nova"
echo creative_tab basic_tab { >> "%BASIC_DIR%\src\main.nova"
echo     name = "basic_tab" >> "%BASIC_DIR%\src\main.nova"
echo     title = "Basic Mod" >> "%BASIC_DIR%\src\main.nova"
echo     icon = "basic_item" >> "%BASIC_DIR%\src\main.nova"
echo } >> "%BASIC_DIR%\src\main.nova"
echo. >> "%BASIC_DIR%\src\main.nova"
echo item basic_item { >> "%BASIC_DIR%\src\main.nova"
echo     name = "Basic Item" >> "%BASIC_DIR%\src\main.nova"
echo     texture = "basicmod:item/basic_item" >> "%BASIC_DIR%\src\main.nova"
echo     stack_size = 64 >> "%BASIC_DIR%\src\main.nova"
echo     creative_tab = "basic_tab" >> "%BASIC_DIR%\src\main.nova"
echo } >> "%BASIC_DIR%\src\main.nova"
echo. >> "%BASIC_DIR%\src\main.nova"
echo block basic_block { >> "%BASIC_DIR%\src\main.nova"
echo     name = "Basic Block" >> "%BASIC_DIR%\src\main.nova"
echo     texture = "basicmod:block/basic_block" >> "%BASIC_DIR%\src\main.nova"
echo     hardness = 2.0 >> "%BASIC_DIR%\src\main.nova"
echo     resistance = 3.0 >> "%BASIC_DIR%\src\main.nova"
echo     creative_tab = "basic_tab" >> "%BASIC_DIR%\src\main.nova
echo } >> "%BASIC_DIR%\src\main.nova"
echo. >> "%BASIC_DIR%\src\main.nova"
echo on game_start() { >> "%BASIC_DIR%\src\main.nova"
echo     log("Basic Mod loaded!") >> "%BASIC_DIR%\src\main.nova"
echo } >> "%BASIC_DIR%\src\main.nova"

REM ===== ADVANCED MOD =====
set ADV_DIR=%TEST_DIR%\AdvancedMod
if exist "%ADV_DIR%" rmdir /s /q "%ADV_DIR%"
mkdir "%ADV_DIR%\src"

echo Creating Advanced Mod...

echo { > "%ADV_DIR%\nova.mod.json"
echo   "id": "advancedmod", >> "%ADV_DIR%\nova.mod.json"
echo   "version": "1.0.0", >> "%ADV_DIR%\nova.mod.json"
echo   "novaVersion": "^1.0.0", >> "%ADV_DIR%\nova.mod.json"
echo   "main": "main.nova", >> "%ADV_DIR%\nova.mod.json"
echo   "entrypoint": "dev.nova.runtime.NovaModule" >> "%ADV_DIR%\nova.mod.json"
echo } >> "%ADV_DIR%\nova.mod.json"

echo mod "advancedmod" { > "%ADV_DIR%\src\main.nova"
echo     name = "Advanced Mod" >> "%ADV_DIR%\src\main.nova"
echo     version = "1.0.0" >> "%ADV_DIR%\src\main.nova"
echo } >> "%ADV_DIR%\src\main.nova"
echo. >> "%ADV_DIR%\src\main.nova"
echo creative_tab adv_tab { >> "%ADV_DIR%\src\main.nova"
echo     name = "adv_tab" >> "%ADV_DIR%\src\main.nova"
echo     title = "Advanced Mod" >> "%ADV_DIR%\src\main.nova"
echo     icon = "ruby" >> "%ADV_DIR%\src\main.nova"
echo } >> "%ADV_DIR%\src\main.nova"
echo. >> "%ADV_DIR%\src\main.nova"
echo item ruby { >> "%ADV_DIR%\src\main.nova"
echo     name = "Ruby" >> "%ADV_DIR%\src\main.nova"
echo     texture = "advancedmod:item/ruby" >> "%ADV_DIR%\src\main.nova"
echo     stack_size = 64 >> "%ADV_DIR%\src\main.nova"
echo     rarity = rare >> "%ADV_DIR%\src\main.nova"
echo     creative_tab = "adv_tab" >> "%ADV_DIR%\src\main.nova"
echo } >> "%ADV_DIR%\src\main.nova"
echo. >> "%ADV_DIR%\src\main.nova"
echo block ruby_block { >> "%ADV_DIR%\src\main.nova"
echo     name = "Block of Ruby" >> "%ADV_DIR%\src\main.nova"
echo     texture = "advancedmod:block/ruby_block" >> "%ADV_DIR%\src\main.nova"
echo     hardness = 5.0 >> "%ADV_DIR%\src\main.nova"
echo     resistance = 6.0 >> "%ADV_DIR%\src\main.nova"
echo     sound_type = "metal" >> "%ADV_DIR%\src\main.nova"
echo     creative_tab = "adv_tab" >> "%ADV_DIR%\src\main.nova"
echo } >> "%ADV_DIR%\src\main.nova"
echo. >> "%ADV_DIR%\src\main.nova"
echo recipe ruby_block_from_ingots { >> "%ADV_DIR%\src\main.nova"
echo     type = crafting_shaped >> "%ADV_DIR%\src\main.nova"
echo     pattern = ["###", "###", "###"] >> "%ADV_DIR%\src\main.nova"
echo     key = {"#": "ruby"} >> "%ADV_DIR%\src\main.nova"
echo     result = "ruby_block" >> "%ADV_DIR%\src\main.nova"
echo     count = 1 >> "%ADV_DIR%\src\main.nova"
echo } >> "%ADV_DIR%\src\main.nova"
echo. >> "%ADV_DIR%\src\main.nova"
echo entity ruby_golem { >> "%ADV_DIR%\src\main.nova"
echo     name = "Ruby Golem" >> "%ADV_DIR%\src\main.nova"
echo     texture = "advancedmod:entity/ruby_golem" >> "%ADV_DIR%\src\main.nova"
echo     width = 1.4 >> "%ADV_DIR%\src\main.nova"
echo     height = 2.7 >> "%ADV_DIR%\src\main.nova"
echo     category = creature >> "%ADV_DIR%\src\main.nova"
echo } >> "%ADV_DIR%\src\main.nova"
echo. >> "%ADV_DIR%\src\main.nova"
echo on game_start() { >> "%ADV_DIR%\src\main.nova"
echo     log("Advanced Mod loaded!") >> "%ADV_DIR%\src\main.nova"
echo } >> "%ADV_DIR%\src\main.nova"

REM ===== SYNTAX TEST FILE =====
set SYNTAX_DIR=%TEST_DIR%\SyntaxTest
if exist "%SYNTAX_DIR%" rmdir /s /q "%SYNTAX_DIR%"
mkdir "%SYNTAX_DIR%\src"

echo Creating Syntax Test file...

echo // Nova Syntax Test File > "%SYNTAX_DIR%\src\syntax_test.nova"
echo // Tests all syntax highlighting patterns >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo. >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo /* Multi-line comment */ >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo /* Nested /^/* comment ^/*/ test */ >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo. >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo mod "syntax_test" { >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo     name = "Syntax Test" >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo     version = "1.0.0" >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo     description = "Tests all language features" >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo } >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo. >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo // Annotations >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo @EventHandler >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo @ClientOnly >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo @ServerOnly >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo @SubscribeEvent >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo. >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo // Types >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo item test_item: string = "test" >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo int count = 42 >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo float ratio = 1.5 >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo bool enabled = true >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo. >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo // Strings >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo string single = 'single quotes' >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo string double = "double quotes" >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo string interpolated = "Value: ${count}" >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo string escaped = "Line 1\nLine 2\tTab" >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo. >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo // Numbers >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo int hex = 0xFF >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo int binary = 0b1010 >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo float scientific = 1.5e10 >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo int underscore = 1_000_000 >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo. >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo // Operators and punctuation >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo item test_op { >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo     name = "Test" >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo     properties = { >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo         key1 = "value1", >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo         key2 = [1, 2, 3], >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo         nested = { inner = true } >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo     } >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo } >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo. >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo // Keywords >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo creative_tab test_tab { name = "test" } >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo recipe test_recipe { type = crafting_shaped } >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo entity test_entity { name = "Test" } >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo block test_block { hardness = 1.0 } >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo on game_start() { log("start") } >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo on player_join(player) { log(player.name) } >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo. >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo // Control flow (if supported) >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo if (enabled) { >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo     log("Enabled") >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo } else { >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo     log("Disabled") >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo } >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo. >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo for item in items { >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo     log(item.name) >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo } >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo. >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo // Function-like >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo function craft_result(input) -^> item { >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo     return input >> "%SYNTAX_DIR%\src\syntax_test.nova"
echo } >> "%SYNTAX_DIR%\src\syntax_test.nova"

echo.
echo ==========================================
echo Test projects created in %TEST_DIR%
echo ==========================================
echo.
echo Projects:
echo   - BasicMod        (simple mod, good for first test)
echo   - AdvancedMod     (complex mod, tests all features)
echo   - SyntaxTest      (syntax highlighting stress test)
echo.
echo Open these in Nova Studio via File ^> Open Project
pause