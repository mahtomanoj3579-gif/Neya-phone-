# NEYA Phone

Dark, lightweight "virtual phone" launcher for Android (Kotlin, no heavy dependencies, built for 4 GB RAM and below).

## What is inside
- **Boot animation**: logo + "NEYA Phone" + progress bar, like a phone switching on.
- **Home screen**: own status bar (time, network, battery), app grid, and Back / Home / Recent navigation bar, over your wallpaper.
- **Import App (+)**: import any installed app, or any `.apk` file from the file manager. Imported apps appear on the virtual home screen and open from there.
- **Superuser app**: per-app root toggle (see the honest note below).
- **Low RAM**: no background services, wallpaper decoded at screen size in RGB_565, no animation libraries, no Compose.

## Your logo and wallpaper
Upload these files in GitHub (Add file > Upload files) into `app/src/main/res/drawable-nodpi/`:
- `neya_logo.png`  : boot logo
- `wallpaper.jpg`  : home wallpaper

If they are missing, a built-in logo and gradient wallpaper are used.

## Get the APK
Every push to `main` runs GitHub Actions (`.github/workflows/build-apk.yml`). Open the **Releases** page of the repository, or the **Actions** run > Artifacts, and download `NEYA-Phone-release.apk` (or `NEYA-Phone-debug.apk`).

## Honest limits of this version
This build runs in **Compat mode**: imported apps are opened on the real phone (an `.apk` that is not installed yet is passed to the system installer first). It does **not** yet sandbox apps, and **root is not active**: a normal app cannot give other apps root without an app-virtualization engine. The UI talks to the engine only through `VirtualEngine.kt`, so a real sandbox engine (BlackBox / VirtualApp family) can be added there without redesigning the app.
