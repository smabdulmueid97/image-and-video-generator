# APK packaging — resume notes

Status: Android shell is ready and verified with a placeholder page. The final
APK has NOT been built, because Dex rejected the first page design. Do not
package the old export. Wait for the redesigned (Gemini-like chat) page export.

## What is ready

- Toolchain under `tools/sdk/`: Android platform 34 (`platforms/android-34/android.jar`)
  and build-tools 34.0.0 (`aapt2`, `d8`, `zipalign`, `apksigner`). JDK 17 is installed.
  Note: `sdkmanager` could not reach Google through this VM's proxy (Java proxy
  tunneling error), so the platform/build-tools zips were downloaded directly
  with curl from dl.google.com and unpacked into the SDK layout.
- WebView shell under `project/`:
  - `AndroidManifest.xml` — package `com.dex.imagevideogenerator`, minSdk 24,
    targetSdk 34, app name "Image and Video Generator", permissions INTERNET
    plus WRITE_EXTERNAL_STORAGE capped at API 28 (legacy downloads only).
  - `src/com/dex/imagevideogenerator/MainActivity.java` — WebView with
    JavaScript + DOM storage, loads `file:///android_asset/index.html`,
    `WebChromeClient.onShowFileChooser` with multiple selection, back-button
    handling, and download support:
    - blob:/data: `<a download>` links are intercepted by a small script
      injected at runtime (`onPageFinished`); the blob is streamed in 256 KB
      base64 chunks to the `AndroidDownload` bridge and saved to the device
      Downloads folder (MediaStore on Android 10+, legacy Downloads folder
      before that).
    - http/https downloads go through Android DownloadManager.
    - The exported HTML itself is packaged unchanged; nothing is added to it.
  - `placeholder.html` — tiny placeholder used only to verify the shell builds.
  - `assets/index.html` currently contains that placeholder (copied by the
    verification build). `build.sh` overwrites it with the real export.
- Signing: `debug.keystore` (debug key, alias `androiddebugkey`) — sideloadable
  debug-signed APKs.
- `build.sh` — one-command manual build (aapt2 + javac + d8 + zipalign +
  apksigner), no Gradle. It prints apksigner verification, badging, the
  assets/index.html SHA-256 comparison, and the final APK SHA-256.

## To produce the final APK (once the redesigned page is exported)

1. Confirm the new export is the redesigned page (not the rejected first one).
2. Run:

   ```bash
   cd ~/workspace/image-video-generator-apk
   ./build.sh <path-to-redesigned-export.html> ~/workspace/your_files/image-and-video-generator/ImageVideoGenerator.apk
   ```

   If the redesigned export replaces the file at
   `~/workspace/your_files/image-and-video-generator/image-and-video-generator.html`,
   pass that path as the first argument.
3. Check the script output: `apksigner verify` succeeds, badging shows
   package `com.dex.imagevideogenerator` / sdkVersion 24 / targetSdkVersion 34,
   and the two SHA-256 values under "assets/index.html check" match.
4. Deliver `~/workspace/your_files/image-and-video-generator/ImageVideoGenerator.apk`
   with its size and SHA-256 from the script output.

## Known limitations of the shell

- Downloads are captured for `<a download>` blob:/data: links and http/https
  URLs. A page that triggers a blob download without an anchor click (e.g.
  navigating straight to a blob: URL) would not be captured.
- Very large generated videos are streamed to disk in chunks, so memory use
  stays bounded, but generating multi-hour video in a WebView is still limited
  by the page/device itself.
- The APK is debug-signed: fine for sideloading, not for Play Store release.
