# E-Ink Panel

Turn an old e-reader into a fast, interactive **Home Assistant control panel**.

The app runs natively on the e-reader (Android 2.3+), talks directly to Home Assistant over the
WebSocket API and draws a few large, high-contrast tiles. Tap a tile to toggle a light or run a
script, and see state changes live without page reloads and without screenshots. What the
device shows is configured **in Home Assistant**, using a normal dashboard.

Developed on a **tolino shine (1st generation, 2013, Android 2.3.4)**. Version 0.4.0 was tested on a
**tolino vision 4 HD (Android 4.4.2)**, but not yet on the shine.

> 🇩🇪 **Deutsch:** siehe [unten](#deutsch).

> **Renamed in 0.3.0:** this project was called *E-Ink Dashboard* (`eink_dashboard`) before. That name is already
> used by [cryptomilk/hass-eink-dashboard](https://github.com/cryptomilk/hass-eink-dashboard), and two integrations
> with the same folder name overwrite each other in Home Assistant. See [Upgrading from 0.2](#upgrading-from-02).

## Features

- **Live:** state changes arrive over WebSocket (`subscribe_entities`) within a fraction of a second.
- **Interactive:** tap to toggle, press buttons, run scripts and scenes, or any `perform-action`.
- **Configured in Home Assistant:** pick any dashboard; edit and save it, and the device updates immediately.
- **Easy pairing:** Home Assistant discovers the device (zeroconf). Enter the code shown on the display and you're done. No tokens to type.
- **Device in Home Assistant:** battery, charging, Wi-Fi signal and connectivity sensors; buttons for *Refresh display* and *Reload dashboard*.
- **Pages:** if not all tiles fit on the screen (about 8 per page with 2 columns), two arrow buttons at the bottom switch pages.
- **Your layout:** *sections* dashboards keep their rows, card widths, headings and icons (0.4.0).
- **Weather:** current conditions plus daily or hourly forecast (0.4.0).
- **Front light:** turns on when touched and off again after 15 seconds; the first touch in the dark only turns on
  the light. Brightness, delay and on/off can be set in the [device menu](#device-menu) (0.4.0).
- **Battery level** of the e-reader in the top right corner.
- **German and English:** switch the language in the device menu (hold the [status line](#device-menu) for 5 seconds).
- **Made for e-ink:** black/white tiles, batched redraws, a real hardware full refresh (GC16) against ghosting on Freescale i.MX devices, and a fallback flash on others.
- **Kiosk mode (root):** the app replaces the stock home screen and starts on boot.
- **Tiny:** no dependencies, around 700 KB APK (mostly the icon font), runs on 256 MB RAM.

## Requirements

| | |
|---|---|
| E-reader | Android 2.3 (API 9) or newer with Wi-Fi, **rooted, with ADB access**. Tested: tolino vision 4 HD (0.4.0), tolino shine 1 (up to 0.3.0). |
| Home Assistant | 2025.2 or newer |
| Network | The device must reach Home Assistant via **plain HTTP in your LAN**, e.g. `http://192.168.1.10:8123`. Old Android cannot do modern TLS. A reverse proxy for external HTTPS access is fine, as long as port 8123 is reachable via HTTP inside the LAN. |

### Root is required

The app itself would run without root, but **on a tolino you cannot install it without rooting first**.
The stock firmware hides the Android settings, so USB debugging (ADB) cannot be switched on, and there is
no other way to install an APK. When the tolino is connected via USB, it only shows up as a storage
device and `adb devices` stays empty. Kiosk mode also needs root.

How to root a tolino shine (German guide, links to the original technical write-ups):
[allesebook.de: Anleitung: Tolino Shine Root Zugriff inkl. Google Play](http://allesebook.de/firmware-software-updates/anleitung-tolino-shine-root-zugriff-inkl-google-play-32350/).
Overview and more links: [MobileRead Wiki: Tolino Shine](https://wiki.mobileread.com/wiki/Tolino_Shine).

> ⚠️ Depending on the firmware, rooting can require **opening the device and modifying its internal
> microSD card**. That was the case for the author's tolino shine 1 with firmware 10.5.0. Back up the
> complete internal card before changing anything. Rooting may void the warranty and can brick the device.

When `adb devices` lists the e-reader, you are ready for the installation.

## Installation

### 1. Home Assistant integration

**HACS (recommended):** HACS → ⋮ → *Custom repositories* → add `https://github.com/M4X420/eink-panel`
with type *Integration* → install **E-Ink Panel** → restart Home Assistant.

**Manual:** copy `custom_components/eink_panel` into your Home Assistant `config/custom_components/`
folder and restart Home Assistant.

### 2. App on the e-reader

Download `eink-panel-<version>.apk` from the [latest release](https://github.com/M4X420/eink-panel/releases/latest)
and install it, for example with [ADB](https://developer.android.com/tools/adb):

```bash
adb install eink-panel-0.3.0.apk
adb shell am start -n io.github.m4x420.einkdashboard/.DashboardActivity
```

The app shows its IP address and a 6-digit pairing code.

### 3. Pair

Home Assistant shows **"Discovered: E-Ink Panel"** under *Settings → Devices & services*.
Click *Add* and enter the pairing code. If nothing is discovered, use *Add integration → E-Ink Panel*
and enter IP address and code manually.

During pairing, the integration creates a dedicated Home Assistant user (no admin rights, local network
only) and hands its token to the device. Deleting the integration unpairs the device and removes that user.

### 4. Choose what to show

Create a dashboard for the device (*Settings → Dashboards → Add dashboard*), then select it under
*E-Ink Panel → Configure*. Example:

```yaml
views:
  - title: E-Ink
    cards:
      - type: grid
        columns: 2              # becomes the column count on the device (1–4)
        cards:
          - type: button
            entity: light.living_room
            name: Living room
          - type: button
            entity: script.good_night
          - type: tile
            entity: sensor.outdoor_temperature
            name: Outside
          - type: tile
            entity: switch.coffee_maker
            tap_action:
              action: none       # display only
```

**Supported cards:** `button`, `tile`, `entity`, rows of `entities` cards, and any card with an
`entity`. These can be nested in `grid`, `vertical-stack` and `horizontal-stack`, and the *sections*
view layout works too. Only the first view is used, with up to 48 tiles; they are split into pages
when they don't fit on the screen.

#### Sections layout (0.4.0)

In a view of type *sections*, the dashboard determines the look:

| In the dashboard | On the device |
|---|---|
| card width | full width = large, half = medium, a third or less = compact |
| new section | divider line |
| `heading` card | title |
| card with a tap action | framed button, black when on |
| card without a tap action | plain value without a frame |
| `icon` (`mdi:…`) | shown as set; buttons and cards from half width get a default icon if none is set |
| `weather-forecast` card | current weather and forecast (`forecast_type: daily` or `hourly`, `forecast_slots` up to 6) |
| `entities` card | list |

For three cards side by side, use a `horizontal-stack`. Not supported: charts, images, markdown, sliders and
visibility conditions. Dashboards without sections look the same as before.

**Tap actions:**

| Configuration | On tap |
|---|---|
| no `tap_action`, `toggle` or `more-info` | toggleable domains (light, switch, fan, cover, input_boolean, …) toggle; script/scene turn on; button/input_button press; everything else is display only |
| `perform-action` / `call-service` | the configured action including `data` and `target` |
| `none`, `navigate`, `url`, … | display only |

### Device menu

The menu is hidden on purpose. Hold the status line at the bottom for 5 seconds; with a *sections* dashboard,
hold the top line with date and battery instead. If the front light is off, tap once first. The menu offers
unpairing, kiosk mode, *Background light* (only on devices with a supported front light), language and the
Android settings. With *Light on touch* off, the display always stays dark. On the tolino vision 4 HD,
the light button on the device switches the same setting.

### 5. Kiosk mode (optional, root)

Open the [device menu](#device-menu), then choose
**"Als Startbildschirm einrichten (Root)"** and confirm the Superuser prompt. The stock home screen is
disabled, not removed, and the app starts on boot. **"Original-Startbildschirm wiederherstellen"** in the
same menu undoes it.

## Upgrading from 0.2

Version 0.3.0 renamed the integration from `eink_dashboard` to `eink_panel`. Home Assistant sees this as a
new integration, so the device has to be paired once more:

1. *Settings → Devices & services → E-Ink Dashboard* → delete the entry. This also unpairs the e-reader and
   removes the Home Assistant user it used.
2. HACS: remove the old **E-Ink Dashboard** download, then download **E-Ink Panel** (the repository moved to
   `https://github.com/M4X420/eink-panel`; old links redirect). Restart Home Assistant.
3. Install `eink-panel-0.3.0.apk` over the old app (`adb install -r`). It keeps its settings.
4. Pair the discovered device again and pick your dashboard under *E-Ink Panel → Configure*.

## Security notes

- The device talks to Home Assistant over **unencrypted HTTP**. Anyone who can sniff your LAN or
  Wi-Fi can read its token. That's why the integration uses a dedicated non-admin, local-only user:
  the token can switch devices but cannot change your Home Assistant configuration.
- Pairing requires the code shown on the display. Wrong codes are slowed down, and the code changes after
  10 failed attempts.
- The app opens a small HTTP server on port **8124** for pairing. Without the token it only reveals basic
  device info (model, app version, paired yes/no).

## Troubleshooting

- **"Kein Dashboard ausgewählt" (no dashboard selected):** pick one under *E-Ink Panel → Configure*.
- **Device not discovered:** both must be in the same network or VLAN, because mDNS does not cross routers.
  Use the manual setup with IP address and code.
- **Ghosting:** press *Refresh display* on the device page in Home Assistant. The app also does a full
  refresh after every 10 redraws.
- **Logs on the device:** `adb logcat -s eink-panel`

## Building from source

The app is in `android/`. It is a plain Gradle project with no dependencies.

```bash
cd android
./gradlew assembleDebug
```

For a signed release build, create `android/keystore.properties` (see the comment in
`android/app/build.gradle`). The file is git-ignored and must never be committed.

## Disclaimer

Not affiliated with tolino, Rakuten Kobo, Deutsche Telekom or Home Assistant. Using this project requires
rooting the e-reader, and kiosk mode uses root to disable system components. Use at your own risk.

## License

[MIT](LICENSE)

---

## Deutsch

**E-Ink Panel** macht aus einem alten E-Reader, zum Beispiel einem **tolino shine**, ein
interaktives Bedienfeld für Home Assistant. Die App zeigt große Kacheln, die sich live aktualisieren.
Ein Tipp schaltet Licht, Schalter, Skripte usw. Version 0.4.0 ist auf einem **tolino vision 4 HD** getestet,
auf dem tolino shine 1 bisher nur Version 0.3.0.

**Neuer Name ab 0.3.0:** Das Projekt hieß vorher *E-Ink Dashboard*. Den Namen verwendet bereits
[cryptomilk/hass-eink-dashboard](https://github.com/cryptomilk/hass-eink-dashboard). Zwei Integrationen mit
demselben Ordnernamen überschreiben sich in Home Assistant gegenseitig. Wer 0.2 nutzt: alten Eintrag in HA
löschen, in HACS „E-Ink Panel“ installieren, App 0.3.0 drüberinstallieren und neu koppeln
(Details: [Upgrading from 0.2](#upgrading-from-02)).

**Voraussetzung: gerooteter tolino mit ADB.** Ohne Root lässt sich die App auf einem tolino nicht
installieren, weil die Telekom-Firmware die Android-Einstellungen ausblendet und USB-Debugging deshalb
nicht eingeschaltet werden kann. Der tolino erscheint am PC dann nur als USB-Speicher. Anleitung:
[allesebook.de: Tolino Shine Root Zugriff](http://allesebook.de/firmware-software-updates/anleitung-tolino-shine-root-zugriff-inkl-google-play-32350/).
Je nach Firmware muss man dafür das Gerät **öffnen und die interne microSD-Karte bearbeiten** (beim
tolino shine 1 mit Firmware 10.5.0 war das nötig). Vorher unbedingt die komplette Karte sichern.

**Kurzanleitung:**

1. Integration über HACS installieren: *Benutzerdefinierte Repositories* →
   `https://github.com/M4X420/eink-panel`, Typ *Integration*. Danach HA neu starten.
2. APK aus den [Releases](https://github.com/M4X420/eink-panel/releases/latest) auf den E-Reader
   installieren und starten.
3. Home Assistant meldet „Neu entdeckt: E-Ink Panel“. Auf *Hinzufügen* klicken und den Code vom
   Display eingeben.
4. Ein eigenes Dashboard mit wenigen Buttons/Kacheln anlegen und unter *E-Ink Panel → Konfigurieren*
   auswählen.
5. Optional: Gerätemenü öffnen (Statuszeile unten, bei *Sections* die Zeile mit Datum und Akku oben,
   5 Sekunden gedrückt halten) → „Als Startbildschirm einrichten (Root)“.
   Im selben Menü lässt sich die Sprache zwischen Deutsch und Englisch umschalten.

Passen nicht alle Kacheln auf den Bildschirm, blättert man mit den Pfeiltasten unten. Oben rechts
steht der Akkustand des E-Readers.

**Neu in 0.4.0:**

- **Layout aus dem Dashboard:** In einer Ansicht vom Typ *Sections* bestimmen Kartenbreite, Überschriften und
  Icons das Aussehen. Jede neue Section ergibt eine Trennlinie ([Regeln](#sections-layout-040)).
- **Wetter:** Die Karte `weather-forecast` zeigt das aktuelle Wetter und die Vorhersage.
- **Licht:** Geht bei Berührung an und nach 15 Sekunden wieder aus. Im Dunkeln schaltet der erste Tipp nur das
  Licht ein. Helligkeit, Dauer und An/Aus stehen im Gerätemenü unter *Hintergrundlicht*. Der Lichtknopf am
  tolino vision 4 HD schaltet die Funktion ebenfalls an und aus.

**Wichtig:** Der E-Reader braucht im Heimnetz Zugriff auf Home Assistant per **HTTP**
(z.B. `http://192.168.2.10:8123`), weil alte Android-Versionen kein modernes HTTPS können.
