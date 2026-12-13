@echo off
setlocal
cd /d "%~dp0"
set "JAVA_HOME=%USERPROFILE%\RaccoonPlaytest\jdk\jdk-11.0.33+10"
set "GRADLE_USER_HOME=%USERPROFILE%\RaccoonPlaytest\gradle-home"
echo Building and starting the Trash Panda Tracker Plugin Hub test (commit d26341c)...
echo The first start downloads RuneLite and can take a few minutes.
call gradlew.bat --no-daemon hubJar run
set "RC=%ERRORLEVEL%"
echo.
echo Finished with exit code %RC%.
pause
exit /b %RC%
