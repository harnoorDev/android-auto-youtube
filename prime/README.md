# Prime Auto

Prime Video on the Android Auto screen, built on the same car shell as YT Auto (a navigation-category Car App Library
app that draws a WebView on the car's surface through a VirtualDisplay). Personal use only. Own package
(`dev.harnoor.primeauto`), so it installs beside YT Auto; install with KingInstaller like YT Auto.

```bash
./gradlew :prime:assembleDebug :prime:testDebugUnitTest
```

- **Login:** open Prime Auto on the phone, tap "Sign in / browse", sign in to Amazon once. The car uses the same cookies.
- **DRM:** the page runs as desktop Chrome, whose Prime player asks for software Widevine (L3). WebView then decodes
  into an ordinary texture, which the car's virtual display can show. Hardware Widevine (L1) needs a secure display,
  which only system apps can create, so it would show black. Every page runs a Widevine probe; the phone screen shows
  the result and the car shows a toast if only L1 or nothing is offered.
- **Passenger screen mode:** off by default. While off, the phone's GPS speed puts an "audio only" cover over the video
  while moving. Turning it on asks once to confirm that the screen can't be seen from the driver's seat.
- **Car controls:** back, home, play/pause; -10/+10 s on the side strip, by double tap (left/right half), and on the
  steering wheel's previous/next.
