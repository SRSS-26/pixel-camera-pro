# CameraPro: an open-source pro camera app for Android

> **Status: early release.** Written for the Pixel 7 Pro and not yet build-verified by a second person. If it doesn't build on your setup, please [open an issue](../../issues) with the error and your Android Studio version.

Native Android camera app built with **CameraX 1.5.1**, which runs on the same
unified camera stack as the Pixel camera app. Uses the Camera Extensions API to
access the device maker's own **Night**, **HDR**, and **Bokeh** processing.

## Features
- Photo capture at maximum quality (CAPTURE_MODE_MAXIMIZE_QUALITY)
- Video recording up to 4K (UHD → FHD → HD automatic fallback), saved as MP4 with audio
- **NIGHT / HDR / BOKEH / AUTO** modes via Camera Extensions (buttons auto-disable if the
  active lens doesn't support a mode)
- Tap-to-focus and pinch-to-zoom, plus a zoom slider with live ratio label
- Exposure compensation (EV) slider
- Flash: Off / Auto / On (torch during video)
- Rule-of-thirds grid overlay, 3s/10s self-timer
- Front/rear camera switch
- Photos save to `Pictures/CameraPro`, videos to `Movies/CameraPro` (visible in Google Photos)

## How to build the APK
1. Install **Android Studio** (latest stable) on your PC: https://developer.android.com/studio
2. Open Android Studio → **Open** → select this `camerapro` folder
3. Let Gradle sync (first sync downloads dependencies — needs internet, takes a few minutes).
   If Studio suggests upgrading the Gradle plugin, accept it.
4. **Build → Build App Bundle(s) / APK(s) → Build APK(s)**
5. Click *locate* in the notification — your APK is at:
   `app/build/outputs/apk/debug/app-debug.apk`
6. Copy the APK to your Pixel 7 Pro, tap it, allow "Install unknown apps", install.

Or with your phone connected via USB (USB debugging enabled):
**Run → Run 'app'** installs and launches it directly.

## Notes
- Extension availability differs per lens: on Pixel 7 Pro expect Night on the rear camera;
  buttons appear dimmed when a mode isn't supported by the current lens.
- Video quality tries 4K first and falls back automatically if the extension mode or lens
  doesn't support it.
- This is a debug-signed APK, fine for personal use. For Play Store you'd need a release
  signing key (Build → Generate Signed App Bundle).


## Contributing
Build fixes, testing on other phones and new features are welcome. Open an issue first for anything big.

## License
MIT, see [LICENSE](LICENSE).

<sub>Design & Developed By S-RAHMAN</sub>
