# Third-party components bundled in Mianboor (Android)

The free-internet section ships real, executable engine cores. Each one
belongs to its original authors and keeps its original license here.

| Component      | File                  | Upstream | License       |
|----------------|-----------------------|----------|---------------|
| Xray-core      | libxray.so            | github.com/XTLS/Xray-core | MPL-2.0 |
| Tor            | libtor.so             | gitlab.torproject.org/tpo/core/tor | BSD-3-Clause |
| obfs4proxy     | libobfs4proxy.so      | gitlab.com/yawning/obfs4 | BSD-2-Clause |
| Lyrebird       | (bundled upstream)    | gitlab.torproject.org/tpo/anti-censorship/pluggable-transports/lyrebird | GPL-3.0 |
| Psiphon tunnel | psiphon.aar           | github.com/Psiphon-Labs/psiphon-tunnel-core | MIT |
| anytls client  | libanytls.so          | github.com/anytls/anytls-go | MIT |
| Aether (MASQUE)| libaether.so          | github.com/CluvexStudio/aether | AGPL-3.0 |
| hev-socks5-tunnel | libhev-socks5-tunnel.so | github.com/heiher/hev-socks5-tunnel | MIT |

## Runtime-linked libraries (not bundled)

| Component       | Upstream                                | License     | Note |
|-----------------|-----------------------------------------|-------------|------|
| Tapsell Plus SDK| ir.tapsell.plus:tapsell-plus-sdk-android | proprietary | Short interstitial after every 2nd successful free-internet connect; display layer only, loaded from Maven Central |

Libre sources of the free-connection pool are fetched at runtime from their
public mirrors; nothing private is bundled.
