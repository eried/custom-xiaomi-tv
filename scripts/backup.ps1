# Read-only backup of the TV box: package lists, settings, and every APK (incl. splits).
param(
  [string]$Device = $env:RIEDTV_DEVICE,   # e.g. 192.168.1.50:5555
  [string]$Adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
)
if (-not $Device) { throw "Give -Device <ip:5555> or set RIEDTV_DEVICE" }
$ErrorActionPreference = "Continue"
$root = Join-Path $PSScriptRoot "..\backup\$(Get-Date -Format yyyyMMdd-HHmm)"
New-Item -ItemType Directory -Force "$root\apks" | Out-Null
function Invoke-Sh($cmd) { & $Adb -s $Device shell $cmd }

Invoke-Sh "getprop" > "$root\getprop.txt"
Invoke-Sh "pm list packages -f -u -i --show-versioncode" > "$root\packages-all.txt"
Invoke-Sh "pm list packages -d" > "$root\packages-disabled.txt"
Invoke-Sh "pm list packages -3" > "$root\packages-user.txt"
Invoke-Sh "pm list packages -s" > "$root\packages-system.txt"
foreach ($ns in "system","secure","global") { Invoke-Sh "settings list $ns" > "$root\settings-$ns.txt" }
Invoke-Sh "cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN" > "$root\home-launcher.txt"
Invoke-Sh "dumpsys package" > "$root\dumpsys-package.txt"

$pkgs = (Invoke-Sh "pm list packages -u") | ForEach-Object { $_ -replace '^package:','' } | Where-Object { $_ }
$i = 0
foreach ($p in $pkgs) {
  $i++
  $dir = Join-Path "$root\apks" $p
  New-Item -ItemType Directory -Force $dir | Out-Null
  $paths = (Invoke-Sh "pm path $p") | ForEach-Object { $_ -replace '^package:','' } | Where-Object { $_ }
  foreach ($ap in $paths) { & $Adb -s $Device pull $ap $dir 2>&1 | Out-Null }
  Write-Output "[$i/$($pkgs.Count)] $p ($($paths.Count) file(s))"
}
Write-Output "DONE -> $root"
