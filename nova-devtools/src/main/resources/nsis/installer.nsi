; Nova Studio - Custom NSIS Template for jpackage
; Fixed installation logic for fresh install, upgrade, and silent install

!ifndef NSIS_CONFIG_CONST_DATA_PATH
  !define NSIS_CONFIG_CONST_DATA_PATH
!endif
!ifndef NSIS_CONFIG_LOG
  !define NSIS_CONFIG_LOG
!endif
!ifndef NSIS_CONFIG_LOG_MAXSIZE
  !define NSIS_CONFIG_LOG_MAXSIZE 1024
!endif
!ifndef NSIS_CONFIG_UNINSTALL_SUPPORT
  !define NSIS_CONFIG_UNINSTALL_SUPPORT
!endif
!ifndef NSIS_CONFIG_VISIBLE_SUPPORT
  !define NSIS_CONFIG_VISIBLE_SUPPORT
!endif
!ifndef NSIS_CONFIG_COMPONENTPAGE
  !define NSIS_CONFIG_COMPONENTPAGE
!endif
!ifndef NSIS_CONFIG_ENHANCEDUI_SUPPORT
  !define NSIS_CONFIG_ENHANCEDUI_SUPPORT
!endif

; Include standard NSIS libraries
!include "LogicLib.nsh"
!include "FileFunc.nsh"
!include "WinCore.nsh"
!include "x64.nsh"
!include "MUI2.nsh"

; Application metadata
!define APP_NAME "Nova Studio"
!define APP_VERSION "1.0.0"
!define APP_PUBLISHER "Nova Mod Loader Team"
!define APP_URL "https://nova-mod.dev"
!define APP_EXE "Nova Studio.exe"
!define LICENSE_FILE "license.txt"

; Installation directory - default to Program Files
InstallDir "$PROGRAMFILES64\${APP_NAME}"
; Read previous install directory from registry if exists
InstallDirRegKey HKLM "Software\${APP_NAME}" "InstallDir"

; Request application privileges for Windows Vista and later
RequestExecutionLevel admin

; Enable Windows 7+ taskbar progress
!define MUI_ICON "${NSISDIR}\Contrib\Graphics\Icons\modern-install.ico"
!define MUI_UNICON "${NSISDIR}\Contrib\Graphics\Icons\modern-uninstall.ico"

; Welcome page
!insertmacro MUI_PAGE_WELCOME
; License page
!insertmacro MUI_PAGE_LICENSE "${LICENSE_FILE}"
; Directory page - allows user to choose custom directory
!insertmacro MUI_PAGE_DIRECTORY
; Instfiles page
!insertmacro MUI_PAGE_INSTFILES
; Finish page
!define MUI_FINISHPAGE_RUN "$INSTDIR\${APP_EXE}"
!define MUI_FINISHPAGE_RUN_NOTCHECKED
!insertmacro MUI_PAGE_FINISH

; Uninstaller pages
!insertmacro MUI_UNPAGE_WELCOME
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_UNPAGE_FINISH

; Language files
!insertmacro MUI_LANGUAGE "English"

; Branding text
!define MUI_WELCOMEPAGE_TITLE "Welcome to the ${APP_NAME} Setup Wizard"
!define MUI_WELCOMEPAGE_TEXT "This wizard will guide you through the installation of ${APP_NAME} ${APP_VERSION}.$\n$\nClick Next to continue."
!define MUI_FINISHPAGE_TITLE "Completing the ${APP_NAME} Setup Wizard"
!define MUI_FINISHPAGE_TEXT "Setup has finished installing ${APP_NAME} ${APP_VERSION} on your computer.$\n$\nClick Finish to close this wizard."

; -----------------------------------------------------------------------------
; Custom .onInit - Handles fresh install, upgrade, and silent install
; -----------------------------------------------------------------------------
Function .onInit
    ; Use 64-bit registry view for uninstall keys (we're installing 64-bit app)
    SetRegView 64

    ; Check for admin rights (required for Program Files install)
    UserInfo::GetAccountType
    Pop $0
    ${If} $0 != "admin"
        ; Not admin - check if we're in silent mode
        StrCmp $CMDLINE "/S" 0 CheckSilent2
        Goto SilentMode
        CheckSilent2:
        StrCmp $CMDLINE "/SILENT" 0 InteractiveMode
        SilentMode:
        ; Silent mode: install to user profile instead
        StrCpy $INSTDIR "$LOCALAPPDATA\${APP_NAME}"
        Goto AdminCheckDone
        InteractiveMode:
        ; Interactive mode: request elevation
        ExecShell "runas" "$EXEPATH" $CMDLINE
        Quit
        AdminCheckDone:
    ${EndIf}

    ; Check for existing installation (64-bit registry view)
    ReadRegStr $1 HKLM "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}" "DisplayVersion"

    ; Also check 32-bit registry view (Wow6432Node) for older installations
    StrCmp $1 "" Check32Bit
        Goto ExistingInstallFound
    Check32Bit:
    SetRegView 32
    ReadRegStr $1 HKLM "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}" "DisplayVersion"
    SetRegView 64
    StrCmp $1 "" NoExistingInstall

    ExistingInstallFound:
        ; Check for silent mode
        StrCmp $CMDLINE "/S" 0 CheckSilent3
        Goto SilentUpgrade
        CheckSilent3:
        StrCmp $CMDLINE "/SILENT" 0 InteractiveUpgrade
        SilentUpgrade:
        Goto AfterUpgradeCheck
        InteractiveUpgrade:
        MessageBox MB_YESNO|MB_ICONQUESTION \
            "${APP_NAME} $1 is already installed.$\n$\nDo you want to upgrade to ${APP_VERSION}?" \
            IDNO +2
        Abort
        AfterUpgradeCheck:

    NoExistingInstall:

    ; Read previous install directory from registry (for upgrades) - check both views
    SetRegView 64
    ReadRegStr $2 HKLM "Software\${APP_NAME}" "InstallDir"
    StrCmp $2 "" Check32BitDir
        StrCpy $INSTDIR "$2"
        Goto DirCheckDone
    Check32BitDir:
    SetRegView 32
    ReadRegStr $2 HKLM "Software\${APP_NAME}" "InstallDir"
    StrCmp $2 "" DirCheckDone
        StrCpy $INSTDIR "$2"
    DirCheckDone:
    SetRegView 64

    ; Ensure INSTDIR is set for x64 if not already set
    ${If} ${RunningX64}
        StrCmp $INSTDIR "" 0 +2
        StrCpy $INSTDIR "$PROGRAMFILES64\${APP_NAME}"
    ${Else}
        StrCmp $INSTDIR "" 0 +2
        StrCpy $INSTDIR "$PROGRAMFILES\${APP_NAME}"
    ${EndIf}
FunctionEnd

; -----------------------------------------------------------------------------
; Installation sections
; -----------------------------------------------------------------------------
Section "MainApplication" SEC_MAIN
    ; Use 64-bit registry view for all registry operations
    SetRegView 64

    ; Set output path
    SetOutPath "$INSTDIR"

    ; Install application files from app subdirectory
    File /r "app\*"

    ; Write installation info to registry
    WriteRegStr HKLM "Software\${APP_NAME}" "InstallDir" "$INSTDIR"
    WriteRegStr HKLM "Software\${APP_NAME}" "Version" "${APP_VERSION}"
    WriteRegStr HKLM "Software\${APP_NAME}" "Publisher" "${APP_PUBLISHER}"
    WriteRegStr HKLM "Software\${APP_NAME}" "URL" "${APP_URL}"

    ; Register uninstaller
    WriteRegStr HKLM "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}" \
        "DisplayName" "${APP_NAME}"
    WriteRegStr HKLM "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}" \
        "DisplayVersion" "${APP_VERSION}"
    WriteRegStr HKLM "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}" \
        "Publisher" "${APP_PUBLISHER}"
    WriteRegStr HKLM "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}" \
        "URLInfoAbout" "${APP_URL}"
    WriteRegStr HKLM "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}" \
        "InstallLocation" "$INSTDIR"
    WriteRegStr HKLM "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}" \
        "UninstallString" "$INSTDIR\uninstall.exe"
    WriteRegStr HKLM "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}" \
        "QuietUninstallString" "$INSTDIR\uninstall.exe /S"
    WriteRegDWORD HKLM "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}" \
        "NoModify" 1
    WriteRegDWORD HKLM "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}" \
        "NoRepair" 1

    ; Create uninstaller
    WriteUninstaller "$INSTDIR\uninstall.exe"

    ; Create shortcuts (use correct executable name with space)
    CreateShortCut "$DESKTOP\${APP_NAME}.lnk" "$INSTDIR\${APP_EXE}" "" "$INSTDIR\${APP_EXE}" 0
    CreateDirectory "$SMPROGRAMS\${APP_NAME}"
    CreateShortCut "$SMPROGRAMS\${APP_NAME}\${APP_NAME}.lnk" "$INSTDIR\${APP_EXE}" "" "$INSTDIR\${APP_EXE}" 0
    CreateShortCut "$SMPROGRAMS\${APP_NAME}\Uninstall.lnk" "$INSTDIR\uninstall.exe" "" "$INSTDIR\uninstall.exe" 0
SectionEnd

; -----------------------------------------------------------------------------
; Uninstaller
; -----------------------------------------------------------------------------
Function un.onInit
    ; Use 64-bit registry view
    SetRegView 64

    ; Read install directory from registry
    ReadRegStr $INSTDIR HKLM "Software\${APP_NAME}" "InstallDir"
    ${If} $INSTDIR == ""
        ; Fallback: try 32-bit registry view
        SetRegView 32
        ReadRegStr $INSTDIR HKLM "Software\${APP_NAME}" "InstallDir"
        SetRegView 64
    ${EndIf}

    ${If} $INSTDIR == ""
        ; Fallback: try to get from uninstall registry (64-bit)
        ReadRegStr $INSTDIR HKLM "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}" "InstallLocation"
    ${EndIf}

    ${If} $INSTDIR == ""
        ; Fallback: try 32-bit uninstall registry
        SetRegView 32
        ReadRegStr $INSTDIR HKLM "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}" "InstallLocation"
        SetRegView 64
    ${EndIf}

    ; Check if running as admin (required for Program Files uninstall)
    UserInfo::GetAccountType
    Pop $0
    ${If} $0 != "admin"
        StrCmp $CMDLINE "/S" 0 CheckUnSilent2
        Goto UnSilentMode
        CheckUnSilent2:
        StrCmp $CMDLINE "/SILENT" 0 UnInteractiveMode
        UnSilentMode:
        ; In silent mode, just quit with error
        Quit
        UnInteractiveMode:
        MessageBox MB_ICONEXCLAMATION "Uninstaller requires administrator privileges.$\n$\nPlease run as administrator."
        Quit
    ${EndIf}
FunctionEnd

Section "Uninstall"
    ; Use 64-bit registry view
    SetRegView 64

    ; Remove application files
    ${If} $INSTDIR != ""
        RMDir /r "$INSTDIR"
    ${EndIf}

    ; Remove shortcuts
    Delete "$DESKTOP\${APP_NAME}.lnk"
    RMDir /r "$SMPROGRAMS\${APP_NAME}"

    ; Remove registry entries (64-bit view)
    DeleteRegKey HKLM "Software\${APP_NAME}"
    DeleteRegKey HKLM "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}"

    ; Also clean up 32-bit view if exists
    SetRegView 32
    DeleteRegKey HKLM "Software\${APP_NAME}"
    DeleteRegKey HKLM "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}"
    SetRegView 64

    ; Remove install directory if empty (but only if it's our default)
    ${If} $INSTDIR != ""
        StrCpy $0 "$PROGRAMFILES64\${APP_NAME}"
        ${If} $INSTDIR == $0
            RMDir "$INSTDIR"
        ${EndIf}
    ${EndIf}
SectionEnd

; -----------------------------------------------------------------------------
; Custom functions
; -----------------------------------------------------------------------------
Function CreateStartMenuShortcuts
    CreateDirectory "$SMPROGRAMS\${APP_NAME}"
    CreateShortCut "$SMPROGRAMS\${APP_NAME}\${APP_NAME}.lnk" "$INSTDIR\${APP_EXE}" "" "$INSTDIR\${APP_EXE}" 0
    CreateShortCut "$SMPROGRAMS\${APP_NAME}\Uninstall.lnk" "$INSTDIR\uninstall.exe" "" "$INSTDIR\uninstall.exe" 0
FunctionEnd

Function RemoveStartMenuShortcuts
    Delete "$SMPROGRAMS\${APP_NAME}\${APP_NAME}.lnk"
    Delete "$SMPROGRAMS\${APP_NAME}\Uninstall.lnk"
    RMDir "$SMPROGRAMS\${APP_NAME}"
FunctionEnd