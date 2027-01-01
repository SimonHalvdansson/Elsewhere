# Elsewhere

A live wallpaper for Android 14 and up. Stand on a canal bridge in Amsterdam, watch the lights come on in Aachen or spend the morning at a lighthouse. The art and the renderer come from [Diorama](https://github.com/SimonHalvdansson/Diorama).

<p><img src="docs/amsterdam.webp" alt="Amsterdam in golden hour" width="31%"> <img src="docs/library.webp" alt="Diorama library" width="31%"> <img src="docs/orchidline.webp" alt="Orchid Line at night" width="31%"></p>

## Explore

* Swipe the diorama or the filmstrip to change places. Tap a thumbnail to jump there. Tap the picture to hide or restore the controls.
* Open **Library** to search 355 dioramas and filter by collection, favorites or availability. The heart beside a diorama saves it. The heart in the library shows your favorites. Preview an optional diorama before deciding whether to download it. It stays in the filmstrip until you pick another place from the library.
* Choose **Games** for [eight original environments](https://github.com/SimonHalvdansson/Diorama/blob/main/docs/scenes/games.md) inspired by Mirror’s Edge, Mirror’s Edge Catalyst and Marathon. Search by game or zone, or try Fenlight with the light set to night.
* Tap the clock to follow phone time or hold the light at dawn, day, sunset or night. Pick a wider or tighter frame. Use **Pause** or **Play** to control animation and parallax.
* Choose **Set wallpaper** to open Android’s live preview. Confirm on the system screen. Browsing other scenes leaves the applied wallpaper in place.

The wallpaper draws directly to the Android wallpaper surface. It responds to supported launchers’ scrolling offsets, pauses animation when hidden and respects battery saver and the system animation setting. Automatic light follows a fixed local day and needs no location permission.

## Build

Install Git, JDK 21, a Java 17 toolchain and Android SDK 37.1. Configure `JAVA_HOME` and `ANDROID_HOME`. Use `gradlew.bat` on Windows. In PowerShell quote the path argument as `'-PdioramaDir=../Diorama'`.

```sh
./gradlew assembleDebug testDebugUnitTest
./gradlew :app:assembleSideload
./gradlew :app:bundleRelease
```

Gradle reads [diorama.version](diorama.version). It uses an adjacent Diorama checkout at that commit or fetches it once into the Gradle user home. The first fetch transfers about 2.3 GB and needs roughly 5 GB on disk in addition to build outputs. Use `-PdioramaDir=../Diorama` to work on the library locally. To include an unpublished city, use `-Pscenes=dk_aarhus` with the appropriate pack name.

The app includes 29 full dioramas and an offline library of all 355 previews. Gradle builds compact image sheets from the pinned artwork so scrolling never waits on individual image files.

For a phone outside Google Play, use `app/build/outputs/apk/sideload/app-sideload.apk`. This optimized build disables debugging and uses the local development signing key. Keep that key for future updates. Each sideload or debug APK can download one diorama at a time from the public GitHub commit after confirmation. It checks file lengths and SHA-256 against an index generated during the build. Use `-PdirectScenes=false` to disable this for Play delivery tests. Release builds omit that index and use on-demand packs through Google Play. See [pack testing](https://github.com/SimonHalvdansson/Diorama/blob/main/scenes/README.md#trying-the-downloads) for local bundletool setup.

## License

[MIT](LICENSE)
