# Undo changes on the TV box.
#   .\restore.ps1                 re-installs every app removed by debloat.ps1
#   .\restore.ps1 -Packages a,b   re-installs just those packages
#   .\restore.ps1 -Launcher       puts back the stock Google TV launcher, screensaver and assistant, and
#                                 turns off the RIEDTV remote-button service (RIEDTV stays installed)
param(
  [string[]]$Packages,
  [switch]$Launcher,
  [string]$Device = $env:RIEDTV_DEVICE,   # e.g. 192.168.1.50:5555
  [string]$Adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
)
if (-not $Device) { throw "Give -Device <ip:5555> or set RIEDTV_DEVICE" }
function Invoke-Sh($cmd) { & $Adb -s $Device shell $cmd }

if ($Launcher) {
  Invoke-Sh "pm enable --user 0 com.google.android.apps.tv.launcherx"
  Invoke-Sh "pm enable --user 0 com.google.android.tungsten.setupwraith"
  Invoke-Sh "pm enable --user 0 com.google.android.katniss"
  Invoke-Sh "cmd package set-home-activity com.google.android.apps.tv.launcherx/.home.HomeActivity"
  Invoke-Sh "settings put secure screensaver_components com.google.android.apps.tv.dreamx/.service.Backdrop"
  Invoke-Sh "settings put secure voice_interaction_service com.google.android.katniss/.search.serviceapi.KatnissVoiceInteractionService"
  Invoke-Sh "settings put secure assistant com.google.android.katniss/.search.serviceapi.KatnissVoiceInteractionService"
  $svc = "no.ried.riedtv/no.ried.riedtv.service.KeyRemapService"
  $cur = (Invoke-Sh "settings get secure enabled_accessibility_services") -join ''
  $rest = ($cur -split ':' | Where-Object { $_ -and $_ -notmatch '^no\.ried\.riedtv/(no\.ried\.riedtv)?\.service\.KeyRemapService$' -and  # long or short form
                                                   $_ -ne 'null' }) -join ':'
  if ($rest) { Invoke-Sh "settings put secure enabled_accessibility_services $rest" } else { Invoke-Sh "settings delete secure enabled_accessibility_services" }
  Invoke-Sh "cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN"
  return
}

if (-not $Packages) {
  $Packages = (Select-String -Path (Join-Path $PSScriptRoot "debloat.ps1") -Pattern '^\s*"([\w\.]+)"').Matches | ForEach-Object { $_.Groups[1].Value }
}
foreach ($p in $Packages) {
  $r = & $Adb -s $Device shell "cmd package install-existing --user 0 $p" 2>&1
  "{0,-45} {1}" -f $p, ($r -join ' ')
}
