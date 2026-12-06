<div align="center">

# Daytess

[Русский](README.md) · **English**

**Your rhythm. Your discoveries. Your highlights.**

Activity, sleep and travel with Xiaomi Smart Band.

Android 7.0+ · Russian-language interface · Data stored on your phone · Open source

[Features](#features) · [Compatibility](#compatibility) · [Build](#build) · [Development](#development)

</div>

Daytess helps you understand your rhythm, notice changes and keep meaningful highlights, from an ordinary week to a long journey. It brings your band's measurements together to show how you move, sleep and recover.

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/screenshots/today.png" alt="Home screen with an evening landscape, hourly steps and goal progress" width="240" /></td>
    <td align="center" width="33%"><img src="docs/screenshots/wellness.png" alt="Personal suggestions for sleep, movement and rest" width="240" /></td>
    <td align="center" width="33%"><img src="docs/screenshots/weekly.png" alt="Weekly recap with steps, sleep, workouts and a comparison with the previous week" width="240" /></td>
  </tr>
  <tr>
    <td align="center"><b>Your day at a glance</b></td>
    <td align="center"><b>Personal insights</b></td>
    <td align="center"><b>Your week in one recap</b></td>
  </tr>
</table>

<sub>Screenshots taken on a phone using demonstration data.</sub>

## Features

### Your day at a glance

Steps, distance, calories, sleep, heart rate, stress and oxygen saturation appear on cards you can tap for details. Daily goals show your progress, while the daily rhythm timeline brings together sleep, rest and movement. The landscape and suggestions change throughout the day, from sleep insights in the morning to a daily recap in the evening.

### Compare yourself with your own history

Suggestions take your usual rhythm into account, helping you notice when you sleep less, feel less stressed or move more. Each insight links to the measurements behind it. For a short break, there is a five-minute breathing exercise with animated guidance.

### See how your week changes

Steps, distance, average sleep, workouts and days when you reached your goal come together in one recap. A comparison with the previous week shows what changed, while your most active day highlights small achievements. You can open previous weeks from your statistics.

### Take Daytess on your travels

Start a trip by giving it a name. The app tracks steps, distance and a travel journal, and shows both local and home time. Each trip has its own analytics profile, so your holiday pace does not change your usual reference ranges when you return.

At the end, **Travel Recap** brings together your distance, sleep, most active day and a comparison with everyday life. Recaps remain available in your travel archive.

### Keep your year as postcards

In early January, Daytess turns the past year into festive cards covering steps and distance, records, goal streaks, sleep, workouts and trips. You can save or share the cards in **9:16** format. The annual review appears on the home screen on **January 1–5**.

### Everyday features

| | What Daytess offers |
| --- | --- |
| **Detailed statistics** | Daily, weekly and 30-day charts, hourly activity, sleep stages and bedtime and wake-up regularity. |
| **Workouts** | Sessions recorded on your band, including duration, distance, calories, heart rate and summaries by sport. |
| **Band controls** | Battery level, synchronization, find device, alarms, app notifications, watchfaces and switching between bands. |
| **Personal settings** | Goals, movement and rest reminders, measurement settings, display, vibration and Do Not Disturb. |
| **Your data** | History and personal insights are stored and processed on your phone. A ZIP backup transfers history, trips, goals and settings. |
| **Appearance** | Light, dark and system themes, soft gradients and smooth animations. |

## Compatibility

**Xiaomi Smart Band 8, 9, 10 and 11**, standard models excluding Active and Pro. Band 11 support is experimental. Available features depend on the band model and firmware.

## Build

<details>
<summary>Build and install an APK</summary>

You need **JDK 21**, Android SDK platform `platforms;android-37.0` and Build Tools `build-tools;36.0.0`. Set `JAVA_HOME` and `ANDROID_HOME`, or specify the SDK path in `local.properties`.

Run the following from the repository root.

```powershell
# Windows / PowerShell
.\gradlew.bat :app:assembleOpenbandDebug
```

```sh
# Linux / macOS
./gradlew :app:assembleOpenbandDebug
```

The APK is written to `app/build/outputs/apk/openband/debug/app-openband-debug.apk`.

Install it on a connected phone.

```sh
adb install -r app/build/outputs/apk/openband/debug/app-openband-debug.apk
```

The application ID is `app.daytess.android`, allowing Daytess to be installed alongside Gadgetbridge. Versions with the previous ID, `app.openband.android`, are installed separately. To transfer data, create a backup in the old version and restore it in Daytess.

</details>

## Development

<details>
<summary>Modules, demo mode, checks and APK releases</summary>

| Module | Purpose |
| --- | --- |
| `band-ui` | Jetpack Compose screens and charts |
| `band-api` | Data models and contracts |
| `app/src/openband` | Daytess integration with Gadgetbridge |
| `app` | Android application, Bluetooth and device drivers |

To work on the interface without a band, build with demonstration data enabled.

```powershell
.\gradlew.bat :app:assembleOpenbandDebug -PdaytessDemo=true
```

Demonstration records are enabled only in debug builds when no Mi Band 8, 9, 10 or 11 is paired. This mode is disabled by default.

Run the module checks.

```powershell
.\gradlew.bat :band-api:test :band-ui:testDebugUnitTest
```

On Linux and macOS, use `./gradlew` instead of `.\gradlew.bat`.

<details>
<summary>Update the interface with Live Edit</summary>

Open the project in Android Studio and select the `openbandDebug` build variant for the `app` module. Under `Settings → Editor → Live Edit`, enable `Push Edits Automatically`, then launch the app on a phone running Android 11 or later using `Run`.

Changes to Compose function bodies are applied to the running app. After changing signatures, dependencies or resources, use `Run` again.

</details>

More details are available in the [screen design](docs/design/wellness-screens.md), [travel mode](TRAVEL_MODE.md), [analytics](ANALYTICS_CHECKLIST.md) and [implementation plan](IMPLEMENTATION_PLAN.md) documents.

## Release APK through GitHub Actions

The workflow must be present on the repository's default branch. Tags and releases are prepared automatically after a successful build.

On GitHub, open Actions → Build release APK → Run workflow, choose a branch and enter a version in the release_tag field, such as v1.0.1. If the tag already exists, its code is built. For a new version, the selected branch is built, then the tag and GitHub Release are created with automatically generated release notes. The APK is attached to the release and saved as the Daytess-release-unsigned.apk artifact. Running the workflow again updates the APK in the existing release.

The release APK is unsigned. Sign it with your own permanent key before installation and distribution, and use the same key for app updates. The version inside the APK is set in app/build.gradle.kts at the selected tag.

</details>

## Upstream project and license

Band connectivity is powered by [Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge). Daytess is distributed under [GNU AGPL v3 or later](LICENSE).

<details>
<summary>Project origin, authors and distribution terms</summary>

Daytess uses Gadgetbridge for band connectivity, Bluetooth communication, synchronization, measurement storage and device controls. The base revision is Gadgetbridge e550703708. [Gadgetbridge on Codeberg](https://codeberg.org/Freeyourgadget/Gadgetbridge) · [Base revision](https://codeberg.org/Freeyourgadget/Gadgetbridge/commit/e550703708)

Daytess is a modified version of Gadgetbridge. As of December 5, 2026, its additions include the Daytess Compose interface, activity, sleep and travel analytics, data adapters and a build variant for Xiaomi Smart Band 8–11. Daytess Git history starts with a separate initial commit.

Daytess is distributed under the GNU Affero General Public License, version 3 or, at your option, any later version. The program is provided without any warranty, including the implied warranties of merchantability and fitness for a particular purpose. Full terms for use, modification and distribution are provided in [LICENSE](LICENSE).

Copyright in the original components belongs to their respective authors. Gadgetbridge author credits, copyright notices in source files and third-party component license terms are preserved. [Gadgetbridge contributors](CONTRIBUTORS.rst) · [Gadgetbridge README and third-party code licenses](README.gadgetbridge.md#code-licenses) · [Artwork licenses](LICENSE.artwork) · [Library licenses](app/src/main/assets/licenses/)

When distributing an APK, access is provided to the complete corresponding source code for that version, including Daytess modifications and build scripts, under the AGPL. A link to the corresponding tag or source archive is provided alongside the APK.

</details>
