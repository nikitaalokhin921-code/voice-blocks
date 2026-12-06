@echo off
setlocal
set "JAR=%~dp0voice-blocks-1.0.0+1.21.4.jar"
set "MODS=%APPDATA%\.minecraft\mods"
if not "%~1"=="" set "MODS=%~1"
if not exist "%MODS%" mkdir "%MODS%"
copy /Y "%JAR%" "%MODS%\" >nul
echo Voice Blocks copied to: %MODS%
echo.
echo You also need Fabric API for 1.21.4 in the same mods folder:
echo   https://modrinth.com/mod/fabric-api/versions?g=1.21.4^&l=fabric
echo.
echo Using a launcher with its own profiles (like Aurora)? Drag the jar into that profile's mods folder,
echo or run:  install.bat "C:\path\to\profile\mods"
explorer "%MODS%"
pause
