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
- [x] Start a DNS-only IPv4/UDP TUN relay without routing ordinary application traffic through it.
- [x] Add GitHub Actions JVM-test and debug-APK workflow.
- [x] Verify CI unit tests and debug APK assembly.
- [ ] Device verification on a physical Android phone.
- [x] Foreground notification and service start/stop lifecycle for the DNS-only relay.
- [ ] Physical-device lifecycle and connectivity verification.

## Milestone 2 — DNS engine (test harness first)
- [x] Deterministic domain-policy matcher.
- [x] Allowlist precedence and label-boundary-safe matching.
- [x] Initial policy unit tests.
- [x] Strict single-question DNS query parser for standard queries.
- [x] Validate one EDNS(0) OPT record and safely ignore unsupported additional records.
- [x] Build a minimal NXDOMAIN response preserving transaction ID and question section.
- [x] Join parser and domain policy into an explicit BLOCK / FORWARD / DROP decision layer.
- [x] Validate upstream DNS response IDs, flags and question sections.
- [x] Configurable UDP upstream transport with mandatory socket-protection callback.
- [x] Finite timeout and explicit protection-denied, timeout, invalid-response and truncated-response outcomes.
- [x] Add parser, policy, response-validation and local UDP transport tests (CI passed).
- [ ] TCP fallback for truncated UDP responses.
- [ ] Fuzz tests and broader malformed-packet coverage.
- [ ] Resolver configuration UI and secure defaults.

## Milestone 3 — VPN integration (early DNS-only relay)
- [x] Establish a TUN interface routing only the synthetic DNS server address.
- [x] Intercept IPv4/UDP DNS requests and reconstruct replies.
- [x] Wire upstream socket protection to Android `VpnService.protect()`.
- [ ] IPv4 packet checksum validation and malformed-packet regression tests.
- [ ] DNS-over-TCP and truncated-response fallback.
- [ ] IPv6 support and leak/connectivity tests.
- [ ] Explicit handling of other active VPNs.
- [ ] Network-change and process-restart tests.
- [x] Keep ordinary non-DNS traffic outside the narrow DNS-only route.
- [ ] Expand routing only after safe forwarding is implemented and tested.

## Milestone 4 — all-in-one protection
- [x] Combined advertising and tracking DNS filter integration (supported exact-domain subset).
- [ ] Malware and phishing domain lists with provenance and integrity checks.
- [ ] Custom user allowlist / blocklist (upstream list exceptions are supported).
- [ ] Per-app filtering controls.
- [x] Local count of actual DNS block responses.\n- [ ] Broader local-only statistics and diagnostics.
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
