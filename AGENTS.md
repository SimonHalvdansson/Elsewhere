# Elsewhere contributor guide

This Android app is a live wallpaper and scene browser. The shared [Diorama repository](https://github.com/SimonHalvdansson/Diorama) owns every scene, renderer, asset pack and Blender tool. See the [build guide](README.md#build) for setup and local overrides. Change the full SHA in `diorama.version` only after the corresponding commit is public. Keep the checkout helper in sync with Flux.

## App responsibilities

* `MainActivity.kt` owns the Compose browser, draft selection and Android wallpaper chooser. `Controls.kt` and `Panels.kt` contain the responsive glass controls, library and lighting panel. Keep the preview legible at startup and keep outgoing content visible through transitions. Preserve Back and reduced motion.
* `SceneReel.kt` shares a single pager between the filmstrip and the diorama. Keep the renderer on the settled page and prefetch adjacent stills. `Covers.kt` keeps small thumbnail decodes separate. Gradle builds offline preview sheets for every diorama from the pinned studio thumbnails. Keep individual decodes off the scrolling path.
* Verify narrow screens, compact landscape and wide screens. Keep screenshots in `docs/` as compressed WebP at about 500 px wide.
* `LandscapeService.kt` owns the engine, preference format and surface lifecycle. Maintain independent preview and applied settings. Test cancellation before changing how they synchronize. Avoid animation while hidden and release the surface promptly on destruction.
* Diorama's `android.catalog.gradle` generates verified single-scene downloads for debug and sideload builds. Release bundles use Play packs.
* For art or category changes work in [Diorama](https://github.com/SimonHalvdansson/Diorama/blob/main/AGENTS.md). Do not copy assets here.

Run `./gradlew assembleDebug testDebugUnitTest` from the root after edits, and build immediately after resource changes. Use Android Studio’s JDK 21. Check `:app:bundleRelease` for pack or release changes. Never clean the linked Diorama repository. Its ignored build directory contains lossless artwork.

Only control an Android device or emulator when explicitly asked. Use `adb devices` and scope every operation to the authorized serial. Start with `android --version` and `android <command> --help`. For a personal device prefer `./gradlew :app:assembleSideload` and the APK under `app/build/outputs/apk/sideload/`. Install a development build with `android install --device=SERIAL app/build/outputs/apk/debug/app-debug.apk`. Inspect the layout and capture the screen with the Android CLI. Applying a live wallpaper changes the device home screen and requires permission.
