@echo off
setlocal EnableExtensions DisableDelayedExpansion
rem Play Old School RuneScape with Raccoon: the same checked candidate as START-R02.cmd, in Raccoon's own play profile.
rem You sign in with RuneLite's own Jagex Accounts button (Jagex's sign-in window). Steps: playtest\OWNER-INSTRUCTIONS.md
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0playtest\Start-OwnerPlaytest.ps1" -Mode Play
set "R02_EXIT=%ERRORLEVEL%"
if not "%R02_EXIT%"=="0" (
  echo.
  echo Raccoon stopped with exit code %R02_EXIT%. Keep the message above for Solis.
  pause
)
exit /b %R02_EXIT%
