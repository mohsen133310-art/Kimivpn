# PIX VPN home screen update

The redesigned home screen is in:

`app/src/main/java/net/gozar/app/PixVpnHomeScreen.kt`

It reuses the app's existing `ConfigStore`, `VpnState`, `ProxyConfig`, and the real connect/disconnect callbacks. It does not simulate a VPN connection.

## Wire it into the existing app

In `app/src/main/java/net/gozar/app/MainActivity.kt`, inside `GozarApp`, find the `else -> ConnectionScreen(` branch in the home-page content switch and replace that call with:

```kotlin
else -> PixVpnHomeScreen(
    store = store,
    selectedId = selectedId,
    onOpenPicker = { showPicker = true },
    onConnect = onConnect,
    onDisconnect = onDisconnect
)
```

The current repository's `MainActivity.kt` is a very large file. This separate commit adds the new screen component without replacing or risking unrelated VPN logic. The one call-site change above is still required before the new design appears in the installed app.

Build with the repository's existing Gradle setup after wiring it in.
