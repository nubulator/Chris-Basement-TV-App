# Ison Home — Tablet Edition 1.0
A separate Android launcher for the Fire Max 11 (Android API 23+, application ID com.ison.home.tablet).
It preserves the existing Ison live services and does not replace the TV app.

Build this branch with Java 17, Android SDK 35, Gradle 8.9:
`gradle assembleDebug`
The signed development APK appears at app/build/outputs/apk/debug/Ison-Home-Tablet.apk.

The dashboard opens the household's current website routes. Home controls use the pre-existing LAN service only; no new public endpoint, data permissions, or credentials are created. The app doesn't override site authentication. Sign-ins and services requiring a browser can be opened with Browser; some browser sessions are separate from the embedded WebView.

Test on a physical tablet: installation, portrait and landscape, every tile, Back/Home/Reload, site sign-in, camera and lighting controls on the home network, album authorization, videos and browser handoff. The desktop Command service must be running and reachable from the tablet's Wi-Fi.
