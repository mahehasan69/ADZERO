# ADZERO roadmap

## Milestone 0 — repository and design
- [x] Create repository.
- [x] Record project goals and technical boundaries.
- [ ] Agree on minimum Android version and target SDK.
- [ ] Add threat model and test matrix.

## Milestone 1 — Android foundation
- [ ] Kotlin / Compose project.
- [ ] Main screen with OFF / CONNECTING / PROTECTED / ERROR states.
- [ ] Explicit VPN permission flow.
- [ ] Foreground service notification with pause/stop.
- [ ] No filtering claims until the engine is integrated and verified.

## Milestone 2 — DNS engine (test harness first)
- [ ] DNS message parser and serializer.
- [ ] Block/allow policy matching.
- [ ] Configurable local block response.
- [ ] Upstream resolver with timeout and error handling.
- [ ] Unit, integration, and malformed-packet tests.

## Milestone 3 — VPN integration
- [ ] Safe packet routing and DNS interception.
- [ ] IPv4 support and leak/connectivity tests.
- [ ] Explicit handling of other active VPNs.
- [ ] Network-change and process-restart tests.

## Milestone 4 — usable product
- [ ] Per-app filtering controls.
- [ ] Local-only statistics.
- [ ] Import/update filter lists with integrity checks.
- [ ] Battery and performance profiling.
- [ ] Accessibility and privacy review.

## Milestone 5 — real-world compatibility
- [ ] Test ordinary websites and common apps.
- [ ] Evaluate YouTube and Meta apps separately.
- [ ] Document what is blocked, partially blocked, or unsupported.
- [ ] Never claim 100% ad removal without reproducible evidence.

## Release gate
A milestone is complete only when the code is committed, automated checks pass, and relevant device tests are recorded.
