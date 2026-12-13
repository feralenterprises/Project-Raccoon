@echo off
setlocal
cd /d "%~dp0"
if exist "tpt-hub-test.zip" (
  echo Unpacking the test project...
  if exist "tpt-hub-test" rmdir /s /q "tpt-hub-test"
  powershell.exe -NoLogo -NoProfile -Command "Expand-Archive -LiteralPath '%~dp0tpt-hub-test.zip' -DestinationPath '%~dp0' -Force"
)
call "tpt-hub-test\run-hub-test.cmd"
