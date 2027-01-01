# Elsewhere

A live wallpaper for Android 14 and up. Stand on a canal bridge in Amsterdam, watch the lights come on in Aachen or spend the morning at a lighthouse. The art and the renderer come from [Diorama](https://github.com/SimonHalvdansson/Diorama).

<p><img src="docs/amsterdam.webp" alt="Amsterdam in golden hour" width="31%"> <img src="docs/library.webp" alt="Landscape library" width="31%"> <img src="docs/aachen.webp" alt="Aachen at night" width="31%"></p>

## Explore

* Swipe the scene or the filmstrip to change places. Tap a thumbnail to jump there. Tap the picture to hide or restore the controls.
* Open **Library** to search 347 landscapes and filter by collection, favorites or availability. The heart beside a landscape saves it. The heart in the library shows your favorites. Preview an optional city before deciding whether to download it. It stays in the filmstrip until you pick another place from the library.
* Tap the clock to follow phone time or hold the light at dawn, day, sunset or night. Pick a wider or tighter frame and switch motion on or off.
* Choose **Set wallpaper** to open Android’s live preview. Confirm on the system screen. Browsing other scenes leaves the applied wallpaper in place.

The wallpaper draws directly to the Android wallpaper surface. It responds to supported launchers’ scrolling offsets, pauses animation when hidden and respects battery saver and the system animation setting. Automatic light follows a fixed local day and needs no location permission.

## Build

Install Git, JDK 21, a Java 17 toolchain and Android SDK 37.1. Configure `JAVA_HOME` and `ANDROID_HOME`. Use `gradlew.bat` on Windows. In PowerShell quote the path argument as `'-PdioramaDir=../Diorama'`.

```sh
./gradlew assembleDebug testDebugUnitTest
./gradlew :app:bundleRelease
```

Gradle reads [diorama.version](diorama.version). It uses an adjacent Diorama checkout at that commit or fetches it once into the Gradle user home. The first fetch transfers about 2.3 GB and needs roughly 5 GB on disk in addition to build outputs. Use `-PdioramaDir=../Diorama` to work on the library locally. To include an unpublished city, use `-Pscenes=dk_aarhus` with the appropriate pack name.

The app includes 29 landscapes and previews for the other 318. A debug APK can download one city at a time from the public GitHub commit after confirmation. It checks file lengths and SHA-256 against an index generated during the build. Use `-PdirectScenes=false` to disable this for Play delivery tests. Release builds omit that index and use on-demand packs through Google Play. See [pack testing](https://github.com/SimonHalvdansson/Diorama/blob/main/scenes/README.md#trying-the-downloads) for local bundletool setup.

## Credits

[Google Sans Flex](OFL.txt) is distributed under the SIL Open Font License. The interface uses [Material Symbols Rounded](https://github.com/google/material-design-icons) from Google under the [Apache License 2.0](third_party/Apache-2.0.txt).
