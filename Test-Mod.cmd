@echo off
setlocal
cd /d "%~dp0"
set "JAVA_HOME=%CD%\.gradle\mod-tools\jdk-21.0.13.1+2"
set "PATH=%JAVA_HOME%\bin;%PATH%"
call gradlew.bat --console=plain --max-workers=4 :content:skills:smithing:test --rerun %*
set "result=%errorlevel%"
if "%result%"=="0" echo See content\skills\smithing\build\reports\tests\test\index.html for all results.
if not defined MOD_NO_PAUSE pause
exit /b %result%
