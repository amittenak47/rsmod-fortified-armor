@echo off
setlocal
cd /d "%~dp0"
set "JAVA_HOME=%CD%\.gradle\mod-tools\jdk-21.0.13.1+2"
set "PATH=%JAVA_HOME%\bin;%PATH%"
call code.cmd --profile "RS Mod" --new-window "." "content\skills\smithing\src\main\kotlin\org\rsmod\content\skills\smithing\ShardRecipe.kt"

