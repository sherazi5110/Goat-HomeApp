@echo off
setlocal
cd /d "%~dp0"
set "ADB=%~dp0platform-tools\adb.exe"
if not exist "%ADB%" ( echo ADB is missing. Run get-adb.bat first. & pause & exit /b 1 )
if not exist config.bat ( echo No config yet - running setup-config.bat first. & call setup-config.bat )
set "IP="
call config.bat >nul 2>&1
if "%IP%"=="" ( echo config.bat has no device address. Run setup-config.bat to fix it. & pause & exit /b 1 )
set "B=%~dp0backup"
if not exist "%B%" mkdir "%B%"
"%ADB%" connect %IP% >nul 2>&1
"%ADB%" -s %IP% get-state >nul 2>&1 || ( echo Can't reach the device at %IP%. & echo - Is it on and on the same Wi-Fi? & echo - Android 11+ / Google TV ^(Mi Box S 2nd gen, Chromecast^): run pair-device.bat first. & echo - Otherwise run find-projector.bat, then setup-config.bat. & pause & exit /b 1 )
"%ADB%" -s %IP% shell pm grant com.goat.home android.permission.WRITE_SECURE_SETTINGS >nul 2>&1
"%ADB%" -s %IP% shell cmd package set-home-activity com.goat.home/.HomeActivity
"%ADB%" -s %IP% shell settings put secure enabled_accessibility_services com.goat.home/com.goat.home.HomeButtonService
"%ADB%" -s %IP% shell settings put secure accessibility_enabled 1
rem -- the stock home screen off (it stays installed; use-original-home.bat turns it back on) --
"%ADB%" -s %IP% shell pm disable-user --user 0 com.google.android.tvlauncher >nul 2>&1
"%ADB%" -s %IP% shell pm disable-user --user 0 com.google.android.apps.tv.launcherx >nul 2>&1
"%ADB%" -s %IP% shell input keyevent KEYCODE_HOME
echo Goat Home App is the home screen again.
pause
