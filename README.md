# Gen5W Basic Seat Comfort

Warm or cool front seats the moment you start the car, on Hyundai, Kia and Genesis cars with a Gen5W head unit: as an [HMG-API](https://github.com/Open-HMG/HMG-API) mod or as a NEMESIS package on its own. On the car it's called **Basic Seat Comfort**.

Each time the car starts, it reads the outside temperature on the dashboard and:

- **at or below your heat temperature:** front seat heat on at the level you pick (**Low**, **Medium** or **High**), and the steering wheel heat on if you want it;
- **at or above your cooling temperature:** front seat ventilation on at the level you pick;
- **in between:** nothing.

That's all it does: two temperatures and a level for each. By DeFlight, LLC.

[![Donate with PayPal](https://img.shields.io/badge/Donate-PayPal-0070BA?logo=paypal&logoColor=white)](https://paypal.me/deflight) [![Sponsor on GitHub](https://img.shields.io/badge/Sponsor-GitHub-EA4AAA?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/DeFlight)

> [!NOTE]
> **Two versions, same Basic Seat Comfort.** Install **one**, not both:
> - **With HMG-API:** the HMG-API mod, with its Basic Seat Comfort tile in the app menu. It reads the car and sends the seat commands through HMG-API's vehicle service, so HMG-API asks you to allow them.
> - **NEMESIS only:** a NEMESIS package that needs no HMG-API. Open it with **Launch** in NEMESIS Manager.

## Contents

- [The settings screen](#the-settings-screen)
- [When it turns things on](#when-it-turns-things-on)
- [Good to know](#good-to-know)
- [Requirements](#requirements) · [Compatibility](#compatibility) · [Install](#install)
- [Support](#support)

## The settings screen

![Basic Seat Comfort's screen at night](docs/img/screen-night.png)

<details><summary>In the day colours</summary>

![Basic Seat Comfort's screen in the day](docs/img/screen-day.png)

</details>

Open the **Basic Seat Comfort** tile in the car's app menu (NEMESIS only: **Launch** on Gen5W Basic Seat Comfort in NEMESIS Manager, or its card on the ccNC home screen if you use ccNC). It follows the car's day and night colours. Every change saves at once.

- **Current** (top right): what the driver's seat, the passenger's seat and the steering wheel heat are doing now, for example `Heat High`, `Vent Low` or `Off`. `--` when the car hasn't said yet. The car doesn't have to be on. The steering wheel shows once the car has sent its heating status (it sends it when the wheel heat changes).
- **Outside now** (top right): the outside temperature the car shows, whenever the screen is on; the car doesn't have to be on. `--` when the car has no reading yet.
- **°F | °C** (top right): how every temperature on the screen is shown and set. Default °F.
- **Heat: Off | On** and its temperature (**−** / **+**, default 45 °F): seat heat on at or below it, at the **Seat heat level** you pick (**Low | Medium | High**, default High).
  - **Steering wheel heat too** (default on): turn it off to heat the seat only.
  - **Passenger seat too** (default off): the passenger seat gets the same heat as the driver's.
- **Cooling: Off | On** and its temperature (default 85 °F): seat ventilation on at or above it, at the **Seat ventilation level** you pick (default High).
  - **Passenger seat too** (default off): the passenger seat gets the same ventilation as the driver's.

Updating from 1.1.0, both **Passenger seat too** boxes start the way your one passenger setting was.

## When it turns things on

- **A start** is the car turning on (its ignition going from off to on), or the head unit starting with the car already on. Turning the car off and on again counts, even when the screen stayed on in between.
- **The temperature** is the outside temperature the car shows. It's usually there within a few seconds of starting; after 3 minutes with none it does nothing that start. With HMG-API it's HMG-API's `outside_temp_f` reading (from climate control). NEMESIS only, it's the dashboard's; if the dashboard hasn't shown one after 60 seconds, the car's connected-services reading instead.
- **Once per start.** It never turns anything off and never acts again during the drive. If you turn the seat down or off, it stays that way.

## Good to know

- **Levels.** Heat and ventilation each go to the level you pick, High by default, so an update from 1.1.0 behaves the same until you change it. Change it on the car as usual if you want something different for the drive.
- **Seats with two levels.** If a seat has only Low and High, **Medium** isn't available there. With HMG-API it's refused and the seat gets High instead. NEMESIS only, it sends the Medium step as is; if your seat ignores it, pick Low or High.
- **°F or °C.** Pick either on the screen; the car's own unit doesn't matter, it's converted.
- **Seats your car doesn't have** (no ventilation, no heated wheel) just don't respond.
- **Settings stay** when you update.

## Requirements

**Both versions:** a Hyundai, Kia or Genesis with a **Gen5W** navigation head unit, heated (and for cooling, ventilated) front seats.

**With HMG-API:**

- **[HMG-API](https://github.com/Open-HMG/HMG-API)** installed ([Installing HMG-API](https://github.com/Open-HMG/HMG-API/wiki/Installing-HMG-API)), with its vehicle readings and the `seat_heat`, `seat_vent` and `wheel_heat` commands. After a car firmware update, HMG-API has to be installed again.
- **Allow the seat commands** when HMG-API asks (or in the HMG-API app's vehicle settings). Until you do, nothing changes on the car and the service's log shows HMG-API's "refused".

**NEMESIS only:**

- **NEMESIS 1.17 or newer.** After a car firmware update, NEMESIS has to be installed again.
- No HMG-API needed.

## Compatibility

**Tested:**

| Car | Firmware | Version |
|---|---|---|
| 2025 Hyundai Ioniq 6 Limited (US) | CEEV.USA.0000.V015.012.260507 | NEMESIS only |

**Should work on** other Gen5W cars with heated or ventilated front seats, but that's unconfirmed.

Tried it on another car, or something doesn't work? Please [report a bug](../../issues/new?template=bug-report.yml) or [say it works on your car](../../issues/new?template=works-on-my-car.yml). For a bug, the form asks for your settings and the Basic Seat Comfort log: the service's log in the HMG-API app, or `comfort.log` from NEMESIS Manager's Logs with the NEMESIS-only version.

## Install

Pick **one** version. Download its files from [Releases](../../releases).

| File | Version | For |
|---|---|---|
| `gen5w-basic-seats-comfort-v<version>-hmgapi-usb.zip` | With HMG-API | installing from the HMG-API app with a USB drive |
| `gen5w-basic-seats-comfort-v<version>.zip` | With HMG-API | the signed mod on its own |
| `gen5w-basic-seats-comfort-v<version>-nemesis-only-usb.zip` | NEMESIS only | installing from NEMESIS with a USB drive |
| `gen5w-basic-seats-comfort-v<version>-nemesis-only-package.zip` | NEMESIS only | the NEMESIS package itself, for the Package Store or `nemesis install`. Not for unzipping onto a drive |

### With HMG-API

Install [HMG-API](https://github.com/Open-HMG/HMG-API/wiki/Installing-HMG-API) first. If the NEMESIS-only version is installed, remove it first.

1. Unzip `gen5w-basic-seats-comfort-v<version>-hmgapi-usb.zip` onto the top level of a FAT32 or exFAT USB drive, so the drive has `HMGAPI/updates/gen5w-basic-seats-comfort-v<version>.zip`.
2. Plug the drive into the car and install the mod from the updates page in the HMG-API app.
3. Tap **Apply changes**, and **restart the head unit** so the **Basic Seat Comfort** tile shows up.
4. Open it and set your temperatures and levels. Allow the seat commands when HMG-API asks.

To remove it, use **Remove** on Gen5W Basic Seat Comfort in the HMG-API app.

### NEMESIS only

No HMG-API needed. If the HMG-API version is installed, remove it first.

1. Unzip `gen5w-basic-seats-comfort-v<version>-nemesis-only-usb.zip` onto the top level of a FAT32 or exFAT USB drive, so the drive has `NEMESIS.data` and the `packages` folder at its top level. Keep only one NEMESIS package on the drive.
2. Once Android is up, plug the drive into the car and confirm the install of "Gen5W Basic Seat Comfort".
3. When NEMESIS counts down to restart the head unit, tap **Restart Now**. Basic Seat Comfort doesn't work until the head unit restarts (with **Later**, it starts working at the next restart).
4. Open Basic Seat Comfort with **Launch** in NEMESIS Manager and set your temperatures and levels.

To remove it, uninstall Gen5W Basic Seat Comfort in NEMESIS Manager.

Updates install the same way, restart included. NEMESIS clears the app's own data when it updates a package, so from 1.2.4 the service keeps a copy of your settings in `/data/local/deflight-comfort/` and puts it back after the restart. The update to 1.2.4 itself still starts from the defaults, once.

## How it works

The two versions share the app and the service; the service picks its way by where it runs.

**With HMG-API:** everything goes through HMG-API, as its mod rules ask: no root and no calls of its own to the car.
- **Start:** HMG-API's `hv.ready` reading turning on, checked every 2 s.
- **Temperature:** HMG-API's `outside_temp_f` (climate control's; HMG-API already skips its "no reading yet" value).
- **Current:** HMG-API's `seat_state.driver`, `seat_state.passenger` and `wheel_heat` readings.
- **Seats and wheel:** `hmgapid vehicle-do seat_heat <seat> low|medium|high`, `seat_vent <seat> low|medium|high`, `wheel_heat on` (all listed in `mod.json`, with the owner's consent).
- **Settings, and the outside temperature and Current shown on the screen:** HMG-API's saved values for the mod (`settings.json`, all private: the screen is the app).

**NEMESIS only:** a root service (NEMESIS `[service.0]`).
- **Start:** the car's ignition every 2 s (`IBCMService.getIGNStatus`). If it can't be read: the head unit starting or waking from sleep.
- **Temperature:** from the car's log since that start: the dashboard's `setOutsideTempUIAdvanced` line first; after 60 s the connected-services `"outTemperature"` value (°C), ignoring −40, which it reports before it has a reading.
- **Seats and wheel:** the car's own calls, as its climate screen uses them: `IUSMService.setFrontSeatHeatDrvStep` / `setFrontSeatHeatAstStep` (2 off, 3–5 ventilation low–high, 6–8 heat low–high; High is 5 and 8) and `IVRService.set_StrgWhlHeated_Cmd_AVN`. Call numbers come from the car's own interfaces.
- **Outside now on the screen:** climate control's own reading (`IDATCService.registerDATCListener`, `onDatcStatus`, sent as soon as it's registered), the car's log only until then.
- **Current:** body control's `IBCMService.getDrvSeatHeatState` / `getAstSeatHeatState` for the seats. The steering wheel heat has no getter: the service registers with body control (`registerBCMListener`) and reads its heating status push (`onRemoteTeleHeatingStatusChanged`).
- **Settings, and the outside temperature and Current shown on the screen (`outside.txt` every 15 s, `now.txt` every 4 s, car on or not):** files in the app's own folder.

Files, in `gen5w-basic-seats-comfort/`: `root/java/.../Comfort.java` (the service), `app/` (the screen; `Route.java` says which version it's built for), `common/.../Daemon.java` (HMG-API's daemon, HMG-API version only), `mod.json`, `settings.json` and `svc/` (the HMG-API mod), `pkg/` (the NEMESIS package).

## Building

`gen5w-basic-seats-comfort/build.sh` makes both versions' zips and `SHA256SUMS` in `out/`. It needs JDK 17, Android build-tools, an API 19 `android.jar`, the app's signing keystore and, for the HMG-API mod, HMG-API's mod SDK and an author key; the variables are listed at the top of the script. Keys never go in this repository.

## Support

Gen5W Basic Seat Comfort is free. If it's useful to you, you can leave a tip to support DeFlight's work on it and future mods: **[PayPal](https://paypal.me/deflight)** (one-time, no account needed) or **[GitHub Sponsors](https://github.com/sponsors/DeFlight)** (one-time or monthly, with a GitHub account). Tips are optional and don't unlock anything.

[![Donate with PayPal](https://img.shields.io/badge/Donate-PayPal-0070BA?logo=paypal&logoColor=white)](https://paypal.me/deflight) [![Sponsor on GitHub](https://img.shields.io/badge/Sponsor-GitHub-EA4AAA?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/DeFlight)

## Credits

- [Open-HMG/HMG-API](https://github.com/Open-HMG/HMG-API), the mod platform the HMG-API version runs on, and its vehicle service.
- [xwtk/hmg_nemesis](https://github.com/xwtk/hmg_nemesis), NEMESIS, which installs and runs the NEMESIS-only version.
- [eclipseempire/hkmc-coldstart-heat](https://github.com/eclipseempire/hkmc-coldstart-heat) found where the outside temperature appears in the car's log, the seat heat values and the "not ready" readings to skip. Basic Seat Comfort is written independently and contains no code from it.

## Disclaimer

Not affiliated with or endorsed by Hyundai, Kia or Genesis. Modifying your car's head unit is at your own risk.

## License

MIT, see [LICENSE](LICENSE).
