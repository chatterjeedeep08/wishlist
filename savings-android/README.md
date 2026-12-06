# SaveUp

A native Android app (Kotlin, Jetpack Compose) for saving up for purchases, with a
home-screen widget that shows a progress bar for your top purchase.

It is separate from the Expo wishlist app in the repository root and shares no code or
data with it. Everything is stored on the phone in one JSON file; there is no account
and no network access.

## What it does

- Add purchases with a name, price and optional buy-by date.
- Log money as you set it aside, or take money out. Each entry can carry a note and can
  be deleted from the history.
- One purchase is the top purchase (star icon on its screen). The first one you add
  starts as top; deleting the top one passes the star to the oldest remaining purchase.
- With a buy-by date set, the purchase screen shows how much to save per week and per
  month to make it in time.
- The **Top purchase progress** widget shows the top purchase's name, percentage,
  progress bar, amount saved against the price, and what's left. The bar turns gold once
  the full price is saved. Tapping it opens the app. It updates as soon as anything
  changes in the app and follows the system light/dark setting.
- Amounts use your phone's locale currency (₹ on an Indian-locale phone, $ on a US one).

## Adding the widget

Long-press the home screen → Widgets → SaveUp → **Top purchase progress**. Or tap the
widget icon in the app's top bar, which asks the launcher to pin it (most launchers
support this). The widget defaults to 4×1 cells and can be resized.

## Building

Requirements: JDK 17+ and the Android SDK with platform 35 (Android Studio installs both).

```bash
cd savings-android
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # unit tests for the savings maths
```

Or open the `savings-android` folder in Android Studio and press Run.

`assembleRelease` produces an APK signed with the debug key so it installs without
extra setup. Set up your own signing config before publishing it anywhere.

## Layout

```
app/src/main/java/com/saveup/app/
  MainActivity.kt
  data/Models.kt             Goal, Entry, progress and per-week/month maths
  data/Money.kt              Locale currency formatting and parsing (stored as minor units)
  data/SavingsRepository.kt  JSON-file storage; refreshes the widget after every change
  ui/                        Compose screens and dialogs
  widget/TopGoalWidget.kt    Glance widget + receiver
```

Minimum Android version is 8.0 (API 26).
