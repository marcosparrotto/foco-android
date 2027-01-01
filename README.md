# Foco for Android

Foco helps people interrupt impulsive app use. **Foco Usage** measures today's foreground time for the launchable apps you choose and shows progress against a per-app limit. Set separate allowances for weekdays and weekends. Usage calculations run on demand from Android usage events and stay in memory. Monitored app selections and limits are stored on the device. Daily limits use Android Usage Access and an optional display-over-other-apps permission. Blocking starts on demand, runs as a foreground service, and can be stopped from Foco or its service notification. Foco requests no accessibility service or network permission.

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
2. Tap **Choose monitored apps**, select an app, and record its displayed time. Open it for about one minute with the screen on, then return to Foco Usage. The total should rise by about one minute. Tap **Refresh** if Android has just recorded the transition.
3. Repeat with an app playing audio. Turn the screen off for at least one minute while audio plays, then return to Foco Usage. The screen-off interval should not increase that app's total.
4. Compare with Digital Wellbeing if available. This milestone assigns time to the most recently resumed activity, so split-screen and picture-in-picture can differ. Android and the device manufacturer can also apply different rounding or attribution rules.
5. Revoke Usage Access in Android settings and return to Foco Usage. The app should show the permission prompt again.

## Check daily limits

1. Select an app already used today in **Choose monitored apps**. Set a weekday limit of 1 minute and a weekend limit of 30 minutes. The card should immediately use today's matching allowance and include usage from before the limit was saved.
2. With a short allowance, use the app until it reaches the limit, return to Foco, and refresh. The progress bar should fill, with no negative time remaining.
3. Close and reopen Foco. Confirm the values survive, then edit and remove the limit. Removing it should leave the measured time intact.
4. Set a limit for an installed app with no usage today. Its card should show the full allowance.

## Check monitored apps

1. In **Choose monitored apps**, select two apps. Confirm their icons appear next to their names and that only the selected apps contribute to the screen-time total.
2. Deselect one app and save. Its usage and limit should disappear from the dashboard. Select it again to restore its saved limit and show Android's usage for today.
3. When upgrading from 1.1.0, check that apps with existing limits start selected. An explicit empty selection stays empty after closing and reopening Foco.

## Check blocking on a phone

The block screen appears after Android reports the foreground app. Some apps can suppress overlays and split-screen attribution may differ.

1. Give Foco Usage Access. Open the in-app overlay settings shortcut, find **Foco Usage**, and grant display over other apps. Return and tap **Start blocking**. Allow notifications if you want to see the service controls in the notification shade.
2. Monitor an app and give it a short limit for today. Open it and stay in it until the block screen appears. Return Home and try opening the app again. An unmonitored app should open normally.
3. Start the five-minute wait, return Home, and reopen the blocked app. Before five minutes, confirmation should be unavailable. After five minutes, confirm and check that only that app is released. Keep it open past ten minutes to check that blocking resumes.
4. Let a request go unconfirmed for more than ten minutes from the start. Reopen the app and check that it requires a new wait. Try another blocked app and check that a replacement starts a fresh wait.
5. Try raising or deleting a limit already reached, or deselecting its app. Check that the change requires a wait and confirmation. Stop blocking from the dashboard or service notification and check the dashboard status. Revoke display over other apps and confirm that measurement is still available.
