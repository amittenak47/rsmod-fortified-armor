@echo off
setlocal
cd /d "%~dp0"
set "JAVA_HOME=%CD%\.gradle\mod-tools\jdk-21.0.13.1+2"
set "PATH=%JAVA_HOME%\bin;%PATH%"
call gradlew.bat --console=plain --max-workers=4 compileKotlin :engine:objtx:test :content:interfaces:bank:test :api:combat:combat-formulas:test :content:skills:smithing:test :api:player:test :api:registry:test :engine:game:test %*
set "result=%errorlevel%"
if not defined MOD_NO_PAUSE pause
exit /b %result%
