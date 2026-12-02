@echo off
setlocal
cd /d "%~dp0"

if exist "PharmaSync.exe" (
    set "PHARMASYNC_EXE=%~dp0PharmaSync.exe"
    goto launch
)

set "PHARMASYNC_UNPACK=%~dp0target\pharmasync-launch-1.3"
set "PHARMASYNC_EXE=%PHARMASYNC_UNPACK%\PharmaSync\PharmaSync.exe"
if exist "%PHARMASYNC_UNPACK%\.ready" if exist "%PHARMASYNC_EXE%" goto launch

set "PHARMASYNC_ARCHIVE="
if exist "%~dp0..\PharmaSync-Windows.zip" set "PHARMASYNC_ARCHIVE=%~dp0..\PharmaSync-Windows.zip"
if exist "%~dp0PharmaSync-Windows.zip" set "PHARMASYNC_ARCHIVE=%~dp0PharmaSync-Windows.zip"

if defined PHARMASYNC_ARCHIVE (
    echo Preparing PharmaSync for the first launch...
    powershell.exe -NoProfile -Command "$ErrorActionPreference = 'Stop'; Expand-Archive -LiteralPath $env:PHARMASYNC_ARCHIVE -DestinationPath $env:PHARMASYNC_UNPACK -Force"
    if errorlevel 1 goto failed
    if not exist "%PHARMASYNC_EXE%" goto failed
    type nul > "%PHARMASYNC_UNPACK%\.ready"
    goto launch
)

if exist "target\pharmasync-staff-package\PharmaSync\PharmaSync.exe" (
    set "PHARMASYNC_EXE=%~dp0target\pharmasync-staff-package\PharmaSync\PharmaSync.exe"
    goto launch
)

where mvn.cmd >nul 2>&1
if errorlevel 1 (
    echo Put PharmaSync-Windows.zip in this folder or its parent, then try again.
    echo To run from source, install JDK 23 or newer and put Maven on PATH.
    goto failed
)
call mvn.cmd javafx:run
if errorlevel 1 goto failed
exit /b 0

:launch
start "" "%PHARMASYNC_EXE%"
if errorlevel 1 goto failed
exit /b 0

:failed
echo.
echo PharmaSync could not start. See the message above.
pause
exit /b 1
