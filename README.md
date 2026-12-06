# ADZERO

**Android-first, privacy-focused ad, tracker, malware and phishing-domain protection.**

ADZERO is an all-in-one Android protection project built around transparent, user-consented, on-device filtering. Actual blocking effectiveness depends on how each app delivers ads and network requests.

## Current status

**Early development — Android foundation and isolated DNS engine components are implemented.** The DNS policy/parser, response validation and protected UDP upstream transport now have JVM tests passing in GitHub Actions. Active VPN traffic filtering is **not implemented** yet. The app must not be described as protecting device traffic until packet routing and device tests are complete.

### All-in-one product direction
- Filter known advertising and tracking domains.
- Block known malware and phishing domains using carefully maintained threat lists.
- Add app-level network controls where Android APIs permit.
- Provide local diagnostics and privacy-preserving statistics.
- Keep core filtering on-device; no account or remote traffic tunnel is required for the initial design.

### Current code
- Kotlin / Jetpack Compose dashboard.
- Explicit Android VPN consent request flow.
- DNS-only IPv4 VPN relay using a synthetic DNS address; it does not route ordinary application traffic through the tunnel.
- Deterministic domain policy with allowlist precedence and label-boundary-safe matching.
- Strict single-question DNS query parser with EDNS(0) validation.
- DNS filter decision layer: BLOCK / FORWARD / DROP.
- DNS response envelope validation (transaction ID, flags and exact question section).
- UDP upstream client with explicit resolver configuration, mandatory socket-protection callback, finite timeout and explicit failure states.
- Unit tests for policy matching, malformed DNS messages, EDNS, response validation, upstream forwarding, protection denial, timeout and mismatched IDs.
- GitHub Actions workflow for JVM unit tests and debug APK assembly.

### Important limitations
- DNS filtering cannot reliably distinguish ads from normal content when both use the same host.
- YouTube, Facebook, Instagram and other services may serve ads from shared or first-party infrastructure. Complete ad removal inside their official apps cannot be promised.
- The current DNS-only service wires the upstream client's socket-protection callback to Android `VpnService.protect(socket)`. It is an early IPv4/UDP relay, not a complete device traffic VPN.
- ADZERO does not yet have a production resolver selection/settings screen or TCP fallback for truncated UDP DNS responses.
- ADZERO will not decrypt HTTPS traffic, install user certificates, bypass app security, tamper with app binaries, or interfere with platform security controls.
- Android generally allows only one active VPN service at a time. ADZERO must explain conflicts with other VPN apps rather than silently taking over.
- The current TUN only routes DNS requests to the synthetic resolver. IPv6 DNS, DNS-over-TCP, general traffic forwarding, UDP truncation fallback and production blocklists remain incomplete.

## Planned technology
- Kotlin and Jetpack Compose
- Android `VpnService`
- Local DNS parser, policy engine and upstream resolver
- Room for local settings/statistics after the core engine is validated
- Gradle / GitHub Actions for repeatable builds

## Development sequence
1. Android foundation and explicit VPN consent.
2. DNS parser/serializer and deterministic domain-policy tests.
3. Safe upstream DNS forwarding and malformed-packet handling.
4. Integrate the tested DNS engine with `VpnService` (early IPv4/UDP DNS-only relay implemented; full validation and device testing remain).
5. Add trusted blocklist updates, allowlists and category controls.
6. Add app-level controls, diagnostics and local statistics.
7. Test connectivity, battery use, IPv4/IPv6, DNS failures and VPN conflicts.
8. Evaluate app compatibility, documenting limitations honestly.

## Privacy principles
- No account required for core filtering.
- No browsing-history collection or remote telemetry by default.
- No remote traffic tunnel in the initial local-filtering design.
- Clear disclosure before enabling Android VPN functionality.
- Open, reviewable filtering rules and an easy pause/disable control.

See [docs/ROADMAP.md](docs/ROADMAP.md) and [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). A milestone is complete only after automated checks pass and relevant device tests are recorded.
