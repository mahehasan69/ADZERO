# ADZERO

**Android-first, privacy-focused ad and tracker filtering.**

ADZERO aims to reduce unwanted advertising and tracking on Android using a user-consented local VPN and DNS-based filtering. It is an engineering project: blocking effectiveness depends on how each app delivers ads.

## Current status

**Stage: repository foundation / architecture.** No ad-blocking engine is shipped yet.

### Goals
- Filter known advertising and tracking domains with locally maintained rules.
- Run a transparent, user-controlled Android `VpnService`; no remote VPN server is required for the initial design.
- Provide per-app allow/deny controls where Android APIs permit.
- Keep filtering and statistics on-device by default.
- Show clear connection state, errors, and request counters.
- Fail safely: preserve connectivity when filtering is disabled or encounters an internal error.

### Important limitations
- DNS filtering cannot reliably distinguish ads from normal content when both use the same host.
- YouTube, Facebook, Instagram, and other services may serve ads from shared or first-party infrastructure. Complete ad removal inside their official apps cannot be promised.
- ADZERO will not decrypt HTTPS traffic, install user certificates, bypass app security, tamper with app binaries, or interfere with platform security controls.
- Android generally allows only one active VPN service at a time. ADZERO must explain conflicts with other VPN apps, including MINDFUL, rather than silently taking over.
- Android background execution, battery optimization, and OEM behavior can affect continuous protection.

## Planned technology
- Kotlin
- Jetpack Compose
- Android `VpnService`
- Local DNS policy engine
- Room for local settings/statistics (after the core engine is validated)
- Gradle / GitHub Actions for repeatable builds

## Development sequence
1. Architecture, threat model, and privacy boundaries.
2. Minimal Android app with explicit VPN consent and lifecycle handling.
3. DNS packet parsing and safe forwarding in an isolated test harness.
4. Local blocklist matching, allowlist, and unit tests.
5. Integrate the tested DNS engine with `VpnService`.
6. Add per-app controls, diagnostics, and local statistics.
7. Test connectivity, battery use, IPv4/IPv6, DNS failures, and VPN conflicts.
8. Evaluate supported app scenarios, documenting limitations honestly.

## Privacy principles
- No account required for core filtering.
- No browsing-history collection or remote telemetry by default.
- No remote traffic tunnel in the initial local-filtering design.
- Clear disclosure before enabling the Android VPN.
- Open, reviewable filtering rules and an easy pause/disable control.

## Contributing
See [docs/ROADMAP.md](docs/ROADMAP.md) and [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). Do not describe a feature as complete until it has tests and device verification.
