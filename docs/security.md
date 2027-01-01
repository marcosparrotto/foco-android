# Security and privacy

## Device boundary

The initial app operates on the device with no account, network permission, or telemetry. Store schedules and derived usage totals in app-private storage. Keep usage event processing local and avoid persisting raw events when derived totals suffice. Exclude usage data from backup. Treat app selections and usage times as sensitive.

Request usage access explicitly for measurement and display-over-other-apps access only for blocking. Treat foreground transitions as sensitive and process them locally. Show the branded blocking overlay only over a monitored app at its active limit, never over the lock screen. Run monitoring only after an explicit start from the dashboard. Keep the foreground service private and expose a stop action in the app and service notification. Leave measurement available when display-over-other-apps access is denied or revoked.

The blocker adds friction for the device owner. The owner can revoke permissions or uninstall the app. Show permission loss as protection inactive when observable and avoid presenting gaps in coverage as confirmed healthy use. Verify behavior on physical devices before promising reliable enforcement.

## Source and build hygiene

The initial project needs no environment variables or secrets. Keep local configuration, credentials, signing keystores, and generated build artifacts out of version control. A variable supplied during a build can still leak if written into app resources, build constants, logs, or packaged artifacts. Keep server credentials outside the Android client if a backend is added later.

Use repository-scoped secret storage for any future CI credentials. Grant only the required permissions, prefer short-lived credentials, and keep release signing credentials separate from debug builds. Use placeholders for documentation and synthetic data for screenshots and tests.

Before publishing, review the staged filenames and diff. If a credential is committed, revoke or rotate it immediately and then remove it from any affected history and artifacts.
