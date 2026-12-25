<p align="center">
  <img src="docs/images/banner.png" alt="ActivBrowser: a private Android browser with two engines and a safe">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-11%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 11 or newer">
  <img src="https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.4.21">
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose with Material 3">
  <img src="https://img.shields.io/badge/GeckoView-162-FF7139?style=for-the-badge&logo=firefoxbrowser&logoColor=white" alt="GeckoView 162">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-D22128?style=for-the-badge&logo=apache&logoColor=white" alt="Apache 2.0 license"></a>
</p>

<p align="center">
  <a href="#features">Features</a> ·
  <a href="#screenshots">Screenshots</a> ·
  <a href="#architecture">Architecture</a> ·
  <a href="#getting-started">Getting started</a> ·
  <a href="#known-limits">Known limits</a>
</p>

ActivBrowser is an Android browser that lets you choose the engine behind every tab: Android's **WebView** or Mozilla's **GeckoView**. It blocks ads and trackers, erases your browsing data in one step, and keeps private files, passwords and notes in an encrypted locker.

## Features

**Browsing**
- Switch between WebView and GeckoView, globally or for a single tab
- Tabs with previews and named groups, and closed tabs you can reopen
- Bookmarks, history, downloads and home page shortcuts
- Reader mode, dark pages, find in page, desktop site and text size
- Five search engines: DuckDuckGo, Google, Brave, Startpage and Bing

**Privacy**
- **Ad and tracker blocker** for both engines, with a switch per site and an updatable list
- **Incognito tabs** with separate cookies and storage, and blocked screenshots
- **Burn data** erases tabs, history, cookies, logins and site data in both engines, on demand or at every start
- **HTTPS first**: pages open over a secure connection, and you decide about exceptions
- Camera, microphone and location permissions per site

**Safe Locker**
- Stores files, passwords, bookmarks and notes, encrypted with AES-256-GCM
- Opens only with your fingerprint, face or screen lock
- Locks itself when you leave it, and blocks screenshots

**Your look**
- Material 3 with light, dark and pure black themes
- Any accent colour, or colours from your wallpaper
- Adjustable corners, home page columns, address bar position and toolbar buttons

## Screenshots

| Home | Browsing | Tabs and groups | Menu |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/home.png" width="200" alt="Home page with shortcuts and a counter of blocked ads"> | <img src="docs/images/page.png" width="200" alt="A Wikipedia article with the address bar at the bottom"> | <img src="docs/images/tabs.png" width="200" alt="Tab previews sorted into the groups Reading and Dev"> | <img src="docs/images/menu.png" width="200" alt="Menu with library, Safe Locker, bookmark and ad blocking"> |

| Reader mode | Burn data | Settings | Light theme |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/reader.png" width="200" alt="The same article in reader mode, text only"> | <img src="docs/images/burn.png" width="200" alt="Dialog that asks before burning data"> | <img src="docs/images/settings.png" width="200" alt="Settings for engine, search engine and theme"> | <img src="docs/images/home-light.png" width="200" alt="Home page in the light theme with a blue accent"> |

<sub>Incognito and the Safe Locker are missing here because the app blocks screenshots of them. The article shown is <a href="https://en.wikipedia.org/wiki/Aurora">Aurora</a> from Wikipedia, CC BY-SA 4.0.</sub>

## Architecture

The app follows **MVVM** and is split into 15 Gradle modules. Features never depend on each other; only `:app` knows them all and connects them.

```mermaid
graph TD
    app[":app<br/>creates and connects everything"]
    subgraph feature[":feature"]
        browser ~~~ home ~~~ tabs ~~~ library
        reader ~~~ settings ~~~ burn ~~~ locker
    end
    subgraph core[":core"]
        session --> engine --> adblock --> data
        vault --> data
        ui --> data
    end
    app --> feature --> core
```

| Module | Job |
|---|---|
| `:core:data` | Settings (DataStore), database (Room), downloads |
| `:core:ui` | Theme and shared Compose components |
| `:core:adblock` | Block list and rules |
| `:core:engine` | One interface, implemented for WebView and GeckoView |
| `:core:session` | Tabs and browser state |
| `:core:vault` | Encryption and storage for the Safe Locker |
| `:feature:*` | One module per screen or dialog, with a ViewModel where there is data to load |

**How the locker works:** a random master key encrypts your items. A second key, held in the Android Keystore, encrypts the master key and works only right after you confirm that it's you. Files are encrypted in numbered chunks, so changed, swapped or missing parts are detected.

**How ad blocking works:** both engines use the same rules. WebView checks each request in the app; GeckoView does it through a small built-in extension.

**Built with:** Kotlin, Jetpack Compose, Coroutines and Flow, Room, DataStore, AndroidX WebKit, GeckoView.

## Getting started

**You need:** a recent Android Studio, Android SDK Platform **37.2**, and a 64-bit ARM device or emulator with Android 11 or newer.

```bash
git clone https://github.com/samarthsubramanya/ActivBrowser.git
```

Open the folder in Android Studio and run the `app` configuration, or build from the command line:

```bash
./gradlew :app:assembleDebug
```

Run the unit tests:

```bash
./gradlew testDebugUnitTest
```

> [!NOTE]
> The app is built for 64-bit ARM (`arm64-v8a`) only, because GeckoView adds well over 100 MB for every CPU type. The release APK is about 100 MB; installed, the app takes up more, because Android unpacks the native code. To run it on an x86 emulator, add `"x86_64"` to `abiFilters` in `app/build.gradle.kts`.

## Known limits

- The blocker works by domain, so ads served from the same domain as the page still appear.
- The Safe Locker does not fill in passwords for you. You view and copy them.
- **There is no recovery for the locker.** Uninstalling the app, resetting the phone or removing its screen lock makes the contents unreadable. Keep a second copy of anything important.
- WebView incognito tabs need a recent WebView version. On older ones, incognito uses GeckoView.

## TODO
- [ ] Koin DI
- [ ] Native PDF
- [ ] Adaptive Screen

## Credits

- [GeckoView](https://mozilla.github.io/geckoview/) by Mozilla
- [Ad server list](https://pgl.yoyo.org/adservers/) by Peter Lowe

## License

Licensed under the [Apache License 2.0](LICENSE). Third-party components and the block list keep their own licenses.
