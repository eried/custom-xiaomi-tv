# Installing RIEDTV on another TV

RIEDTV is a launcher for Android TV / Google TV devices (Android 9 or newer). It was built on a Xiaomi TV Box S (3rd gen),
but any Google TV box should work. The steps below run from a Windows PC on the same network as the TV.

## 1. On the PC (once)

1. Install **Android Studio** (it brings the Android SDK and `adb`) or just the SDK platform-tools.
   The scripts expect adb at `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe`; pass `-Adb <path>` otherwise.
2. Install a **JDK 17** and point `JAVA_HOME` to it.
3. Clone this repo (`main` branch).
4. Optional, for Movie Roulette: create `secrets.properties` in the repo root (it is git-ignored, never commit it):

   ```properties
   omdb.key=YOUR_OMDB_KEY
   tmdb.key=YOUR_TMDB_KEY
   ```

   Free keys: https://www.omdbapi.com/apikey.aspx and https://www.themoviedb.org/settings/api.
   You can also leave this out and type the keys later on the TV (Settings → keys, there is a QR code for the phone).

## 2. On the TV (once)

1. Settings → System → About → click **Android TV OS build** 7 times to turn on Developer options.
2. Settings → System → Developer options → turn on **USB debugging** (and **Network debugging** if listed).
3. Find the TV's IP address: Settings → Network & Internet → your network.

## 3. Install

From the repo root in PowerShell (replace the IP with your TV's):

```powershell
.\scripts\install.ps1 -Device 192.168.1.50:5555
```

The first time, the TV shows **"Allow USB debugging?"**: tick *Always allow from this computer* and accept,
then run the command again.

This builds the app, installs it, and grants what it needs: voice search, the remote-button service, the screensaver,
usage access for the app menu and Wi-Fi name.

To make RIEDTV the home screen (replaces the Google TV launcher when you press Home):

```powershell
.\scripts\install.ps1 -Device 192.168.1.50:5555 -NoBuild -Activate
```

Updating later is the same first command; settings are kept.

## 4. First start

- **Stremio** (Up next / continue watching): open RIEDTV Settings and link your account. The TV shows a code that you
  approve at link.stremio.com. The login stays on the TV.
- **Movie Roulette**: works once the OMDb/TMDB keys are set (step 1.4 or in Settings).
- Own backgrounds: put photos in `/sdcard/RIEDTV/backgrounds` on the TV.

## Optional scripts

All take `-Device <ip>:5555`.

| Script | What it does |
|---|---|
| `scripts\backup.ps1` | Read-only backup of the TV (package list, settings, every APK) into `backup\` |
| `scripts\debloat.ps1` | Removes Xiaomi/Google tracking and promo apps (reversible); package names are Xiaomi-specific |
| `scripts\restore.ps1` | Re-installs what debloat removed |
| `scripts\restore.ps1 -Launcher` | Brings back the stock Google TV launcher, screensaver and assistant |

Run `backup.ps1` before `debloat.ps1` or `-Activate` on a new TV.

## Going back to the stock launcher

```powershell
.\scripts\restore.ps1 -Device 192.168.1.50:5555 -Launcher
```

RIEDTV stays installed; uninstall it from the TV's app settings if you want it gone.
