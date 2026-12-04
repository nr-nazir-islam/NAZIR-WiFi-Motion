# NR RuView Room Wi-Fi Sensing (Android)

An Android Studio starter app for **honest, zone-based Wi-Fi signal diagnostics** using an ordinary Wi-Fi router and Android phone.

## What it does
- Reads the connected Wi-Fi RSSI, reported link speed and frequency through Android Wi-Fi APIs.
- Shows whether Android reports the active internet network as validated.
- Measures approximate HTTPS round-trip time to a connectivity-check endpoint.
- Provides a 5 × 4 editable-by-selection room grid. The user manually selects the zone they are standing in and saves a signal sample.
- Stores each zone's average RSSI and sample count locally on the phone.
- Lets the user mark the router's zone.

## What it does NOT do
- It does not read Wi-Fi CSI from a normal Android phone/router combination.
- It does not detect people, identify objects, locate a wall, or determine the physical cause of attenuation.
- A colored zone means only that a user-recorded RSSI sample was measured there. It is not a radar image or a real-time spatial scan.
- Internet latency is not the same as Wi-Fi radio latency.

## Use
1. Open this folder in Android Studio (Giraffe or newer; JDK 17).
2. Allow Gradle sync and install on an Android phone.
3. Connect to the target Wi-Fi.
4. Grant location permission when Android asks. Android versions and vendors may restrict Wi-Fi metadata access; keep Location enabled if the phone requires it.
5. In the map, tap **SET ROUTER**, then tap the grid cell containing the router.
6. Stand in a room zone, tap its cell, then tap **SAVE MEASUREMENT**.
7. Repeat in each zone. Revisit zones for more samples; the app calculates their average RSSI.
8. Tap **CLEAR ROOM MEASUREMENTS** to reset the map.

## Notes
- The 5 × 4 grid is a generic room plan, not a measured floor plan. Cells are labels, not GPS coordinates.
- RSSI is affected by distance, orientation, walls, interference, router placement, and phone model.
- The app refreshes every 3 seconds while open. Android may return cached/stale Wi-Fi values.
- This starter project does not include a Gradle wrapper. Android Studio can import it and use its configured Gradle installation.
