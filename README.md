# Workout Tracker

A private, offline workout tracker for Android. A local-first alternative to apps like Hevy.

- **No internet permission.** The app cannot send anything anywhere. No accounts, analytics, ads or crash reporting.
- Excluded from Google cloud backup and device transfer. Use **Settings → Export backup** for a JSON copy you control.
- Workouts with sets, weight and reps, last time's numbers shown beside each set, and a rest timer that vibrates.
- Routines, workout history, "repeat this workout", ~45 built-in exercises plus your own.
- Per-exercise records (heaviest, estimated 1 rep max, best set) and a progress chart.
- kg or lb.

Built with Kotlin and Jetpack Compose, AndroidX only (no Google Play Services).
All data is one JSON file in the app's private storage (`files/workouts.json`).

## Build

```bash
JAVA_HOME=/path/to/jdk-21 ./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

The release APK is signed with the debug key so it can be sideloaded. Use your own signing key before distributing it.

## License

MIT
