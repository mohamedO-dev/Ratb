# Testing Device Setup (Linux)

This guide connects a physical Android phone to this workstation for development, ASR benchmarking, and (later) Android Auto DHU testing.

Milestones 1–2 build and pass on the API 36.1 emulator. The physical-device M2
run is still pending. Once the phone is unlocked, authorized, and MIUI permits
installation, use `./gradlew :app:installDebug` or the connected-test commands.
See the MIUI installation note below if the test APK is rejected.

---

## 1. Phone requirements

- Android 8.0 (API 26) or newer.
- 3 GB RAM or more recommended for on-device ASR; 4 GB+ preferred.
- Google Play Services / Play Store (needed for Android Auto and the DHU later).
- A data-capable USB cable (some charge-only cables do not enumerate).
- Arabic TTS voice installed for listen-mode testing (see §6).
- Android Auto app installed for M8 (see §7).

Check the phone's Android version in **Settings → About phone**.

### Connected test device (verified)

| Property | Value |
|---|---|
| Model | Xiaomi Mi 9T (`davinci`) |
| Android | 11 / API 30 |
| ROM | MIUI 12 |
| CPU ABI | arm64-v8a |
| Screen | 1080 × 2340 @ 440 dpi |
| RAM | 5.7 GB (~6 GB class) |
| Free storage | ~52 GB |
| Android Auto | 18.0.664264-release installed |
| Google TTS | installed (`com.google.android.tts`) |
| System locale | en-GB (the app will still default to Arabic) |
| ADB | authorized (`c20f84ef device`) |

This is a useful mid-range target for ASR performance. The 6 GB RAM should handle the ~100 MB Vosk model; the 318 MB model will be benchmarked, not assumed.

### MIUI 12 notes

MIUI aggressively kills background work. Before testing reminders/model downloads:

1. **Settings → Apps → Manage apps → Sabbeh → Battery saver → No restrictions** (once the app is installed).
2. Enable **Autostart** for Sabbeh.
3. In recents, lock Sabbeh if MIUI keeps killing it.
4. Do the same for **Android Auto** if the DHU disconnects unexpectedly.
5. If MIUI blocks installation over ADB, enable **Developer options → Install via USB**. Some MIUI builds also require **USB debugging (Security settings)** (may ask for a Mi account).
6. If `connectedDebugAndroidTest` reports
   `INSTALL_FAILED_USER_RESTRICTED: Install canceled by user`, unlock the phone
   and watch for a MIUI confirmation dialog. If no dialog appears, toggle
   **Install via USB** off/on, disable MIUI optimization if permitted, reconnect
   USB, and re-run. The M2 run hit this error and the device then disconnected;
   it must be retried before claiming physical-device coverage.

Android 11 has no runtime notification permission; the app will still create channels and respect the user's notification settings. Android 13+ behavior must be tested on the API 36 emulator.

---

## 2. Enable USB debugging on the phone

1. Open **Settings → About phone**.
2. Tap **Build number** seven times. Enter the PIN/pattern if asked.
3. Go back to **Settings → System → Developer options** (the path varies by manufacturer).
4. Enable **USB debugging**.
5. Optional but useful: enable **Stay awake** while charging.

On Xiaomi/Redmi, also enable **Install via USB** and **USB debugging (Security settings)** if the manufacturer requires it. On Samsung, Developer options is under **Settings → About phone → Software information → Build number**.

---

## 3. Connect and authorize

1. Connect the phone to this Linux machine with a USB data cable.
2. Unlock the phone. When **Allow USB debugging?** appears, tick **Always allow from this computer** and tap **Allow**.
3. If no prompt appears:
   - Set the USB mode to **File transfer / MTP** (the name varies).
   - In Developer options, tap **Revoke USB debugging authorizations**, unplug/replug, and accept the new prompt.
   - Try another cable/port (prefer a direct port over a hub).
4. On the workstation, run:

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
adb start-server
adb devices -l
```

Expected:

```text
List of devices attached
XXXXXXXX    device usb:... product:... model:... device:...
```

If it says `unauthorized`, unlock the phone and accept the prompt. If it says `no permissions`, fix udev (see §4).

---

## 4. Linux USB permissions (only if `adb` says `no permissions`)

Find the phone's vendor ID:

```bash
lsusb
```

Example: `Bus 001 Device 012: ID 18d1:4ee7 Google Inc. ...` → vendor ID is `18d1`.

Create a udev rule (replace `18d1` with your vendor ID):

```bash
echo 'SUBSYSTEM=="usb", ATTR{idVendor}=="18d1", MODE="0666", GROUP="plugdev"' \
  | sudo tee /etc/udev/rules.d/51-android.rules
sudo udevadm control --reload-rules
sudo udevadm trigger
adb kill-server
adb start-server
adb devices -l
```

Make sure your user is in the `plugdev` group (`groups`), then log out/in if you had to add it. Avoid running `adb` with `sudo`.

---

## 5. Wireless debugging alternative (Android 11+)

If USB is unreliable:

1. Phone: **Developer options → Wireless debugging → Pair device with pairing code**.
2. Workstation:

```bash
adb pair <PHONE_IP>:<PAIR_PORT>
# enter the 6-digit pairing code from the phone
adb connect <PHONE_IP>:<DEBUG_PORT>
adb devices -l
```

The phone and workstation must be on the same network. Wireless ADB disconnects on reboot; re-run `adb connect`.

---

## 6. Arabic TTS for listen-mode testing

Out of the box, many phones have no Arabic TTS voice.

1. **Settings → System → Languages & input → Text-to-speech output**.
2. Choose **Google Text-to-Speech** (or the installed engine).
3. Tap the gear icon → **Install voice data** → **Arabic** → install.
4. Set **Language** to Arabic in the TTS settings for a quick test.
5. Install the **Speech Services by Google** app if the engine is missing.

The app will detect a missing Arabic voice and show an install guide, but installing it now saves time during Milestone 3.

---

## 6a. ASR model download and microphone test (M5)

1. Open **Settings → ASR** and confirm the Wi-Fi-only toggle (on by default).
2. Download **Vosk small Arabic (~100 MB)**. Progress and cancel are in the card; an interrupted download resumes from the existing bytes.
3. Tap **Test microphone**, grant `RECORD_AUDIO`, and speak a short Arabic phrase. Partial text, the final transcript, and the silence timeout appear on screen.
4. Switch the engine to **System recognizer** to compare. The UI warns that it may use the network.

The instrumented benchmark downloads the same model through the app's
repository and transcribes pushed WAV samples:

```bash
python3 tools/asr-bench/fetch_samples.py --out tools/asr-bench/.samples
ANDROID_SERIAL=emulator-5554 ./tools/asr-bench/run_android.sh
```

On the API 36 emulator the data partition is only 5.8 GB. The installed model
uses ~287 MB; free space (`adb shell df -h /data`) before reinstalling APKs if
installs fail with `Requested internal only, but not enough space`.

---

## 7. Android Auto + Desktop Head Unit (M8)

Do this later, when M8 starts. The DHU is a Linux program that simulates a car head unit; a real car is not required.

### 7.1 On the phone

1. Install/update **Android Auto** from the Play Store.
2. Open Android Auto → **Settings** → tap **Version** 10 times to enable developer mode.
3. Open the **⋮** menu → **Developer settings**:
   - Enable **Unknown sources** (or "Application mode → Developer" on some versions).
   - Return to the **⋮** menu → **Start head unit server**.
4. Keep the phone unlocked and connected by USB.

### 7.2 On the workstation

Install the DHU extra via Android Studio:

**Tools → SDK Manager → SDK Tools → Android Auto Desktop Head Unit Emulator → Apply.**

It installs to `$ANDROID_HOME/extras/google/auto/`.

For DHU 2.x on Linux, install the runtime libraries once (Debian/Ubuntu):

```bash
sudo apt-get install libc++1 libc++abi1
```

Then:

```bash
adb forward tcp:5277 tcp:5277
cd "$HOME/Android/Sdk/extras/google/auto"
chmod +x ./desktop-head-unit
./desktop-head-unit
```

Alternative (DHU 2.x accessory/USB mode):

```bash
./desktop-head-unit --usb
```

The first connection may ask the phone to accept terms/permissions. The phone enters Android Auto mode when the DHU connects.

### 7.3 If the DHU does not connect

- Ensure the Android Auto **head unit server** notification is still running.
- Re-run `adb forward tcp:5277 tcp:5277`.
- Unlock the phone; accept any **notification access** or terms prompts.
- Restart the head unit server, then the DHU.
- Check `LD_LIBRARY_PATH`/GLIBC requirements from the official DHU guide if the binary fails to start.

Official reference: <https://developer.android.com/training/cars/testing/dhu>

---

## 8. What I need from you once connected

For MIUI `INSTALL_FAILED_USER_RESTRICTED`: unlock the phone, then enable
**Developer options → Install via USB** and **USB debugging (Security
settings)**; MIUI may require signing in to a Mi account and inserting a SIM.
Keep the phone unlocked during `adb install`. If the phone is locked or the
dialog is suppressed, adb cannot install even with USB debugging authorized.

Run:

```bash
adb devices -l
adb shell getprop ro.product.model
adb shell getprop ro.product.manufacturer
adb shell getprop ro.build.version.release
adb shell getprop ro.build.version.sdk
adb shell wm size
adb shell cat /proc/meminfo | head -3
```

Tell me the output (or just `adb devices` and the model/SDK/RAM). I will then:

- run unit + instrumentation tests on the real device,
- benchmark the ASR models for latency/memory on your hardware,
- test microphone permission/denial, TTS, and background behavior,
- use the DHU with the phone in M8.

No app-specific permissions need to be granted until the app asks for them.
