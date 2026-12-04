# WiFi Mapper

Android app for walking around your home, measuring WiFi at each spot, rating each spot 1-5, and deciding whether a second router (mesh node / access point) would help.

## How to use it

1. Install `WifiMapper.apk` (Settings may ask you to allow installs from your browser or file manager).
2. Stand next to the router. On the **Map** tab tap where you are, keep "The router is right here" ticked, and start. That reading is the best your WiFi can do and every other spot is compared with it.
3. Walk to each room you care about and tap your position on the map. Each measurement takes about 25 seconds:
   - 6 s of signal sampling (RSSI in dBm, averaged because it jumps by several dB)
   - ping to Cloudflare (median of 8 round trips, plus jitter)
   - 8 s download and 8 s upload test, 3 parallel streams, first 1.5 s ignored
4. **Rankings** lists spots best to worst with download/upload, ping, band and "% of your fastest spot". The share button exports a CSV.
5. **Ping** runs a continuous ping test for a time you choose (presets from 30 s to 1 h, or any custom number of minutes up to 6 h), every 0.5/1/2/5 s. See below.
6. **Verdict** answers "do I need a second router?" once 3+ spots are measured.

Optional: menu → "Use a floor plan image" lets you draw on a photo or sketch of your floor plan instead of the blank grid.

## Continuous ping test

A single speed test can miss the problem that actually annoys you: lag spikes and short drop-outs during calls or games. The Ping tab pings repeatedly and records every reply.

- **Router** pings your router's IP (found automatically). This tests only the WiFi link: lag or loss here is a WiFi problem, and a second router can help.
- **Internet** pings Cloudflare (1.1.1.1), testing WiFi plus your internet line. If the router ping is clean but this one isn't, the problem is your ISP.
- **Custom** pings any host or IP, such as a game server.

It runs as a foreground service with a notification (with a Stop button), so it keeps going with the screen off or while you use other apps. It uses real ICMP ping via the system `ping` command; on phones where that is blocked it falls back to timing TCP connections, and the method used is shown.

Results: sent/received, packet loss, min/avg/median/95th-percentile/max latency, jitter, spikes over 100 ms, the longest drop-out, average signal during the test, and a graph of latency over time with lost pings marked in red. Each finished (or stopped) test is saved under "Past tests".

Ping score (1-5) is the worse of packet loss (≤0.5% → 5, ≤1% → 4, ≤2.5% → 3, ≤5% → 2, more → 1) and 95th-percentile latency (<30 ms → 5, <60 → 4, <100 → 3, <200 → 2, more → 1). Jitter above 30 ms costs one point.

## Scoring (1-5)

| Score | Label | Signal | Speed vs. fastest spot |
|---|---|---|---|
| 5 | Excellent | ≥ -55 dBm | ≥ 80% (or ≥ 150 Mbps) |
| 4 | Good | ≥ -63 dBm | ≥ 60% (or ≥ 75 Mbps) |
| 3 | Fair | ≥ -70 dBm | ≥ 40% (or ≥ 40 Mbps) |
| 2 | Weak | ≥ -78 dBm | ≥ 20% |
| 1 | Dead zone | < -78 dBm | < 20% |

Overall = 40% signal + 60% speed, rounded. Ping over 150 ms costs one point. Without a speed test (no internet) the score is signal-only.

## How the verdict decides

- Every spot 3+ → **No**.
- Spots at 2 or below, mostly with signal under -70 dBm → **Yes**: the router's signal doesn't reach. The map shows a dashed "2nd router?" circle at a measured spot with -58 to -67 dBm nearest the weak rooms, or halfway between router and weak rooms if none qualifies.
- Spots at 2 or below with good signal → **Probably not**: distance isn't the cause. Look at 2.4 GHz vs 5 GHz, channel interference, or other devices hogging bandwidth.
- If even the router spot gets under 25 Mbps, the internet plan or the router itself is the bottleneck, which a second router can't fix.

## Notes and limits

- The speed test measures WiFi plus your internet line (via speed.cloudflare.com), pinned to the WiFi network so mobile data can't skew it. "WiFi link rate" in the stats is the WiFi-only rate the phone negotiated with the router.
- Location permission is optional. Android only reveals the network name and access point MAC to apps with it. Nothing leaves the phone except the speed-test traffic.
- Measure everything in one session at a quiet time; someone streaming 4K during one test makes that room look worse.
- After adding a mesh node, re-measure: the access point (BSSID) column shows which unit each room connected to.

## Building

Kotlin + Jetpack Compose, minSdk 26 (Android 8), targetSdk 35. Open this folder in Android Studio, or:

```bash
./gradlew assembleRelease   # app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest # scoring + verdict tests
```

The release build is signed with the debug key so it installs directly; use your own key before publishing anywhere.
