# Foco for Android

Foco helps people interrupt impulsive app use. The first milestone, **Foco Usage**, measures today's foreground time for installed, launchable apps. It uses existing Android usage events, including activity earlier today. Calculations run on demand and stay in memory on the device. The app requests Usage Access and uses no accessibility service, background monitor, or network permission.

- [Product specification](docs/product-spec.md)
- [Security and privacy](docs/security.md)
- [Repository guidance](AGENTS.md)

## Build

Use JDK 17, the Android 35 SDK, and Gradle 8.9. Open the project in Android Studio or use the Gradle wrapper:

```sh
./checks/usage-timeline.sh
./gradlew :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. It supports Android 10 and later. Use `MAJOR.MINOR.PATCH` for `versionName` and increase `versionCode` for each distributed build so Android can install it as an update. Name distributed files `Foco-Usage-<versionName>.apk`.

## Check on a phone

1. Install the debug APK and open **Foco Usage**. Tap **Open Usage Access settings**, enable access for Foco Usage, and return to the app.
2. Pick an app and record its displayed time. Open it for about one minute with the screen on, then return to Foco Usage. The total should rise by about one minute. Tap **Refresh** if Android has just recorded the transition.
3. Repeat with an app playing audio. Turn the screen off for at least one minute while audio plays, then return to Foco Usage. The screen-off interval should not increase that app's total.
4. Compare with Digital Wellbeing if available. This milestone assigns time to the most recently resumed activity, so split-screen and picture-in-picture can differ. Android and the device manufacturer can also apply different rounding or attribution rules.
5. Revoke Usage Access in Android settings and return to Foco Usage. The app should show the permission prompt again.
