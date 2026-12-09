# Frosted Music

Spotify home-screen widget with a sharp rounded album cover, animated playback controls and cover/text transitions.

The background uses FrostCalendar’s wallpaper crop and three-pass blur. Each widget has its own wallpaper and 0–100% blur setting. At 0% the background is transparent.

## Set up

1. Install the APK, open Frosted Music and grant notification access.
2. Add and resize the widget on your home screen.
3. Open Frosted Music → Wallpaper blur → Show alignment markers.
4. Take a home-screen screenshot, tap between the markers and import that screenshot.
5. Adjust blur and save. You can also choose a wallpaper image and tap the widget’s position to crop it.

Repeat alignment after moving/resizing the widget or changing wallpaper. The background is a saved image crop and does not update live. Music controls, artwork and text continue to update from Spotify.

## Build

GitHub Actions builds on every push. Download FrostedMusic-APK under the completed run’s artifacts and extract app-debug.apk. Local builds require JDK 17, Android SDK 35 and Gradle 8.9: run `gradle :app:assembleDebug`.

This app uses the separate package `dev.frostedmusic`.

## Last played song
Version 1.1 saves the last song title, artist and artwork across session loss and app restarts. When Spotify has no usable playback session, play/previous/next open Spotify. Existing wallpaper settings are preserved.
