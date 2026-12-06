# ADZERO architecture

## Intended data path

Android app UI
  -> explicit user VPN consent
  -> Android VpnService
  -> packet reader / IP+UDP parser
  -> DNS query parser
  -> policy engine (allowlist first, then blocklist)
  -> protected upstream DNS resolver for allowed/unlisted queries
  -> DNS response builder / response validator
  -> packet writer

This is a local DNS-filtering design, not a remote VPN service. Non-DNS traffic must be routed safely and correctly; the implementation must not simply drop it. An early IPv4/UDP DNS-only TUN relay is connected. It routes only the synthetic DNS address; general application traffic is not routed through the tunnel.

## Implemented DNS core

- Strict parser for standard single-question DNS queries.
- Optional single EDNS(0) OPT record is validated; malformed options are rejected.
- Domain policy has allowlist precedence and label-boundary-safe matching.
- Filter result is explicit: BLOCK produces a local NXDOMAIN response, ALLOW/NO_MATCH must be forwarded, malformed requests are dropped.
- Upstream response envelope validation checks transaction ID, QR/opcode/reserved flags, question count and exact question bytes.
- UDP upstream client requires a caller-provided socket-protection callback and resolver address; Android integration must pass `VpnService.protect(socket)` before connecting/sending.
- The VPN service uses the tested upstream client and passes Android `VpnService.protect(socket)` as the mandatory socket-protection callback.
- No default third-party DNS provider is silently selected.

## Integration gates

- The current TUN routes only the synthetic DNS server address. Do not expand routes until every newly captured packet type has a safe forwarding path.
- DNS packets currently use IPv4/UDP parsing and response reconstruction; checksum validation, fragmentation strategy, TCP DNS and IPv6 remain integration gaps.
- All non-DNS packets must be routed correctly; never silently drop them.
- A truncated UDP DNS response must be handled explicitly; TCP fallback is not implemented yet.
- IPv4 first; add IPv6 only after dedicated parsing and routing tests.
- The app must report OFF/ERROR if tunnel startup or upstream forwarding fails.
- Do not claim protection is active until end-to-end device tests pass.

## Safety and correctness requirements
- Parse packet lengths, headers, checksums, compression pointers, and transaction IDs defensively.
- Reject malformed packets without crashing the service.
- Preserve DNS response semantics and handle A, AAAA, and unsupported record types predictably.
- Avoid DNS leaks where the product claims filtering is active; clearly report resolver failures.
- Use bounded buffers and timeouts; avoid unbounded queues.
- Never log queried domain names by default.
- Keep an emergency pause / stop control available from the app and notification.

## Advertising limitations
DNS blocking only operates at hostname level. It cannot reliably remove ads delivered from the same hostname as wanted content, nor can it identify sponsored posts embedded in a social feed. HTTPS payload inspection is out of scope. Platform-specific app modifications, certificate interception, and security bypasses are out of scope.

## VPN coexistence
Android normally permits one active VPN at a time. ADZERO cannot coexist as a second independent VPN with another VPN. The app should detect/report the conflict where possible and let the user choose which VPN to use. No automatic takeover or deceptive reconnect loop.

## Testing gates
1. Pure unit tests for DNS parsing and policy decisions.
2. Unit tests for response validation and a controlled local UDP DNS test server.
3. Fuzz and malformed-input tests for packet parsers.
4. Integration tests for VPN routing and DNS forwarding.
5. Device tests for VPN consent, start/stop, network changes and notification controls.
6. Regression tests proving allowed domains resolve and blocked domains return the configured block response.
