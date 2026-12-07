# Gen5W Basic Seat Comfort

Warm or cool front seats the moment you start the car, on Hyundai, Kia and Genesis cars with a Gen5W head unit. A NEMESIS package; on the car it's called **Basic Seat Comfort**.

Each time the car starts, it reads the outside temperature on the dashboard and:

- **at or below your heat temperature:** front seat heat on **High**, and the steering wheel heat on;
- **at or above your cooling temperature:** front seat ventilation on **High**;
- **in between:** nothing.

That's all it does: two temperatures, no levels to set. By DeFlight, LLC.

[![Donate with PayPal](https://img.shields.io/badge/Donate-PayPal-0070BA?logo=paypal&logoColor=white)](https://paypal.me/deflight) [![Sponsor on GitHub](https://img.shields.io/badge/Sponsor-GitHub-EA4AAA?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/DeFlight)

## Contents

- [The settings screen](#the-settings-screen)
- [When it turns things on](#when-it-turns-things-on)
- [Good to know](#good-to-know)
- [Requirements](#requirements) · [Compatibility](#compatibility) · [Install](#install)
- [Support](#support)

## The settings screen

Open **Basic Seat Comfort** with **Launch** on Gen5W Basic Seat Comfort in NEMESIS Manager (or its card on the ccNC home screen, if you use ccNC). It follows the car's day and night colours. Every change saves at once.

- **Heat: Off | On** and its temperature (**−** / **+**, default 45 °F): seat heat High and steering wheel heat on at or below it.
- **Cooling: Off | On** and its temperature (default 85 °F): seat ventilation High at or above it.
- **Passenger seat too** (default off): the passenger seat gets the same as the driver's.
- **Test heat**, **Test cooling**, **All off:** try it right now, without waiting for a start.
- **The status line** at the bottom: what happened at the last start or test, with the time and the temperature it used, for example `Start: 62°F (dash), nothing to do (heat at or below 55°F, cooling at or above 85°F)`.

## When it turns things on

- **A start** is the car turning on (its ignition going from off to on), or the head unit starting with the car already on. Turning the car off and on again counts, even when the screen stayed on in between.
- **The temperature** is the outside temperature the car shows on the dashboard. It's usually there within a few seconds of starting. If the dashboard hasn't shown one after 60 seconds, it uses the car's connected-services reading instead, and after 3 minutes with neither it does nothing that start.
- **Once per start.** It never turns anything off and never acts again during the drive. If you turn the seat down or off, it stays that way.

## Good to know

- **High only.** Heat goes to the highest level, ventilation to the highest level. Change it on the car as usual if that's too much.
- **Fahrenheit.** The temperatures are set in °F. A car showing °C works too; it's converted.
- **Seats your car doesn't have** (no ventilation, no heated wheel) just don't respond.
- **Settings stay** when you update.

## Requirements

- A Hyundai, Kia or Genesis with a **Gen5W** navigation head unit, heated (and for cooling, ventilated) front seats.
- **NEMESIS 1.17 or newer.** After a car firmware update, NEMESIS has to be installed again.
- No HMG-API needed.

## Compatibility

**Tested:**

| Car | Firmware |
|---|---|
| 2025 Hyundai Ioniq 6 Limited (US) | CEEV.USA.0000.V015.012.260507 |

**Should work on** other Gen5W cars with heated or ventilated front seats, but that's unconfirmed.

Tried it on another car, or something doesn't work? Please [report a bug](../../issues/new?template=bug-report.yml) or [say it works on your car](../../issues/new?template=works-on-my-car.yml). For a bug, the form asks for your settings, the status line and the Basic Seat Comfort log (NEMESIS Manager > Logs, `deflight.comfort`).

## Install

Download the files from [Releases](../../releases).

| File | For |
|---|---|
| `gen5w-basic-seats-comfort-v<version>-nemesis-only-usb.zip` | installing from NEMESIS with a USB drive |
| `gen5w-basic-seats-comfort-v<version>-nemesis-only-package.zip` | the NEMESIS package itself, for the Package Store or `nemesis install`. Not for unzipping onto a drive |

1. Unzip `gen5w-basic-seats-comfort-v<version>-nemesis-only-usb.zip` onto the top level of a FAT32 or exFAT USB drive, so the drive has `NEMESIS.data` and the `packages` folder at its top level. Keep only one NEMESIS package on the drive.
2. Once Android is up, plug the drive into the car and confirm the install of "Gen5W Basic Seat Comfort".
3. Open Basic Seat Comfort with **Launch** in NEMESIS Manager, set your temperatures, and try **Test heat** and **Test cooling**.

Updates install the same way and keep your settings. To remove it, uninstall Gen5W Basic Seat Comfort in NEMESIS Manager.

## How it works

- `root/java/com/deflight/comfort/root/Comfort.java`: the background service (NEMESIS `[service.0]`, root, started by `pkg/svc/comfort.sh`).
  - **Start:** reads the car's ignition every 2 s (`IBCMService.getIGNStatus`). If it can't be read: the head unit starting or waking from sleep.
  - **Temperature:** from the car's log since that start: the dashboard's `setOutsideTempUIAdvanced` line first; after 60 s the connected-services `"outTemperature"` value (°C), ignoring −40, which it reports before it has a reading.
  - **Seats and wheel:** the car's own calls, as its climate screen uses them: `IUSMService.setFrontSeatHeatDrvStep` / `setFrontSeatHeatAstStep` (2 off, 3–5 ventilation, 6–8 heat; High is 5 and 8) and `IVRService.set_StrgWhlHeated_Cmd_AVN`. Call numbers come from the car's own interfaces.
- `app/`: the settings screen. It saves `settings.properties`, which the service reads at each start. A test is a word (`heat`, `cool`, `off`) the screen leaves for the service, which writes the status line back.

## Building

`build.sh` makes the two zips and `SHA256SUMS` in `out/`. It needs JDK 17, Android build-tools, an API 19 `android.jar` and a signing keystore; the variables are listed at the top of the script. Keys never go in this repository.

## Support

Gen5W Basic Seat Comfort is free. If it's useful to you, you can leave a tip to support DeFlight's work on it and future mods: **[PayPal](https://paypal.me/deflight)** (one-time, no account needed) or **[GitHub Sponsors](https://github.com/sponsors/DeFlight)** (one-time or monthly, with a GitHub account). Tips are optional and don't unlock anything.

[![Donate with PayPal](https://img.shields.io/badge/Donate-PayPal-0070BA?logo=paypal&logoColor=white)](https://paypal.me/deflight) [![Sponsor on GitHub](https://img.shields.io/badge/Sponsor-GitHub-EA4AAA?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/DeFlight)

## Credits

- [xwtk/hmg_nemesis](https://github.com/xwtk/hmg_nemesis), NEMESIS, which installs and runs it.
- [eclipseempire/hkmc-coldstart-heat](https://github.com/eclipseempire/hkmc-coldstart-heat) found where the outside temperature appears in the car's log, the seat heat values and the "not ready" readings to skip. Basic Seat Comfort is written independently and contains no code from it.

## Disclaimer

Not affiliated with or endorsed by Hyundai, Kia or Genesis. Modifying your car's head unit is at your own risk.

## License

MIT, see [LICENSE](LICENSE).
