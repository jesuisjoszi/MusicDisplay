# MusicDisplay

A Hytale server mod that shows your live Spotify track on a customizable in-game HUD overlay.

## Setup

1. Put `MusicDisplay-0.1.8.jar` in your Mods folder and restart.
2. In [Spotify Developer Dashboard](https://developer.spotify.com/dashboard) set Redirect URI to exactly:
   ```
   http://127.0.0.1:8888/callback
   ```
3. In-game: `/musicdisplay` → **Connect Spotify**.
4. Open the setup URL in a browser, enter Client ID + Secret, approve Spotify.

Same-PC / localhost: after approve, login finishes automatically via the local setup server on port `8888`.

### Dedicated server

Players need a reachable setup HTTP port (or optional `Nitrado:WebServer`):

```
/musicdisplay admin host <public-ip-or-hostname>
/musicdisplay admin port <web-port>
```

Without an open setup port, Connect Spotify will not work for remote players.

### Spotify HTTP 403

If the HUD shows `Spotify 403` / playback is denied:

1. Open your app in [Spotify Developer Dashboard](https://developer.spotify.com/dashboard).
2. While the app is in **Development Mode**, add your Spotify account under **User Management**.
3. Reconnect in-game via `/musicdisplay` → Connect Spotify (accept all scopes).
4. Playback controls need **Spotify Premium**.

## Commands

| Command | Description |
|---------|-------------|
| `/musicdisplay` | Settings |
| `/musicdisplay auth <code>` | Finish connect if the browser callback failed (short `code=` only) |
| `/musicdisplay admin` | Show setup host/port (admin) |
| `/musicdisplay admin host <host>` | Set Connect Spotify URL host |
| `/musicdisplay admin port <port>` | Set bind port + restart setup server |
| `/musicdisplay admin reset` | Reset to 127.0.0.1:8888 |
| `/musicdisplay controls` | Playback UI |
| `/musicdisplay play` / `pause` / `next` / `prev` | Playback |
| `/musicdisplay toggle` / `hide` | HUD |

Alias: `/msd`. Admin needs `hytale:Admin` / `musicdisplay.admin`.

## Build

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-25.0.3.9-hotspot"
.\gradlew.bat jar
```

## License

MIT
