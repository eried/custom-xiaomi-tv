# Removes bloat/tracking for user 0 only (reversible: scripts\restore.ps1 or `pm install-existing <pkg>`).
param(
  [string]$Device = $env:RIEDTV_DEVICE,   # e.g. 192.168.1.50:5555
  [string]$Adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
)
if (-not $Device) { throw "Give -Device <ip:5555> or set RIEDTV_DEVICE" }
$remove = @(
  "com.miui.tv.analytics",            # Xiaomi analytics
  "com.xiaomi.statistic",             # Xiaomi statistics
  "com.android.tv.feedbackconsent",   # usage/diagnostics consent
  "com.google.android.feedback",      # Google feedback reporter
  "com.mitv.tvhome.michannel",        # Xiaomi channel promos
  "com.mitv.tvhome.mitvplus",         # Xiaomi TV+ (ad-supported channels)
  "com.mitv.tvhome.oemtab",           # Xiaomi promo tab in Google TV home
  "com.xm.webcontent",                # Xiaomi web content/ads
  "com.xiaomi.mimusic2",              # Mi Music
  "com.google.android.play.games",    # Play Games
  "com.android.printspooler",         # printing
  "com.android.healthconnect.controller",
  "com.android.health.connect.backuprestore",
  "com.amazon.amazonvideo.livingroom" # Prime Video (button -> Stremio)
)
foreach ($p in $remove) {
  $r = & $Adb -s $Device shell "pm uninstall -k --user 0 $p" 2>&1
  "{0,-45} {1}" -f $p, ($r -join ' ')
}
