# ADZERO architecture (initial proposal)

## Data path

Android app UI
  -> explicit user VPN consent
  -> Android VpnService
  -> packet reader / IP+UDP parser
  -> DNS query parser
  -> policy engine (allowlist first, then blocklist)
  -> upstream DNS resolver
  -> DNS response builder
  -> packet writer

This is a local DNS-filtering design, not a remote VPN service. Non-DNS traffic must be routed safely and correctly; the implementation must not simply drop it. The first milestone should prove packet handling in a test harness before connecting it to the Android VPN.

## Safety and correctness requirements
- Parse packet lengths, headers, checksums, compression pointers, and transaction IDs defensively.
- Reject malformed packets without crashing the service.
- Preserve DNS response semantics and handle A, AAAA, and unsupported record types predictably.
- Avoid DNS leaks where the product claims filtering is active; clearly report resolver failures.
- Support IPv4 first, then add IPv6 only after dedicated tests.
- Use bounded buffers and timeouts; avoid unbounded queues.
- Never log queried domain names by default.
- Keep an emergency pause / stop control available from the app and notification.
- On startup failure, show protection as OFF rather than implying the device is protected.

## Advertising limitations
DNS blocking only operates at hostname level. It cannot reliably remove ads delivered from the same hostname as wanted content, nor can it identify sponsored posts embedded in a social feed. HTTPS payload inspection is out of scope. Platform-specific app modifications, certificate interception, and security bypasses are out of scope.

## VPN coexistence
Android normally permits one active VPN at a time. ADZERO cannot coexist as a second independent VPN with MINDFUL or another VPN. The app should detect/report the conflict where possible and let the user choose which VPN to use. No automatic takeover or deceptive reconnect loop.

## Testing gates
1. Pure unit tests for DNS parsing and policy decisions.
2. Fuzz and malformed-input tests for packet parsers.
3. Integration tests against a controlled local DNS test server.
4. Device tests for VPN consent, start/stop, reconnect, network changes, and notification controls.
5. Regression tests proving allowed domains resolve and blocked domains return the configured block response.
