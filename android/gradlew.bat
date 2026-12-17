@echo off
setlocal EnableExtensions
set "GRADLE_VERSION=9.5.0"
set "GRADLE_HOME=%USERPROFILE%\.gradle\site-diary\gradle-%GRADLE_VERSION%"
set "GRADLE_EXE=%GRADLE_HOME%\bin\gradle.bat"
if not exist "%GRADLE_EXE%" (
  echo Downloading Gradle %GRADLE_VERSION% ...
  set "ZIP=%TEMP%\gradle-%GRADLE_VERSION%-bin.zip"
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ProgressPreference='SilentlyContinue'; Invoke-WebRequest -Uri 'https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip' -OutFile '%TEMP%\gradle-%GRADLE_VERSION%-bin.zip'; Expand-Archive -LiteralPath '%TEMP%\gradle-%GRADLE_VERSION%-bin.zip' -DestinationPath '%USERPROFILE%\.gradle\site-diary' -Force"
  if errorlevel 1 exit /b 1
)
call "%GRADLE_EXE%" %*
exit /b %ERRORLEVEL%
