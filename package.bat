@echo off
setlocal
pushd "%~dp0" || exit /b 1

set "PACKAGE_JDK="
if defined JAVA_HOME call :checkJdk "%JAVA_HOME%"
if not defined PACKAGE_JDK (
    for /d %%J in ("%USERPROFILE%\.jdks\*21*") do if not defined PACKAGE_JDK call :checkJdk "%%~fJ"
)
if not defined PACKAGE_JDK (
    for /d %%J in ("%USERPROFILE%\.jdks\*") do if not defined PACKAGE_JDK call :checkJdk "%%~fJ"
)
if not defined PACKAGE_JDK (
    echo Packaging requires JDK 21 or later with jpackage.exe. Set JAVA_HOME to that JDK.
    popd
    exit /b 1
)

set "JAVA_HOME=%PACKAGE_JDK%"
set "PACKAGE_OUTPUT=%LOCALAPPDATA%\LibGdxTool\packages"
echo Packaging LibGdxLayoutEditor with "%JAVA_HOME%"
call gradlew.bat "-Dorg.gradle.java.home=%JAVA_HOME%" "-PjpackageOutputDir=%PACKAGE_OUTPUT%" :libGdxLayoutEditor:zipJpackage %*
set "PACKAGE_RESULT=%ERRORLEVEL%"
if "%PACKAGE_RESULT%"=="0" (
    echo Output: "%PACKAGE_OUTPUT%"
) else (
    echo Packaging failed with exit code %PACKAGE_RESULT%.
)
popd
exit /b %PACKAGE_RESULT%

:checkJdk
if not exist "%~1\bin\java.exe" exit /b 1
if not exist "%~1\bin\jpackage.exe" exit /b 1
if not exist "%~1\release" exit /b 1
for /f "tokens=2 delims==" %%V in ('findstr /b /c:"JAVA_VERSION=" "%~1\release"') do (
    for /f "tokens=1 delims=.-+" %%M in ("%%~V") do if %%M GEQ 21 set "PACKAGE_JDK=%~1"
)
exit /b 0
