# Build RIEDTV and install it on the box. -Activate also makes it the HOME (see Task 12).
param(
  [string]$Device = $env:RIEDTV_DEVICE,   # e.g. 192.168.1.50:5555
  [string]$Adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe",
  [switch]$NoBuild,
  [switch]$Debug,   # debug build (enables test-only switches); default is the faster release build
  [switch]$Activate
)
if (-not $Device) { throw "Give -Device <ip:5555> or set RIEDTV_DEVICE" }
$ErrorActionPreference = "Stop"
$root = Resolve-Path (Join-Path $PSScriptRoot "..")
& $Adb connect $Device | Out-Null
if (-not $NoBuild) {
  Push-Location $root
  try { & .\gradlew.bat $(if ($Debug) { ':app:assembleDebug' } else { ':app:assembleRelease' }) -q; if ($LASTEXITCODE) { throw "build failed" } } finally { Pop-Location }
}
$apk = if ($Debug) { "$root\app\build\outputs\apk\debug\app-debug.apk" } else { "$root\app\build\outputs\apk\release\app-release.apk" }
# Release and debug are signed with the same debug key, so they replace each other in place (settings are kept).
& $Adb -s $Device install -r $apk
if ($LASTEXITCODE) { throw "install failed" }

function Invoke-Sh($cmd) { & $Adb -s $Device shell $cmd }
# Runtime permissions the launcher needs (voice search, own photo folder).
Invoke-Sh "pm grant no.ried.riedtv android.permission.RECORD_AUDIO" | Out-Null
Invoke-Sh "pm grant no.ried.riedtv android.permission.READ_MEDIA_IMAGES" | Out-Null
# App menu: last used / today / size need usage access.
Invoke-Sh "appops set no.ried.riedtv GET_USAGE_STATS allow" | Out-Null
# Wi-Fi name in Settings → Network needs location permission on Android 10+.
Invoke-Sh "pm grant no.ried.riedtv android.permission.ACCESS_FINE_LOCATION" | Out-Null
Invoke-Sh "mkdir -p /sdcard/RIEDTV/backgrounds" | Out-Null

# Remote-button service (accessibility) — keeps any other enabled services.
$svc = "no.ried.riedtv/no.ried.riedtv.service.KeyRemapService"
$cur = (Invoke-Sh "settings get secure enabled_accessibility_services") -join ''
# Android may list it in the long or the short form (no.ried.riedtv/.service.KeyRemapService).
if (-not ($cur -split ':' | Where-Object { $_ -match '^no\.ried\.riedtv/(no\.ried\.riedtv)?\.service\.KeyRemapService$' })) {
  $new = if ($cur -and $cur -ne 'null') { "$cur`:$svc" } else { $svc }
  Invoke-Sh "settings put secure enabled_accessibility_services $new" | Out-Null
  Invoke-Sh "settings put secure accessibility_enabled 1" | Out-Null
}
# Lets RIEDTV switch its remote-button service back on if the system clears it.
Invoke-Sh "pm grant no.ried.riedtv android.permission.WRITE_SECURE_SETTINGS" | Out-Null
# Voice button -> RIEDTV search: RIEDTV becomes the assistant (speech-to-text stays Google's recognizer).
$va = "no.ried.riedtv/.service.RiedVoiceInteractionService"
Invoke-Sh "settings put secure voice_interaction_service $va" | Out-Null
Invoke-Sh "settings put secure assistant $va" | Out-Null
# Google voice (Katniss) grabs the Voice key before anyone else; disable it for user 0 (restore.ps1 -Launcher re-enables).
Invoke-Sh "pm disable-user --user 0 com.google.android.katniss" | Out-Null
# RIEDTV screensaver.
Invoke-Sh "settings put secure screensaver_components no.ried.riedtv/.service.RiedDreamService" | Out-Null
Invoke-Sh "settings put secure screensaver_enabled 1" | Out-Null

if ($Activate) {
  Invoke-Sh "cmd package set-home-activity no.ried.riedtv/.MainActivity"
  Invoke-Sh "pm disable-user --user 0 com.google.android.apps.tv.launcherx"
  $homeAct = Invoke-Sh "cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN"
  if (($homeAct -join ' ') -match 'setupwraith') { Invoke-Sh "pm disable-user --user 0 com.google.android.tungsten.setupwraith" }
  Invoke-Sh "cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN"
}

# Android sometimes brings the replaced home screen back without registering it for key input: it shows, but the
# remote's arrows are dropped ("no window focus"). If RIEDTV is on screen and doesn't get keys, restart it.
# Only when RIEDTV is in front, so whatever else is playing is left alone.
Start-Sleep 3
$top = (Invoke-Sh "dumpsys activity activities | grep -m1 topResumedActivity") -join ' '
$focus = (Invoke-Sh "dumpsys input | grep -A1 FocusedWindows:") -join ' '
if ($top -match 'no\.ried\.riedtv/' -and $focus -notmatch 'no\.ried\.riedtv/') {
  Write-Host "RIEDTV is on screen without key input; restarting it"
  Invoke-Sh "am force-stop no.ried.riedtv; sleep 1; am start -a android.intent.action.MAIN -c android.intent.category.HOME" | Out-Null
  # A force-stop unbinds the remote-button service; writing the setting again binds it.
  $cur = (Invoke-Sh "settings get secure enabled_accessibility_services") -join ''
  Invoke-Sh "settings put secure enabled_accessibility_services $cur" | Out-Null
}
