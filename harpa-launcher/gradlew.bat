@rem Gradle wrapper script for Windows
@echo off
setlocal
set DIRNAME=%~dp0
set CLASSPATH=%DIRNAME%gradle\wrapper\gradle-wrapper.jar
if exist "%CLASSPATH%" (
    java -classpath "%CLASSPATH%" org.gradle.wrapper.GradleWrapperMain %*
) else (
    where gradle >nul 2>&1
    if %ERRORLEVEL% equ 0 (
        gradle %*
    ) else (
        echo Error: gradle-wrapper.jar not found. Run "gradle wrapper --gradle-version 8.7".
        exit /b 1
    )
)
endlocal
