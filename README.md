# Gen5W Comfort

A NEMESIS package for Hyundai, Kia and Genesis Gen5W head units. At each start it reads the outside temperature and:

- **at or below your heat temperature:** front seat heat High and the steering wheel heat on;
- **at or above your cooling temperature:** front seat ventilation High.

Private build for a 2025 Hyundai Ioniq 6 Limited (US, CEEV.USA.0000.V015.012.260507). By DeFlight, LLC.

## Settings

Open **Comfort** (ccNC home screen card, or **Launch** in NEMESIS Manager):

- **Heat** on/off, and the temperature it turns on at or below (default 45 °F)
- **Cooling** on/off, and the temperature it turns on at or above (default 85 °F)
- **Passenger seat too** (default off)
- **Test heat**, **Test cooling**, **All off**, and a status line with what happened at the last start or test

## How it works

- `root/java/com/deflight/comfort/root/Comfort.java`: the root service (NEMESIS `[service.0]`, run by `pkg/svc/comfort.sh` under `app_process`).
  - **A start:** the car's ignition (IG1, `IBCMService.getIGNStatus`, checked every 2 s) going from off to on, or the head unit booting with the car already on. The head unit often stays awake while the car is off, so its boot or wake alone misses restarts. If the ignition can't be read: the boot, or a wake from QuickBoot (`elapsedRealtime()` minus `uptimeMillis()` jumps by the time asleep).
  - **Outside temperature:** from the car's log, logged since that start: the dashboard's `setOutsideTempUIAdvanced::temp = X / tempunit = U` (1 °C, 2 °F, anything else not ready), the number the car shows. Only if that hasn't shown up within 60 s: the telematics `"outTemperature"` value (°C), ignoring -40 (its "no reading yet" right after the car starts). Waits up to 180 s. The status line says which one it used.
  - **Calls:** the car's own, as its climate screen and HMG-API's vehicle service use them: `IUSMService.setFrontSeatHeatDrvStep` / `setFrontSeatHeatAstStep` (2 off, 3-5 ventilation, 6-8 heat; High is 5 and 8) and `IVRService.set_StrgWhlHeated_Cmd_AVN` (1 on, 0 off). Call numbers are read from the car's own interfaces (`TRANSACTION_<name>`).
- `app/`: the settings screen. It saves `files/settings.properties`, which the service reads at each start; a test is a word (`heat`, `cool`, `off`) in `files/request`; the service writes `files/status.txt`.

## Build

`build.sh` makes `out/gen5w-comfort-v<version>-package.zip` (the NEMESIS package) and `out/gen5w-comfort-v<version>-usb.zip` (a USB stick for it). It needs JDK 17's `javac`, Android build-tools, an API 19 `android.jar` and the app's signing keystore; the variables are listed at the top of the script. Keys never go in this repository.

## Install

Unzip `gen5w-comfort-v<version>-usb.zip` onto the top of a FAT32 or exFAT USB drive (`NEMESIS.data` and `packages/`), plug it in once Android is up and confirm the install. To remove it, uninstall **Gen5W Comfort** in NEMESIS Manager.
