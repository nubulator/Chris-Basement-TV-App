# Ison Home — Tablet Edition 1.1
Separate Android launcher for Fire Max 11 (API 23+, application ID com.ison.home.tablet). Existing Fire TV app and live websites are unchanged.

## Ambient Mode
Tap Ambient Mode from home. While this mode is in the foreground and external power is connected, the activity applies Android's KEEP_SCREEN_ON flag. Unplugging, leaving Ambient Mode, or backgrounding the app releases that flag and restores the normal system brightness setting. Night dim is optional (10 PM–7 AM Eastern). Manual sleep and Fire OS policies still apply. This does not auto-start the app on boot.

Live clock/date use Eastern time. Weather comes from the existing Blacklick weather widget. Calendar, dinner, chores and birthday/next-day summaries are read from the Hub's already-authorized live state on its verified HTTPS root, with no new data rights, writes, public endpoints, tokens, or extra private-data cache. Unapproved/offline connections show placeholders. Open the calendar to pair this tablet with an approved family account using its existing TV setup. A paired screen is read-only; edit plans on an approved editor device.

## Build
Java 17, Android SDK 35, Gradle 8.9: `gradle assembleDebug`
The signed development APK appears at app/build/outputs/apk/debug/Ison-Home-Tablet-v1.1.apk.

The dashboard opens the household's current website routes. Home controls use the pre-existing LAN service only. Account sign-ins that need a browser can be opened with Browser; browser sessions are separate from WebView.

Physical test checklist: install, portrait/landscape, home tiles, pairing, pending and interrupted authorization, live agenda/weather after midnight, charging/unplug and timeout, manual lock, dim toggle, background/foreground, exit ambient, touch controls and camera services.
