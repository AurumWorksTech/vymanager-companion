# VyManager Companion

An unofficial, **read-only** Android companion for [VyManager](https://github.com/Community-VyProjects/VyManager), the multi-site VyOS management platform.

The app talks to VyManager's REST API with an API token. It is for quick status checks from a phone—not a replacement for the VyManager web UI and not a configuration editor.

## Features

- Connect to a VyManager server with its URL and an API token
  - Enter the public frontend URL (the app probes `/api` when the root is not the API) or the backend URL on port 8000
- Browse sites and instances visible to the token
- Connection status, VyOS version, host and instance details
- **Health**: live system version/hardware, uptime, load, memory, and disk from the VyManager SSE stream
- Interface list with description, type, RX/TX counters, drops and errors
- **WireGuard**: configured interfaces and peers, live handshake times, transfer totals, endpoints and online state
- **DHCP**: active leases with hostname, IP, MAC, pool, state and expiry
- **Firewall**: read-only top rule counters by packets/bytes
- Hardware sensor readings when the router exposes them
- Scheduled reboot/poweroff status
- "Open VyManager" for any configuration or editing

## Screenshots

Add screenshots here once the app has been run against a real or mock instance.

## API used

All requests use `Authorization: Bearer <token>`; router requests also send `X-VyOS-Instance-Id`.

- `GET /session/sites`
- `GET /session/sites/{site_id}/instances`
- `GET /vyos/system/info`
- `GET /vyos/show/all-interfaces`
- `GET /vyos/show/interface-counters`
- `GET /vyos/show/hardware-sensors`
- `GET /vyos/power/status`

## Security

- Use a **read-only** VyManager API token and restrict it to the sites/instances you need.
- The token is encrypted with an Android Keystore key; the app never logs it.
- The app is read-only: it does not call any `batch`, `save`, `discard`, `reboot` or `poweroff` write endpoints.
- HTTPS is recommended. A cleartext `http://` URL is accepted for trusted LAN/VPN use, with a visible warning; `usesCleartextTraffic` is enabled because VyManager's default development deployment is often plain HTTP on port 3000/8000.
- Keep VyManager behind WireGuard/Tailscale or a TLS reverse proxy; do not expose it publicly just for this app.
- The app is unofficial and is not affiliated with the VyManager project.

## Build

Requirements: JDK 17, Android SDK platform 35, build-tools 35.0.0.

```bash
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew testDebugUnitTest assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Install with Obtainium

Once releases are published, add this repository's GitHub URL in Obtainium. Obtainium will pick the APK attached to the latest GitHub release.

## Mock API

For local testing without a router:

```bash
python3 tools/mock_vymanager.py 8787
```

Use `http://<host>:8787` and token `testtoken`. On an Android emulator, the host is `http://10.0.2.2:8787`.

## Limitations

- No configuration editing or batch writes
- No create/edit/delete of sites or instances
- No live GraphQL/SSE dashboard stream; the app reads the REST snapshot endpoints
- No push notifications
- No Android emulator setup is bundled; test on a physical device or a separately configured AVD

## License

MIT — see [LICENSE](LICENSE).
