# OpenDroidAuto

Android Auto receiver for legacy Android ARM32 head units, including Honda Connect units and compatible generic multimedia systems.

Current version: **2.7.0**.

## Connection behavior

- Android Auto opens by itself when a phone is plugged into the USB port. Turn this off in **Settings > General**.
- On the first connection Android asks for USB access. Tick **Use by default** and tap OK. The phone changes identity while it enters Android Auto mode, so the notice can appear twice, and again after the app is updated or the phone changes its USB mode.
- After you exit Android Auto, it only opens by itself again once the cable has been unplugged. The button on the home screen opens it at any time.
- A dropped connection is retried by itself up to three times. **Settings > Connection > Restart the USB connection** starts over without touching the cable.
- Wi-Fi is optional and started by hand. The phone hotspot must already be saved on the head unit, and the head unit server must be running in the Android Auto developer settings. The app connects to the hotspot gateway on TCP port 5277.
- The language is chosen in **Settings > General** and kept. Automatic uses Brazilian Portuguese on Portuguese systems and on units whose region or time zone is in South America, and English elsewhere.

## Compatibility

- Android 4.x and `armeabi-v7a` remain the supported baseline.
- Honda integration is used only when Fujitsu/Honda system services are present. Generic head units fall back to standard Android audio and input behavior.
- Android Auto Wi-Fi Direct is not implemented. Use a saved phone hotspot.

## Build

Install JDK 17, Android SDK platform 34, and NDK `17.2.4988734`, then run:

```sh
./gradlew test
./gradlew assembleDebugAndroidTest
./gradlew assembleRelease
```

The APK is created at `app/build/outputs/apk/release/HondaAppCenter_A1.apk`.

For a production-signed APK, set these environment variables before the release build:

```text
ODA_RELEASE_STORE_FILE
ODA_RELEASE_STORE_PASSWORD
ODA_RELEASE_KEY_ALIAS
ODA_RELEASE_KEY_PASSWORD
```

Without them, the legacy debug-signing behavior is retained for local installation.
GitHub Actions decodes `ODA_RELEASE_KEYSTORE_BASE64` and supplies the other three signing values from repository secrets. Keep an offline backup of the release keystore and password; losing them prevents future in-place APK updates.

## Testing on the Android 4.0.4 emulator

The native code also builds for x86, so the real app runs in an API 15 emulator at 800x480. There is no USB data transfer, no Honda service and no video decoding there; those need a car. On Windows the NDK rejects paths with spaces, so map the project first with `subst O: "<project folder>"` and build from `O:`.

```sh
./gradlew -PodaAbi=x86 :common:externalNativeBuildDebug
./gradlew -PodaAbi=x86 :app:assembleDebug :app:assembleDebugAndroidTest
python tools/fake_phone.py drop silent bye garbage refuse drop
adb shell am instrument -w -e sessions 6 it.smg.hu.test/androidx.test.runner.AndroidJUnitRunner
```

`tools/fake_phone.py` speaks the real protocol, streams video and audio and then ends each session in a different way. The test fails if a session never ends or leaks threads or files.

`FRAMES_PER_SECOND=1000 python tools/fake_phone.py stay` with `-e exits 12` leaves Android Auto over and over under heavy traffic, which is how threads racing at the end of a session show up.

To see the projection itself, use an x86 emulator with Android 4.1 or newer, where the video is decoded. `-e hold 600` keeps it open for ten minutes. It works with the fake phone (`VIDEO_FILE=clip.h264 python tools/fake_phone.py stay`) or with a real one: start the head unit server in the Android Auto developer settings and run `adb -s <phone> forward tcp:5277 tcp:5277`.

The USB permission dialogs can be tested too. Add `<permissions><feature name="android.hardware.usb.host" /></permissions>` as `/system/etc/permissions/android.hardware.usb.host.xml` in the emulator, restart it with `adb shell stop` and `adb shell start`, and push the files written by `tools/fake_usb.py` to `/data/local/tmp`. Linking a file plugs the device in and deleting the link unplugs it:

```sh
adb shell mkdir -p /dev/bus/usb/001
adb shell ln -s /data/local/tmp/phone.bin /dev/bus/usb/001/005
adb shell rm /dev/bus/usb/001/005
```

## Diagnostics

**Settings > Diagnostics** lists the latest connection events. The list survives a restart of the head unit and names what the app was doing if the unit restarted with a session open, or where the app crashed. Enable external logs only when diagnosing a hardware problem; protocol logging can contain sensitive connection data.

## License

GPL-3.0. See [LICENSE](LICENSE).
