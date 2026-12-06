# ADZERO

**Android-first, privacy-focused DNS filtering for ads and trackers, with a roadmap toward broader domain protection.**

## Current implementation (0.4.0)

- Kotlin / Jetpack Compose dashboard and Android VPN consent flow.
- DNS-only IPv4/UDP local VPN relay. Only the synthetic DNS resolver address is routed into the TUN; ordinary application traffic is not routed through it.
- Downloads the public [AdGuard DNS filter](https://github.com/AdguardTeam/AdGuardSDNSFilter) over HTTPS when the local copy is older than 24 hours.
- Keeps a last-known-good filter copy in app-private storage and uses it if an update fails.
- Parses a deliberately limited, safe subset of DNS rules: exact `||domain^` rules, domains-only entries, hosts-file entries, and exact-domain exceptions. Unsupported wildcard, regex, cosmetic and modifier rules are ignored rather than approximated.
- Applies the loaded domains to the live DNS policy before forwarding unmatched requests to Cloudflare DNS (`1.1.1.1`).
- Persists the number of actual blocked DNS responses locally. No fake totals are generated.
- Missed Ad Intelligence: optional, off-by-default, on-device DNS hostname evidence buffer capped at 120 entries and a 10-minute freshness window; expired entries are purged when read or when new DNS evidence arrives.
- Manual missed-ad reports with optional user-selected screenshots, app/site name, optional domain and notes. Screenshots are copied to app-private storage with a 5 MB limit.
- Reports remain pending until the user explicitly approves or rejects them. Approved domains become custom DNS block rules at the next VPN start; approval can be undone.
- No automatic screen reading, Accessibility Service, screen recording, screenshot capture, or report upload is implemented.
- Unit tests cover domain policy and blocklist parser behavior.
- GitHub Actions runs JVM tests and assembles a debug APK.

## Important limitations

- The filter list contains both advertising and tracking rules; the current UI exposes them as one combined toggle. The Missed Ad Intelligence feature only observes DNS requests routed through ADZERO and cannot identify visual ads automatically.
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
- DNS evidence collection is opt-in and local-only. It records hostnames seen by ADZERO's DNS relay, not ad content, page text, screen contents or passwords. It can help correlate timing but cannot prove a domain served an ad.
- Screenshots are selected by the user from Android's image picker and remain in app-private storage. Reports are local only.
- The DNS filter is downloaded from AdGuard's public distribution endpoint. DNS queries not blocked by local policy are forwarded to Cloudflare DNS at `1.1.1.1`.
- The upstream AdGuard DNS filter repository is GPL-3.0 licensed; ADZERO downloads its published list at runtime rather than bundling the list in this repository.

## Next milestones

1. Add custom allow rules, report management/deletion and list refresh controls.
2. Add separate, provenance-documented malware and phishing lists.
3. Add IPv6, DNS-over-TCP and truncated-response fallback.
4. Improve packet validation and network-change handling.
5. Test on physical devices and common apps; document exact coverage.
6. Explore Android-supported ad-signal detection only with explicit, scoped permissions and a clear privacy review.

A milestone is complete only after automated checks pass and relevant device tests are recorded.
