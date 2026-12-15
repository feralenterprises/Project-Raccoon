@echo off
setlocal EnableExtensions DisableDelayedExpansion
set "check="
if /i "%~1"=="--check" set "check=-CheckOnly"
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0playtest\Start-OwnerPlaytest.ps1" %check%
set "rc=%ERRORLEVEL%"
if not "%rc%"=="0" if not defined check pause
exit /b %rc%
