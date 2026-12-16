# RIEDTV

Home screen for the [**Xiaomi TV Box S (3rd gen)**](https://s.click.aliexpress.com/e/_c3qaDPUN).

![Home screen](docs/screenshots/home.jpg)

## What

- **Home**: your apps, "continue watching" from Stremio, and film
  suggestions
- **Left panel** (press Left from the first app):
  - **TV inputs**: switch the TV to another HDMI device
  - **System monitor**: live CPU and memory graph
  - **Running apps**: see what is open
- **Right panel**: quick settings. You can set the network, background, etc

  ![Settings panel](https://github.com/user-attachments/assets/b61798c6-c8ae-484a-a7f2-467a9bb49b99)

- **Movie Roulette**: picks a film for tonight. Uses free OMDb and TMDB keys (see [Install](docs/INSTALL.md)).

  ![Movie Roulette filters](docs/screenshots/movie-roulette.jpg)

- **Remote buttons**: remap the remote's app buttons (for example the Prime Video button) to any app.
- **Also**: voice search, its own screensaver, and a boot intro.

## Install

You need a PC on the same network as the TV, `adb`, and JDK 17.

1. On the TV, turn on Developer options and USB / network debugging.
2. From the repo root:

   ```powershell
   .\scripts\install.ps1 -Device <tv-ip>:5555              # build and install
   .\scripts\install.ps1 -Device <tv-ip>:5555 -NoBuild -Activate   # make it the home screen
   ```

Full steps: **[docs/INSTALL.md](docs/INSTALL.md)**.

## Notes

- Built and tested on a Xiaomi TV Box S (3rd gen), Android 14. Other Google TV boxes should work. `debloat.ps1`
  removes Xiaomi-specific apps, so read it before running it elsewhere.

## License

[MIT](LICENSE)
