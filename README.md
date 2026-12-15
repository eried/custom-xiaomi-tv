# RIEDTV

A calm, ad-free home screen (launcher) for the **Xiaomi TV Box S (3rd gen)** and other Google TV / Android TV boxes.
It replaces the stock Google TV home with your apps, what to keep watching, aurora photos in the background, and a
few extras that the stock home doesn't have.

![Home screen](docs/screenshots/home.jpg)

## What it does

- **Home**: your apps in one row (add, remove and reorder them), "continue watching" from Stremio, and film
  suggestions. Aurora photos from Wikimedia Commons drift in the background.
- **Left panel** (press Left from the first app):
  - **TV inputs**: switch the TV to another HDMI device, such as a game console, or back to the box.
  - **System monitor**: live CPU and memory graph. OK opens Android's app list.
  - **Running apps**: see what is open and close it.
- **Right panel** (press Right from the last item): quick settings. You can set the network, background,
  screensaver, sleep timer, sounds, remote buttons, Stremio account and TV options.

  ![Settings panel](docs/screenshots/settings-panel.jpg)

- **TV input button**: a remote button switches the TV's HDMI input (over HDMI-CEC) from any app.
  - One press shows the inputs with the next one picked.
  - Each press picks the next input. Landing back on the current one cancels.
  - After a second without a press it switches. It checks the TV really moved, retries once if it didn't, and
    tells you if the device didn't answer.
- **Device that turns the TV on keeps it**: if a console turns the TV on and the box wakes up with it, RIEDTV
  hands the screen straight back to the console. This is on by default and can be turned off in Settings → TV.
- **Movie Roulette**: picks a film for tonight. Filter by genre, year, IMDb, critics and audience scores, then
  spin. Uses free OMDb and TMDB keys (see [Install](docs/INSTALL.md)).

  ![Movie Roulette filters](docs/screenshots/movie-roulette.jpg)

- **Remote buttons**: remap the remote's app buttons (for example the Prime Video button) to any app.
- **Also**: voice search, its own screensaver, and a boot intro.

## Install

You need a Windows PC on the same network as the TV, `adb`, and JDK 17.

1. On the TV, turn on Developer options and USB / network debugging.
2. From the repo root:

   ```powershell
   .\scripts\install.ps1 -Device <tv-ip>:5555              # build and install
   .\scripts\install.ps1 -Device <tv-ip>:5555 -NoBuild -Activate   # make it the home screen
   ```

Full steps, optional keys, backup and how to go back to the stock launcher: **[docs/INSTALL.md](docs/INSTALL.md)**.

## Notes

- Built and tested on a Xiaomi TV Box S (3rd gen), Android 14. Other Google TV boxes should work. `debloat.ps1`
  removes Xiaomi-specific apps, so read it before running it elsewhere.
- Your keys and logins stay on the TV. `secrets.properties` (optional build-time keys) is git-ignored.
- Kotlin + Jetpack Compose for TV.

## License

[MIT](LICENSE)
