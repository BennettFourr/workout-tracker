# Workout Tracker

A private, offline workout tracker for Android. A local-first alternative to apps like Hevy.

- **No internet permission.** The app cannot send anything anywhere. No accounts, analytics, ads or crash reporting.
- Excluded from Google cloud backup and device transfer. Use **Settings → Export backup** for a JSON copy you control.
- Workouts with sets, weight and reps, last time's numbers shown beside each set, and a rest timer that vibrates.
- Routines, workout history, "repeat this workout".
- 425 built-in exercises with equipment variants ("Bench Press (Barbell)", "Bench Press (Dumbbell)", ...), plus your own.
  Search by name or alias, filter by muscle group and equipment.
- Seven ways to log a set: weight × reps, bodyweight reps, weighted bodyweight (+kg), assisted bodyweight (−kg),
  duration (plank), distance and time (running, rowing), and weight and distance (farmer's walk).
- Per-exercise records that fit the exercise (heaviest, estimated 1 rep max, longest hold, longest distance,
  fastest pace, least assistance, ...) and a progress chart.
- kg or lb.

Built with Kotlin and Jetpack Compose, AndroidX only (no Google Play Services).
All data is one JSON file in the app's private storage (`files/workouts.json`).

## Exercise library

The built-in list lives in `tools/exercises.tsv` (one exercise per line: ID, name, primary muscle,
secondary muscles, equipment, type, aliases). `python3 tools/build_exercises.py` turns it into
`app/src/main/assets/exercises.json`, which the app reads at startup.

IDs are permanent, since logged workouts and routines refer to them. The IDs of the 45 exercises in
version 0.1.0 (`bench_press`, `squat`, ...) are kept on the matching new exercise, so old history,
routines and backups keep working. On every load the app adds any built-in exercise missing from the
data file and keeps custom exercises.

Sources: the list of exercises and equipment variants was checked against Hevy's public exercise
library, using a community-made list of its exercise names, equipment and muscle groups
([Hevy-Exercises-Data-Scraper](https://github.com/ShehrozAttique/Hevy-Exercises-Data-Scraper)).
Only those facts were used; no descriptions, instructions, images or videos. Exercise types, IDs,
aliases, most secondary muscles and a few extra variants were added for this project.

## Build

```bash
JAVA_HOME=/path/to/jdk-21 ./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

Unit tests (data migration, old backups, set logging): `./gradlew testDebugUnitTest`.

The release APK is signed with the debug key so it can be sideloaded. Use your own signing key before distributing it.

## License

MIT
