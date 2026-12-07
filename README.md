# Campus Print Centre

An Android app for submitting campus print jobs and tracking their progress. The project includes a Kotlin/Jetpack Compose Android client and a PHP API for a MySQL database.

## Project layout

- `app/` — Android client source and resources.
- `backend_php/` — PHP API endpoints. Copy `config.example.php` to `config.php` and enter your server database settings in `config.php`.
- `gradle/` — Gradle wrapper and dependency catalog.

Local database SQL and server credentials are kept out of this repository. Configure the database and PHP API on the host, then set the API base URL in `app/src/main/java/com/example/campusregistration/data/ApiConfig.kt`.

## Build the Android app

Open the project folder in Android Studio and let Gradle sync. To build a debug APK on Windows, run:

```powershell
./gradlew.bat assembleDebug
```

The APK is created at `app/build/outputs/apk/debug/app-debug.apk`.
