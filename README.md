# ADZERO

**Android-first, privacy-focused DNS filtering for ads and trackers, with a roadmap toward broader domain protection.**

## Current implementation (0.3.0)

- Kotlin / Jetpack Compose dashboard and Android VPN consent flow.
- DNS-only IPv4/UDP local VPN relay. Only the synthetic DNS resolver address is routed into the TUN; ordinary application traffic is not routed through it.
- Downloads the public [AdGuard DNS filter](https://github.com/AdguardTeam/AdGuardSDNSFilter) over HTTPS when the local copy is older than 24 hours.
- Keeps a last-known-good filter copy in app-private storage and uses it if an update fails.
- Parses a deliberately limited, safe subset of DNS rules: exact `||domain^` rules, domains-only entries, hosts-file entries, and exact-domain exceptions. Unsupported wildcard, regex, cosmetic and modifier rules are ignored rather than approximated.
- Applies the loaded domains to the live DNS policy before forwarding unmatched requests to Cloudflare DNS (`1.1.1.1`).
- Persists the number of actual blocked DNS responses locally. No fake totals are generated.
- Unit tests cover domain policy and blocklist parser behavior.
- GitHub Actions runs JVM tests and assembles a debug APK.

## Important limitations

- The filter list contains both advertising and tracking rules; the current UI exposes them as one combined toggle.
- Malware and phishing lists are not yet integrated.
- The parser supports only the exact-domain subset described above. It is not a complete AdGuard rule engine; unsupported rules are skipped.
- DNS filtering cannot reliably distinguish advertisements from legitimate content served by the same hostname. YouTube, Facebook, Instagram and other first-party ad systems cannot be promised to be fully blocked.
- This is not a full-device traffic tunnel. It is an early IPv4/UDP DNS relay; IPv6 DNS, DNS-over-TCP, truncated-response TCP fallback, broad packet validation and device compatibility tests remain incomplete.
- The dashboard's blocked count counts NXDOMAIN block responses issued by this engine, not the number of visual ads removed.
- The app has not yet been verified on a physical Android device for this milestone. CI success is not proof of device behavior.
- Android generally permits one active VPN at a time. ADZERO cannot run concurrently with another VPN service.

## Privacy and safety

- No root access, HTTPS interception, fake certificates or app tampering.
- No account or remote traffic tunnel.
- No browsing-history upload or remote telemetry by default.
- The DNS filter is downloaded from AdGuard's public distribution endpoint. DNS queries not blocked by local policy are forwarded to Cloudflare DNS at `1.1.1.1`.
- The upstream AdGuard DNS filter repository is GPL-3.0 licensed; ADZERO downloads its published list at runtime rather than bundling the list in this repository.

## Next milestones

1. Add custom user block/allow rules and list refresh controls.
2. Add separate, provenance-documented malware and phishing lists.
3. Add IPv6, DNS-over-TCP and truncated-response fallback.
4. Improve packet validation and network-change handling.
5. Test on physical devices and common apps; document exact coverage.
6. Add app-level controls only where Android APIs permit.

A milestone is complete only after automated checks pass and relevant device tests are recorded.
