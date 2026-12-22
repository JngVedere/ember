# Ember

**One root app that fixes what holds the OPPO Pad Mini (OPD2515) back, especially for game streaming. Now updated for ColorOS 17 china ROM on temproot with Google AI integrations and another feature or 2**

> **For ColorOS 17 (Android 17) on the OPPO Pad Mini (OPD2515).** This is a fork of [Mokomis/ember](https://github.com/Mokomis/ember) with Google Integrations (hey google hotword, hold bottom bar for Circle to Search, hold power button for gemini) an LHDC allowlist that fixes the lack of lhdc support, finer media-volume stepping, and a toggle (with a quick-settings tile) that disables the Volume-Up key so a telescopic controller can't keep pressing it. It is **no longer tied to one exact build**: the Wi-Fi driver patch is worked out from your own driver, and the other fixes run on any ColorOS 17. It has only been **tested on OPD2515_17.0.0.103(CN01)** (V17.0.0, kernel `6.12.69-android16-6-g242e1a07f878-ab15865446-4k`, rooted via the TimerRoot temporary KernelSU exploit), and should work just as well on newer exploitable ColorOS 17 builds — though a feature that hooks an OPPO internal class may stop working if a future build renames it or changes it heavily (it fails quietly and says so; it won't break the tablet). Root is assumed to be temporary: Ember only ever offers a KernelSU soft reboot.

**Version 1.2.7** · [Download](https://github.com/okpossibility-oss/ember/releases/latest) · [What was tested](docs/VERIFICATION.md) · [Recovery](docs/RECOVERY.md)

Release APKs are signed with this certificate (SHA-256): `78:7C:E7:64:E1:08:21:73:C0:E8:F0:37:AB:33:F8:F3:AC:A7:A6:AD:A9:E8:69:85:6E:C0:06:A3:40:A1:52:E0`. Check with `apksigner verify --print-certs Ember-1.2.7.apk`.

**Installing:** this release is signed with a different key from Mokomis's releases and from debug builds, so Android won't install it over them. Uninstall the old Ember first. That loses its root grant, Vector scope and history, but not root helpers or device settings.

**Requirements and Install steps: 
1. Firmware OPD2515_17.0.0.103(CN01)
2. Google app installed
3. Shizuku installed and activated via adb : https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api
4. KernelSU apk installed: https://github.com/tiann/KernelSU/releases/tag/v3.3.1
5. Timer root to gain root (get here and compile:https://github.com/osamaassolimany-ui/TimerRoot or get build below
-     a. open timer root it should show shizuku activated, select prepare. Wait a few seconds, then select get root shell. Wait as it should take about a minute and you should have temporary root access and kernelsu should be active in jailbreak mode

6. Install kernelsu modules Zgysk next: https://github.com/Dr-TSNG/ZygiskNext and JingMatrix/Vector: https://github.com/JingMatrix/Vector  IMPORTANT DONT REBOOT as youll lose root, dismiss reboot dialog, and go to mainscreeen on kernelsu and do a softreboot.
7. Install the ember apk below, grant superuser access in kernelsu, and open vector in system notifications then enable all 4 required apps for ember to work properly (com.google.android.googlequicksearchbox, com.android.systemui, com.android.launcher, and system_server) apply and soft reboot.
8. Open ember app and follow instruction, enable features as desired.
## Why Ember exists

The OPPO Pad Mini has the hardware for a great small tablet for game streaming: a 144 Hz screen, Wi-Fi 7 and a capable Adreno GPU. Out of the box, ColorOS and the stock firmware hold much of that back:

- ColorOS chooses each app's refresh rate itself, so games and streaming apps can run below 144 Hz, and there is no setting to change it.
- Only apps on two vendor allowlists may use Android's low-latency audio paths. Everything else gets extra delay.
- The Wi-Fi configuration hides the 6 GHz band, where Wi-Fi 7's widest channels live.
- On a Wi-Fi 7 network the link narrows from 320 MHz to 80 MHz whenever traffic is light, so a game stream coming back from a quiet moment arrives on a link too narrow to carry it.
- A faulty Wi-Fi temperature sensor on the tested tablet briefly pauses Wi-Fi about ten times a minute, even when the tablet is cool and idle.
- Between frames the GPU slows down and powers off, so every frame starts on a cold GPU.
- Android sees the Razer Kishi V3 Pro as a controller without motors, so games can't make it rumble.

None of these are hardware limits. Each comes down to an allowlist, a configuration value or a firmware behavior that root access can change, carefully, once you know exactly what to change. I worked them out one at a time while setting up my own tablet for game streaming, and ended up with six separate root tools. Ember replaces them with one app: one root grant, one dashboard that shows what is actually switched on, shared safety checks, and one place to undo every change.

I built Ember for my own tablet and I'm sharing it because the same problems affect every OPPO Pad Mini owner who streams games. It has been tested on one tablet, so read [what has and hasn't been tested](docs/VERIFICATION.md) before you rely on it.

## ColorOS 17 Wi-Fi driver

The no-multi-link driver patch is made for one exact driver, checked by checksum. This build carries the ColorOS 17 values (stock `9e3f0c7d…`, patched `a5e66a2c…`, offsets `0x4a8e60` and `0x3e1e98`); the ColorOS 16 driver is refused. After a system update that changes the driver, recompute them:

```sh
adb pull /vendor_dlkm/lib/modules/qca_cld3_wcn7750.ko .
python3 scripts/find-wifi-offsets.py qca_cld3_wcn7750.ko
```

The tool locates the two MLO-guard branches by symbol and prints the new offsets and checksums. If it reports anything other than one clean candidate per function, disassemble the driver and review by hand before changing `runtime.sh` and `patch-driver.sh`.

## What it fixes

| Problem | What Ember does |
|---|---|
| ColorOS picks each app's refresh rate | Lets you choose Adaptive, 60, 120 or 144 Hz per app, through a small hook loaded by Vector |
| Low-latency audio only for allowlisted apps | Adds the apps you choose to both ColorOS audio allowlists, keeping every other entry |
| LHDC only for headphones on ColorOS's list | Adds the Bluetooth address prefixes you choose to ColorOS's LHDC v3 allowlist, through a bind mount (Audio tab) |
| ColorOS media volume jumps in big steps | Rescales the forced media-key step so the Volume keys move media volume in ~100 fine steps, through a small System Framework hook (Audio tab) |
| A telescopic controller keeps pressing the Pad Mini's Volume-Up key | Drops the Volume-Up key in system_server while you choose, leaving Volume-Down and the slider; toggled on the Audio tab or a quick-settings tile |
| No Circle to Search, "Hey Google" or Google assistant on China ColorOS | Google Integrations tab, merged from ColorCTS: gesture-bar Circle to Search with "Scroll and translate", hotword permissions, power-button assistant, and protection of Google's apps from the HeyTap store |
| HeyTap Theme Store region gate, unsigned local `.theme` rejection, 5-minute trial revert, and Theme Store updates | Theme Store tab: structural DEX hooks inside `com.heytap.themestore` with four independent opt-in switches (`region`, `local`, `trial`, `noupdate`); `noupdate` also rejects non-root/non-shell `PackageInstaller` sessions for Theme Store in System Framework |
| 6 GHz networks hidden | Turns on the 6 GHz band in the radio's configuration, keeping the rest of the file |
| Wi-Fi 7 link narrows to 80 MHz at light load | Loads a copy of the tablet's own Wi-Fi driver, changed to connect without multi-link, so the width never switches |
| Wi-Fi pauses from a faulty temperature sensor | Raises the firmware's throttle points above the false readings (only helps while the tablet is fairly cool) |
| Cold GPU at the start of every frame | Sets a minimum GPU clock and keeps the GPU from powering off between frames, while you want it |
| Razer Kishi V3 Pro can't rumble | Runs Rumblebridge, which gives games a controller that can rumble and passes the rumble to the Kishi's motors |
| Wireless debugging switches off at every boot | Optionally turns it back on after each boot |
| Developer options and USB debugging switch off at every boot | Optionally turns both back on after each boot (Developer tab); USB-debugging approval on the tablet still applies |

Every fix is optional and off until you turn it on. In the app, each one explains the problem, how Ember changes the device, and what to keep in mind.

## How it treats your tablet

- **Nothing changes until you confirm it.** Opening a screen only reads the current state. Every change names what it will do and asks first.
- **Changes are checked.** Ember reads each change back and rolls it back if it doesn't match. The one exception is the Wi-Fi thermal command: the firmware can't report its thresholds, so Ember can only confirm the command was sent.
- **Originals are kept.** Files are backed up before they change, and every fix has a way back to stock in its own screen or in Recovery.
- **Exact device, exact firmware.** Root operations refuse to run unless the tablet is an OPD2515 on ColorOS 17 with Android 17, and the setup checklist checks for the exact tested build and kernel. The Wi-Fi driver copy is only made if your stock driver matches the exact expected checksum, and the original is never modified.
- **No vendor files shipped.** The driver change is made on your tablet, from your tablet's own driver.
- **No tracking.** No analytics, ads, accounts or remote services. The only network use is local, between the app and its rumble service.

## What you need

- An OPPO Pad Mini (OPD2515) on firmware **OPD2515_17.0.0.103(CN01)** (ColorOS 17, Android 17, kernel `6.12.69-android16-6-g242e1a07f878-ab15865446-4k`). Other builds: the Wi-Fi driver patch refuses to install and the other fixes are untested.
- Root with [KernelSU](https://kernelsu.org), which means an unlocked bootloader. Other root solutions aren't supported.
- For per-app refresh rates only: [Zygisk Next](https://github.com/Dr-TSNG/ZygiskNext) and [Vector](https://github.com/JingMatrix/Vector).

The setup checklist that opens on first start checks each of these and walks you through anything missing, step by step.

## Install

1. Download `Ember-1.2.7.apk` from the [latest release](https://github.com/okpossibility-oss/ember/releases/latest) and install it. Unlock the tablet and approve ColorOS's install prompt if it asks.
2. In **KernelSU → Superuser**, turn on root for **Ember**.
3. Open Ember and work through the **setup checklist**, then tap **Proceed**.
4. Use the **Dashboard** to see what is on, and each feature's page to change it. **Apps** holds the per-app refresh rate and audio choices.

Ember was called **OppoPilot** before 1.0 and keeps the same package ID (`dev.mokomis.oppopilot`), so installing over it keeps its root grant, Vector scope and settings. If you used the older single-purpose tools, Ember picks up their saved refresh-rate and audio choices and recognizes their startup helpers. Keep them installed until you've switched each fix over, and never run the old Refresh Manager hook alongside Ember's.

## Features in detail

- **Setup checklist:** on first start Ember checks, without changing anything, that this is a supported tablet, that a KernelSU-based root manager is present (KernelSU or a compatible fork), that Ember has root, that KernelSU is the root provider, and that Zygisk Next, Vector and Ember's hook are in place for per-app refresh rates. Each item is ticked or marked; anything missing gets numbered steps for doing it in KernelSU or Vector, with an official download link and buttons that open KernelSU or bring up Vector's notification. The list checks again by itself when you come back to Ember; you then tap Proceed. Rerun it from Recovery.
- **Explained fixes:** every fix states the problem it addresses, how Ember changes the device to fix it, and its costs and unverified parts, right next to its controls.
- **Dashboard:** live state of every fix, grouped by feature with active/off/unknown counts, text-labeled green ON / red OFF / gray unknown pills and switches, and links to each page. Actions stay unchanged until confirmed; saved choices and observed runtime states are labeled separately.
- **Dark by default:** a modern dark theme with a remembered light-theme toggle; side-rail navigation on tablets and tabs on narrow screens.

- **Apps:** a shared searchable launcher catalogue with app icons, names and packages, a "customized only" filter, and per-app Adaptive / 60 / 120 / 144 Hz and MMAP/raw audio eligibility.
- **Wi-Fi:** persistent Wi-Fi 7/6 GHz capability, stock band restore, exact-hash guarded driver generation/install/update/apply/disable/uninstall, and separate firmware thermal-workaround controls.
- **GPU:** supported manual floors, readback/rollback, stock restore and opt-in one-shot application at startup. No unreliable Android foreground watcher is carried over.
- **Controller:** Rumblebridge native-service install/update/start/stop/uninstall, authenticated haptic settings, test requests and Razer handover. The underlying controller-forwarding daemon remains independent of the UI. You may not need it: in XInput mode the Kishi is an Xbox-style pad, but this tablet's kernel lacks `CONFIG_JOYSTICK_XPAD_FF`, so Android finds no motors. Moonlight forks (Artemis, Artemide) work around that with their own driver ("Xbox 360/One USB gamepad driver" and "Override native Xbox gamepad support" on, Auto XInput Mode off in Razer Nexus), reported by a user but not tested here. The standalone open-source [Rumblebridge](https://github.com/Mokomis/rumblebridge) (MIT) remains an alternative, with its own control panel for status and settings.
- **Developer tools:** opt-in wireless-debugging boot/reconnect recovery, and an opt-in boot helper that turns Developer options and USB debugging back on after each (soft) reboot, all preserving the existing Android pairing/network/authorisation rules.
- **Recovery:** protected baselines, ownership/conflict checks, pending-operation inspection, local operation history and explicit soft-reboot control (never a full reboot).

Opening a screen does not change device settings or migrate services. The existing buffer experiment is recognized and remains disabled. There is no global “optimize everything” action.

## Setting up each fix

### Refresh hook

Refresh control still needs Zygisk Next and Vector/libxposed API 102. To switch the embedded hook:

1. In Vector/LSPOSED Enable **Ember**, scoped to **System Framework** (`system`). For Google Integrations, also tick **System UI**, **System Launcher** and **Google**.
3. Do a KernelSU soft reboot (Ember's side bar, or KernelSU → Reboot → Soft reboot) and verify a foreground app at 60/120/144 Hz.

Never run both refresh hooks together. The old loaded hook can serve Ember's compatible properties before migration. The app does not silently edit LSPOSED database, and it never starts a full reboot: with a temporary root a full reboot loses root. It only soft reboots when you ask. Known launcher-package hash collisions are refused before any write; the inherited legacy hash namespace is preserved for compatibility.

### Audio

ON gives attribute `0` in both ColorOS audio lists. The client still chooses and requests its supported path. A save briefly interrupts sound. Raw changes need audioserver restart; MMAP changes require a later reboot. Existing Audio Manager backup/ownership state is reused. Restore Stock refuses to remove an override that predated that manager; Restore pre-manager backup preserves the original configuration.

**Finer media volume** and **Disable Volume-Up key** are two System Framework hooks loaded by Vector, each gated by a root-set `persist.ember.audio.*` property the hook reads live. Finer volume rescales only ColorOS's forced media-key step (0–160 internal range) so the Volume keys cover the range in ~100 presses; the slider and maximum loudness are unchanged. Disable Volume-Up drops the Volume-Up key in `system_server` before anything acts on it, leaving Volume-Down and the on-screen slider; a quick-settings tile ("Vol-Up off") toggles the same setting. Both apply as soon as the hook has loaded; a fresh install (or re-rooting) needs one soft reboot to load it, which the page tells you. Turning either off restores ColorOS's own behaviour.

### Driver and service migration

Use the visible feature tabs to navigate. Wi-Fi reads status automatically: saved access, driver installation, last successful load this boot, startup choice and connection are shown separately. **Install custom driver** appears when installation is missing; **Apply custom driver now** appears when no patched load is recorded this boot. Startup-helper maintenance is under **Advanced options** (or shown when an update is available). Installation backs up a recognized original helper; **Apply custom driver now** (Wi-Fi) or **Start** (controller) activates it. Driver application/removal disconnects Wi-Fi; keep USB ADB available. A generated driver is built from the device's own stock module; no OPPO driver binary is distributed.

The Wi-Fi no-MLO patch and firmware thermal workaround are separate choices. Adoption preserves a recognized existing thermal choice; fresh installation does not enable it. The workaround raises thresholds and has heat-dependent limitations; it is not a universal Wi-Fi optimization. GPU startup is opt-in and independent of the old app's startup setting; disable that old setting before enabling the replacement.

About the thermal workaround: one of the Wi-Fi chip's seven sensors (sensor 6) now and then reads 60–112 °C while the chip is really at 38–40 °C, and on stock thresholds (90 / 105 °C) each false reading pauses transmission for 15–100 ms, about ten times a minute. That happens at any temperature, including on an idle tablet. Raising the thresholds to 118 / 125 °C removed the pauses with the chip at 38–40 °C (a one-minute ping test found no stalls in three runs, versus 3–6 stalls of about 100 ms on stock; the shorter pauses don't show up in that test). The false readings add on top of the chip's real temperature, though: in one run with the chip at 57–62 °C after about 15 minutes of streaming, a reading of 119 °C crossed 118 °C and the pauses returned: 2 stalls of about 290 ms each in 30 seconds. Where between 40 and 60 °C it starts to fail hasn't been measured. A chip that really overheats is throttled 28 °C later than stock. All of this comes from one OPPO Pad Mini, one firmware build (OPD2515_16.0.10.500) and one router; the sensor fault may be a defect of that one unit and may not apply to other OPPO Pad Minis, let alone other OPPO, OnePlus or realme devices. Even where it happens, the pauses are short enough that you may never notice them unless you watch bandwidth while game streaming; the workaround just makes sure they aren't an issue.

Boot helpers are root-owned files under `/data/adb/oppopilot` and `/data/adb/service.d`. They continue without the UI; removing the APK does **not** uninstall root services or revert persistent configuration. Use each feature's removal/restore controls first. No unrelated service.d files are removed.

## Firmware

Ember accepts any ColorOS 17 on Android 17 (ColorOS 16 was dropped: the Wi-Fi driver patch, thermal command and hooks are built for ColorOS 17). It is not pinned to one build — the Wi-Fi driver patch is derived from your own driver at install time and refuses, untouched, if that driver's shape has changed. It has been tested only on OPD2515_17.0.0.103(CN01) with the kernel above; newer exploitable ColorOS 17 builds are expected to work too. A feature that hooks an OPPO internal class or method (most likely the per-app refresh hook) may silently stop working if a newer build renames it; the setup checklist and each feature's status show what attached. `scripts/find-wifi-offsets.py` is the standalone copy of the in-app Wi-Fi offset finder, for inspecting a new build's driver by hand.

## Build and checks

Requires JDK 17, Android SDK platform 36, NDK **27.0.12077973**, and Gradle/SDK dependencies available locally or downloadable.

```sh
./gradlew assembleDebug lintDebug
./tests/run-jvm-tests.sh
python3 tests/test_wifi_recovery.py
```

Set `ANDROID_HOME` to your SDK. `ANDROID_NDK_HOME` can override the default SDK NDK location. The ARM64 controller daemon is compiled from C into generated assets; prebuilt native/vendor binaries and signing keys are not committed. Output: `app/build/outputs/apk/debug/app-debug.apk`.

Release APKs are signed with the author's own key. Android only installs an update over an app signed with the same key, so an APK you build yourself can't replace an installed release, and the other way round; uninstall first to switch (this loses Ember's root grant, Vector scope and history, but not root helpers or device settings).

## Expansion and privacy

See [architecture](docs/ARCHITECTURE.md), [adding a feature](docs/ADDING_A_FEATURE.md) and [AGENTS.md](AGENTS.md). The module registry hosts future OPPO tools without changing the root executor or navigation.

No analytics, advertisements or remote services. INTERNET permission is used for Rumblebridge's **localhost UDP** protocol; VIBRATE enables the Android gamepad test. No package-usage/background-app tracking is requested. App discovery uses scoped launcher visibility. Tokens are generated on-device and never logged or shipped. Private device backups and raw test data stay outside this repository.

## Projects Ember replaces

Ember combines these earlier tools. They are archived and no longer updated, but their source and research stay online:

- [opd2515-refresh-manager](https://github.com/Mokomis/opd2515-refresh-manager): per-app refresh rate
- [opd2515-low-latency-audio](https://github.com/Mokomis/opd2515-low-latency-audio): low-latency audio allowlists, and the research behind them
- [WiFi-7-Toggle](https://github.com/Mokomis/WiFi-7-Toggle): Wi-Fi 7 / 6 GHz access
- [adreno-clock-floor](https://github.com/Mokomis/adreno-clock-floor): GPU clock floor
- [opd2515-wifi-fix](https://github.com/Mokomis/opd2515-wifi-fix): Wi-Fi driver and thermal fixes, and the measurements behind them

[Rumblebridge](https://github.com/Mokomis/rumblebridge), which Ember's rumble service is adapted from, stays a separate open-source project with its own control app. The Punktfunk game-streaming client and host are not part of Ember.

## License and provenance

GPL-3.0-only for the manager; the adapted Rumblebridge daemon retains its MIT notice. See [third-party notices](THIRD_PARTY_NOTICES.md), [GPL license](LICENSE) and retained upstream licenses. Complete corresponding source is included in this repository and source packages.
