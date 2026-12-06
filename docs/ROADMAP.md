# ADZERO roadmap

Product direction: **all-in-one, local-first Android protection** — ad/tracker filtering, malicious-domain protection, and app network controls.

## Milestone 0 — repository and design
- [x] Create repository.
- [x] Record project goals and technical boundaries.
- [ ] Agree on minimum Android version and target SDK.
- [ ] Add threat model and test matrix.

## Milestone 1 — Android foundation
- [x] Kotlin / Compose project configuration.
- [x] Initial dark dashboard that clearly says protection is not active.
- [x] Explicit Android VPN consent request flow.
- [x] Declare a VPN service entry point.
- [x] Keep the VPN service from establishing an unsafe, non-forwarding TUN tunnel.
- [x] Add GitHub Actions JVM-test and debug-APK workflow.
- [ ] Verify CI build and tests.
- [ ] Device verification on a physical Android phone.
- [ ] Foreground notification and real service lifecycle (only when packet forwarding is ready).

## Milestone 2 — DNS engine (test harness first)
- [x] Deterministic domain-policy matcher.
- [x] Allowlist precedence and label-boundary-safe matching.
- [x] Initial policy unit tests.
- [x] Strict single-question DNS query parser for standard queries.
- [x] Validate one EDNS(0) OPT record and safely ignore unsupported additional records.
- [x] Build a minimal NXDOMAIN response preserving transaction ID and question section.
- [x] Join parser and domain policy into an explicit BLOCK / FORWARD / DROP decision layer.
- [x] Add DNS wire and filter-engine unit tests (CI verification pending).
- [ ] Configurable local block response.
- [ ] Upstream resolver with timeout and error handling.
- [ ] Malformed-packet, fuzz and integration tests.

## Milestone 3 — VPN integration
- [ ] Safe packet routing and DNS interception.
- [ ] IPv4 support and leak/connectivity tests.
- [ ] Explicit handling of other active VPNs.
- [ ] Network-change and process-restart tests.

## Milestone 4 — all-in-one protection
- [ ] Advertising and tracking filter categories.
- [ ] Malware and phishing domain lists with provenance and integrity checks.
- [ ] Custom allowlist / blocklist.
- [ ] Per-app filtering controls.
- [ ] Local-only statistics and diagnostics.
- [ ] Battery and performance profiling.
- [ ] Accessibility and privacy review.

## Milestone 5 — compatibility and release
- [ ] Test ordinary websites, browsers, banking apps and common apps.
- [ ] Evaluate YouTube and Meta apps separately.
- [ ] Document what is blocked, partially blocked or unsupported.
- [ ] Verify IPv6 and private DNS behavior.
- [ ] Never claim 100% ad removal without reproducible evidence.

## Release gate
A milestone is complete only when code is committed, automated checks pass, and relevant device tests are recorded.
