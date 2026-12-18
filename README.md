# Home Dashboard for Hubitat

A self-hosted dashboard that runs entirely on your Hubitat hub. One app serves the page and its API, so there is no cloud service and no extra server.

## Features
- Home overview with status bar, climate, lighting, audio, calendar and weather tiles
- Rooms with per-device controls you choose, including thermostats, fans, lights, locks and media
- Security page: Hubitat Safety Monitor status, locks, contact and motion sensors, and an on-screen keypad (Arm Home, Arm Away, Disarm, Panic) that checks PINs against Lock Code Manager and runs Rule Machine rules
- Favorites page: one-tap modes, rules and devices
- Photo screensaver with clock, date, weather and temperature; night dimming; wake on tap or on a security alert
- Drag-and-resize layout editing, protected by a PIN

## Requirements
- Hubitat Elevation hub, firmware 2.3.4 or newer (tested on one C-series hub)
- A tablet or browser on your home network

## Install
**Hubitat Package Manager:** add this repository, then install "Home Dashboard".

**Manual:**
1. Apps Code > New App, paste `HomeDashboardCore.groovy`, Save, and turn on **OAuth** in the editor.
2. (Optional, for the keypad) Drivers Code > New Driver, paste `HomeDashboardKeypad.groovy`, Save. Create a virtual device of type "Home Dashboard Keypad".
3. Apps > Add User App > Home Dashboard - Core. Choose your devices, then press OPEN DASHBOARD.

## Keypad setup
1. In the app page, choose the Rule Machine rules for each button, and the locks and keypads whose codes should be accepted.
2. To use dashboard-only codes, add the "Home Dashboard Keypad" virtual device as a pad in Lock Code Manager.
3. Disarm always needs a valid code. Arming needs one only if you turn that on. Five wrong codes lock the keypad for five minutes.

## Screensaver
Enable it in the app page. Photos can come from a public Google Photos shared-album link or from direct image URLs. The shared-album method is unofficial and may stop working if Google changes its pages. Direct image URLs are the reliable choice.

## Security notes
- The dashboard link contains an access token. Anyone with it can control the devices you selected. Keep it on your local network and never expose it to the internet.
- Use **Regenerate access link** in the app page if the link is shared by mistake.
- Set an editing PIN. Unlocking doors from the dashboard is off by default.
- Weather uses the free Open-Meteo service with your hub's location.

## License
MIT. See LICENSE.
