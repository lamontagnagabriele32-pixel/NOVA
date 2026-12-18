@echo off
REM Nova Studio - Windows 11 Visual Verification Checklist
REM Run this AFTER launching Nova Studio to verify all components

echo ==========================================
echo Nova Studio - Visual Verification Checklist
echo ==========================================
echo.
echo Run Nova Studio first, then check each item below.
echo Mark [PASS] or [FAIL] for each.
echo.

echo ============ WINDOW & THEME ============
echo [ ] 1. Window opens at 1200x800 (default) or saved size
echo [ ] 2. Title bar shows "Nova Studio"
echo [ ] 3. Window icon shows custom Nova icon (not generic Java)
echo [ ] 4. Dark theme applied: bg #0f172a, text #f8fafc
echo [ ] 5. No white flashes during startup
echo.

echo ============ MENU BAR ============
echo [ ] 6. File menu: New Project, Open Project, Save, Save As, Close, Exit
echo [ ] 7. Edit menu: Undo, Redo, Cut, Copy, Paste, Find, Replace
echo [ ] 8. View menu: Toggle Sidebar, Toggle Bottom Panel, Toggle Status Bar
echo [ ] 9. Run menu: Build (Ctrl+Shift+B), Run (F5), Hot Reload (Ctrl+R)
echo [ ] 10. Tools menu: Settings, Package Manager, Template Manager
echo [ ] 11. Help menu: About, Wiki, Keyboard Shortcuts
echo.

echo ============ ACTIVITY BAR (Sidebar Left) ============
echo [ ] 12. 5 icons visible: Explorer, Search, Source Control, Run, Extensions
echo [ ] 13. Hover shows tooltip with name + shortcut
echo [ ] 14. Click switches panels correctly
echo [ ] 15. Active tab highlighted (different bg)
echo [ ] 16. Explorer shows project tree when project open
echo [ ] 17. Search panel has search field + results list
echo [ ] 18. Source Control shows "Git integration coming soon"
echo [ ] 19. Run panel has Run/Debug/Build/Hot Reload buttons
echo [ ] 20. Extensions panel shows "Extension marketplace coming soon"
echo.

echo ============ EDITOR AREA (Center) ============
echo [ ] 21. Welcome screen shows when no project: "Welcome to Nova Studio"
echo [ ] 22. Welcome screen has: New Project, Open Project, Recent Projects
echo [ ] 23. Opening .nova file creates tab with filename
echo [ ] 24. Tab shows close button (x) on hover
echo [ ] 25. Multiple tabs work, switchable by click
echo [ ] 26. Tab close works (Ctrl+W or click x)
echo [ ] 27. Syntax highlighting for .nova files:
echo [ ]     - Keywords: mod, item, block, recipe, entity, creative_tab (purple)
echo [ ]     - Strings: "text" (green)
echo [ ]     - Numbers: 123, 1.5 (orange)
echo [ ]     - Comments: // comment, /* */ (gray)
echo [ ]     - Types: string, int, float, bool (cyan)
echo [ ]     - Annotations: @EventHandler (yellow)
echo [ ]     - Operators: = { } [ ] (white)
echo [ ] 28. Line numbers visible (if enabled in settings)
echo [ ] 29. Bracket matching highlights pairs
echo [ ] 30. Word wrap toggle works (View menu or settings)
echo.

echo ============ BOTTOM PANEL ============
echo [ ] 31. Panel tabs: Terminal, Problems, Output, Debug Console
echo [ ] 32. Package Manager, Template Manager, GUI Designer, Wiki, Plugin Manager, Settings
echo [ ] 33. Click tab switches content
echo [ ] 34. Panel can be resized (drag divider)
echo [ ] 35. Panel can be hidden/shown (View menu or button)
echo [ ] 36. Terminal: shows prompt, accepts commands
echo [ ] 37. Problems: shows errors/warnings from build
echo [ ] 38. Output: shows build output
echo [ ] 39. Debug Console: ready for debug session
echo.

echo ============ STATUS BAR (Bottom) ============
echo [ ] 40. Project name shown (or "No Project")
echo [ ] 41. Current file path shown
echo [ ] 42. Cursor position: Ln XX, Col XX
echo [ ] 43. Encoding: UTF-8
echo [ ] 44. Line ending: CRLF/LF
echo [ ] 45. Language: NOVA / Plain Text
echo [ ] 46. Theme toggle button (sun/moon icon)
echo [ ] 47. Time display updates
echo.

echo ============ PROJECT MANAGEMENT ============
echo [ ] 48. File > New Project opens dialog with 4 templates
echo [ ] 49. Templates: Basic Mod, Advanced Mod, Empty Mod, Library Mod
echo [ ] 50. Can choose project location and name
echo [ ] 51. Validation: name not empty, no invalid chars
echo [ ] 52. Project creates: nova.mod.json, src/main.nova
echo [ ] 53. Explorer tree populates with project files
echo [ ] 54. File > Open Project shows recent projects
echo [ ] 55. Opening project restores editor tabs
echo [ ] 56. Build (Ctrl+Shift+B) runs NovaCli build
echo [ ] 57. Build output appears in Problems/Output panels
echo [ ] 58. Run (F5) launches game process
echo.

echo ============ SETTINGS ============
echo [ ] 59. Tools > Settings opens settings panel
echo [ ] 60. Theme: Dark/Light/System dropdown works
echo [ ] 61. Editor: font family, size, tab size, line numbers
echo [ ] 62. Terminal: shell path, font size
echo [ ] 63. Build: Java home, build on save
echo [ ] 64. Settings persist after restart
echo [ ] 65. Export settings saves .properties file
echo [ ] 66. Import settings loads .properties file
echo.

echo ============ PERSISTENCE ============
echo [ ] 67. Window size/position restored on restart
echo [ ] 68. Sidebar width restored
echo [ ] 69. Bottom panel height restored
echo [ ] 70. Editor split position restored
echo [ ] 71. Open tabs restored (if auto-save enabled)
echo [ ] 72. Recent projects list persists
echo.

echo ==========================================
echo Verification complete.
echo Count PASS/FAIL and report any issues.
echo ==========================================
pause