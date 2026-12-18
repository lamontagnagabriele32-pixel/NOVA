# Nova Studio - Windows 11 Verification & Packaging Guide

This guide covers complete verification of Nova Studio on Windows 11, from build to packaging.

## Prerequisites

- **Windows 11** (21H2 or later)
- **JDK 17+** with `jpackage` (Oracle JDK, Eclipse Temurin, Liberica JDK Full)
- **ImageMagick** (for icon generation): `winget install ImageMagick`
- **Git Bash** or **PowerShell 7+** (for build script)

## Quick Start

```powershell
# 1. Clone and build
git clone <repo> Nova
cd Nova
.\scripts\build.sh

# 2. Generate icons
powershell -ExecutionPolicy Bypass -File .\scripts\windows\generate-icons.ps1 -UseImageMagick

# 3. Create test projects
.\scripts\windows\create-test-projects.bat

# 4. Run automated verification
powershell -ExecutionPolicy Bypass -File .\scripts\windows\auto-verify.ps1

# 5. Launch manually for visual verification
.\scripts\windows\launch-nova-studio.bat

# 6. Run visual checklist
.\scripts\windows\verify-checklist.bat

# 7. Create installer
.\scripts\windows\package-windows.bat
```

---

## Scripts Overview

| Script | Purpose |
|--------|---------|
| `launch-nova-studio.bat` | Launches IDE with correct classpath/module-path |
| `verify-checklist.bat` | Visual verification checklist (72 items) |
| `generate-icons.ps1` | Creates ICO/PNG icons from SVG |
| `create-test-projects.bat` | Creates 3 test projects for IDE testing |
| `auto-verify.ps1` | Automated headless verification |
| `package-windows.bat` | Creates Windows installer (.exe) via jpackage |

---

## Verification Checklist (72 Items)

### Window & Theme (5)
- [ ] Window opens at 1200×800 or saved size
- [ ] Title: "Nova Studio"
- [ ] Custom icon (not generic Java coffee cup)
- [ ] Dark theme: bg `#0f172a`, text `#f8fafc`
- [ ] No white flash on startup

### Menu Bar (6)
- [ ] File: New/Open/Save/Close/Exit
- [ ] Edit: Undo/Redo/Cut/Copy/Paste/Find/Replace
- [ ] View: Toggle Sidebar/Bottom Panel/Status Bar
- [ ] Run: Build (Ctrl+Shift+B), Run (F5), Hot Reload (Ctrl+R)
- [ ] Tools: Settings, Package Manager, Template Manager
- [ ] Help: About, Wiki, Keyboard Shortcuts

### Activity Bar (9)
- [ ] 5 icons: Explorer, Search, Source Control, Run, Extensions
- [ ] Tooltips with shortcuts
- [ ] Click switches panels
- [ ] Active tab highlighted
- [ ] Explorer shows project tree
- [ ] Search has field + results
- [ ] Source Control placeholder
- [ ] Run panel has 4 buttons
- [ ] Extensions placeholder

### Editor Area (10)
- [ ] Welcome screen when no project
- [ ] Welcome: New/Open/Recent
- [ ] .nova files open in tabs
- [ ] Tab close buttons work
- [ ] Multiple tabs switchable
- [ ] Syntax highlighting (7 token types)
- [ ] Line numbers toggle
- [ ] Bracket matching
- [ ] Word wrap toggle

### Bottom Panel (9)
- [ ] 10 tabs: Terminal, Problems, Output, Debug Console, Package Manager, Template Manager, GUI Designer, Wiki, Plugin Manager, Settings
- [ ] Tab switching works
- [ ] Resizable divider
- [ ] Hide/show works
- [ ] Terminal accepts commands
- [ ] Problems shows build errors
- [ ] Output shows build log
- [ ] Debug Console ready

### Status Bar (8)
- [ ] Project name / "No Project"
- [ ] Current file path
- [ ] Cursor: Ln XX, Col XX
- [ ] Encoding: UTF-8
- [ ] Line ending: CRLF/LF
- [ ] Language: NOVA/Plain Text
- [ ] Theme toggle button
- [ ] Live time display

### Project Management (11)
- [ ] New Project dialog: 4 templates
- [ ] Template selection works
- [ ] Location/name validation
- [ ] Creates nova.mod.json + main.nova
- [ ] Explorer populates
- [ ] Open Project shows recents
- [ ] Restores editor tabs
- [ ] Build runs NovaCli
- [ ] Build output in panels
- [ ] Run launches game

### Settings (8)
- [ ] Settings panel opens
- [ ] Theme dropdown: Dark/Light/System
- [ ] Editor: font, size, tabs, line numbers
- [ ] Terminal: shell, font size
- [ ] Build: Java home, build on save
- [ ] Persists after restart
- [ ] Export to .properties
- [ ] Import from .properties

### Persistence (6)
- [ ] Window size/position restored
- [ ] Sidebar width restored
- [ ] Bottom panel height restored
- [ ] Editor split restored
- [ ] Tabs restored (if auto-save)
- [ ] Recent projects persist

---

## Test Projects Created

```
%USERPROFILE%\NovaTestProjects\
├── BasicMod\          # Simple mod (item + block)
├── AdvancedMod\       # Complex mod (items, blocks, recipes, entities)
└── SyntaxTest\        # Syntax highlighting stress test
```

Open via **File → Open Project** in Nova Studio.

---

## Packaging (jpackage)

The `package-windows.bat` script:
1. Creates minimal JRE with `jlink`
2. Builds `.exe` installer with `jpackage`
3. Includes custom icon, shortcuts, start menu entry
4. Outputs to `build\nova-studio-installer\`

**Requirements:** JDK with `jpackage` (not all distributions include it).

**Recommended JDKs:**
- Eclipse Temurin 17+ (Full JRE)
- Liberica JDK Full
- Oracle JDK 17+

---

## Troubleshooting

### "java.library.path" errors
- Ensure `build\libs\native\` contains `glass.dll`, `prism_d3d.dll`, `javafx_font.dll`, etc.
- Re-download JavaFX SDK 21 for Windows if missing

### "Module javafx.web not found"
- Ensure `javafx.web.jar` is in `build\libs\`
- Check `--module-path` points to `build\libs`

### "No toolkit found" / "QuantumRenderer"
- GPU/driver issue - try `-Dprism.order=sw` for software rendering
- Ensure Windows graphics drivers are updated
- In VM: enable 3D acceleration

### Icon not showing
- Run `generate-icons.ps1 -UseImageMagick` after installing ImageMagick
- Verify `nova-studio.ico` exists in `nova-devtools\src\main\resources\icons\`

### Build fails
- Run `.\scripts\build.sh` from Git Bash or WSL
- Ensure JDK 17+ is in PATH
- Check `JAVA_HOME` is set

---

## Expected File Structure After Build

```
Nova/
├── build/
│   ├── classes/
│   │   ├── nova-devtools/
│   │   ├── nova-compiler/
│   │   ├── nova-api/
│   │   ├── testkit/
│   │   ├── nova-runtime/
│   │   ├── nova-protocol/
│   │   ├── nova-launcher/
│   │   └── nova-adapter/
│   ├── libs/
│   │   ├── asm-*.jar (5 files)
│   │   ├── gson-2.10.1.jar
│   │   ├── javafx.*.jar (7 files)
│   │   └── native/           # 40+ DLLs
│   ├── nova-studio-runtime/  # jlink output
│   └── nova-studio-installer/ # jpackage output
├── scripts/
│   └── windows/
│       ├── launch-nova-studio.bat
│       ├── verify-checklist.bat
│       ├── generate-icons.ps1
│       ├── create-test-projects.bat
│       ├── auto-verify.ps1
│       └── package-windows.bat
└── nova-devtools/
    └── src/main/resources/
        ├── themes/dark.css
        └── icons/
            ├── nova-studio-icon.svg
            ├── nova-studio.ico
            └── nova-studio.png
```

---

## Manual Test Procedure

1. **Launch**: Run `launch-nova-studio.bat`
2. **Wait**: 3-5 seconds for full initialization
3. **Verify**: Go through `verify-checklist.bat` items
4. **Test Project**: File → New Project → Basic Mod → Create
5. **Edit**: Open `src/main.nova`, verify highlighting
6. **Build**: Ctrl+Shift+B, check Problems/Output panels
7. **Run**: F5, verify game launches (closes immediately without Minecraft)
8. **Settings**: Tools → Settings, change theme, restart
9. **Persist**: Close, reopen, verify state restored
10. **Package**: Run `package-windows.bat`, install `.exe`, verify installed version

---

## Success Criteria

**Minimum Viable:**
- [ ] App launches without crash
- [ ] Dark theme renders correctly
- [ ] All 5 sidebar tabs switch
- [ ] Editor opens .nova with highlighting
- [ ] Bottom panel tabs switch
- [ ] Status bar shows info
- [ ] Settings persist

**Full Professional:**
- [ ] All 72 checklist items PASS
- [ ] Custom icon in titlebar/taskbar
- [ ] Installer creates shortcuts
- [ ] Installed version works identically
- [ ] No memory leaks after 30 min use
- [ ] Handles large .nova files (1000+ lines)

---

## Reporting Issues

For each FAIL item, record:
1. Checklist number
2. Expected behavior
3. Actual behavior
4. Screenshot (Win+Shift+S)
5. Error logs from `build\nova-studio-stderr.log`

---

## Next Steps After Verification

1. **GUI Designer** - Implement visual node editor in bottom panel
2. **Wiki Viewer** - Add markdown rendering with navigation
3. **Plugin Manager** - Dynamic plugin loading system
4. **IntelliSense** - Language server for NOVA
5. **Debugger** - Breakpoints, variables, call stack
6. **Terminal PTY** - Real terminal with conpty support
7. **CurseForge Integration** - Package manager with API

---

*Generated for Nova Studio v1.0.0 - Professional IDE for NOVA Mod Development*