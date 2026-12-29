# sing-box migration

Target core: sing-box 1.14.11 (libbox-android).

## Added on this branch

- Pinned the Android libbox dependency to 1.14.11.
- Added a separate sing-box JSON builder for VLESS, VMess, SOCKS, Shadowsocks, HTTP and Trojan.
- Added TUN, DNS, route, TLS/Reality, WebSocket, gRPC, HTTP and HTTP-upgrade configuration generation.
- Added unit tests for the generated JSON.

## Still required before replacing Xray

- Implement and test the libbox PlatformInterface bridge for Android VpnService.
- Replace Gozarcore start/stop/queryUplink/queryDownlink with the libbox CommandServer lifecycle.
- Migrate profile import and URI parsing edge cases, including transport and TLS options.
- Port or explicitly retire Xray-only features (fragmentation, Xray routing syntax, geosite/geoip assets, FakeDNS behavior and Xray-specific chains).
- Integrate existing per-app routing, kill switch, reconnect, notification, and traffic-counter behavior with the new service.
- Run Android builds and on-device connection tests for each supported profile type.

The existing Xray builder and AAR are deliberately retained until the libbox service bridge is complete. This branch is an incremental migration, not yet a production-ready core replacement.
