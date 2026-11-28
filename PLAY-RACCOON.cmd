@echo off
setlocal EnableExtensions DisableDelayedExpansion
rem Play Old School RuneScape with Raccoon: the same checked candidate as START-R02.cmd, in your own RuneLite folder
rem with your own settings, Plugin Hub plugins and saved sign-in (as Burrow's developer client). Steps: playtest\OWNER-INSTRUCTIONS.md
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0playtest\Start-OwnerPlaytest.ps1" -Mode Play
set "R02_EXIT=%ERRORLEVEL%"
echo.
if not "%R02_EXIT%"=="0" echo Raccoon stopped with exit code %R02_EXIT%. Keep the message above for Solis.
rem Always wait: the gameplay result (logged in, live data) is printed above when the client closes.
pause
exit /b %R02_EXIT%
