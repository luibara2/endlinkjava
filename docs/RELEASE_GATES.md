# Release gates

Status: mandatory; no gate may be waived silently

A successful compilation is not a release decision. Every applicable gate below must have durable
evidence tied to the exact source commit and artifact SHA-256. Until then the support matrix remains
**Target** or **Experimental**.

## Gate 0: independent-input review

- No contributor used ViaProxy, ViaVersion, ViaBackwards, ViaRewind, ViaLegacy, ViaBedrock, or the
  legacy `viaendlink/bridge` implementation/data as an implementation or fixture source.
- No mechanical translation, decompilation, diff-derived behavior, copied packet table, copied
  mapping, copied test, or copied comment entered the repository.
- Every external influence has an immutable entry in `provenance/sources.toml`.
- Every generated or data-bearing runtime artifact and every golden vector set has a completed
  per-artifact source manifest.
- Entries marked pending, blocked, rejected, or reference-only are absent from redistributed output.
- A maintainer reviewed any Mojang-derived factual data against the intended distribution policy.

Evidence: reviewed source ledger, artifact manifests, repository scan report, and reviewer identity.

## Gate 1: dependency and build closure

- Direct, optional, annotation-processor, generator, and transitive dependencies are pinned and
  compatible with Apache-2.0 distribution.
- Dependency checksums and lock state verify from a clean checkout without mutable snapshots.
- The build produces byte-for-byte reproducible jars in the documented environment, or every known
  nondeterministic field is eliminated before release.
- An SPDX SBOM and consolidated `NOTICE` match the inspected artifact.
- Secret, credential, license, and prohibited-namespace scans pass.

Evidence: dependency report, verification result, two clean-build hashes, SBOM, `NOTICE`, and scans.

## Gate 2: standalone artifact

- The default deliverable is one ordinary `EndlinkJava.jar`.
- The jar contains no nested jar, extracted executable, required native binary, Via-family class or
  resource, Mojang jar/report/schema/asset, raw packet capture, or runtime-downloaded mapping cache.
- It does not launch a child proxy or open a loopback Bedrock/RakNet connection.
- Optional historical-protocol jars, when introduced, contain only their adapter and approved facts;
  they share the core SPI and are never bundled inside the default jar.
- Installation with Endlink is documented and removal leaves no generated executable behind.

Evidence: complete archive listing, dependency-origin report, forbidden-content scan, and smoke test.

## Gate 3: exact protocol behavior

- The Java listener advertises and accepts Java 26.2/protocol 776 only for the initial module.
- Unknown Java protocols are rejected before version-specific decoding with a useful message.
- Endlink positively reports a backend in its supported 1.26.40-1.26.44/protocol 2168 set.
- Bedrock 1.26.45/protocol 2169 and unknown future protocols are rejected; no nearest-version or
  inclusive-range fallback is used.
- Primitive, packet, state-transition, registry, and mapping tests pass against project-owned vectors.
- Pinned permissive Java and Bedrock oracles agree on the tested wire facts, with disagreements
  investigated rather than selected by convenience.
- Generator outputs reproduce byte-for-byte from recorded inputs and hashes.

Evidence: codec reports, differential-test versions/results, negative-version tests, generator log,
and output manifests.

## Gate 4: authentication and identity

- Production always performs Java online-mode encryption and Mojang session verification.
- Invalid sessions, HTTP 204, timeouts, malformed responses, rate limits, and service failures fail
  closed without an offline UUID fallback.
- Claimed login identity is replaced by the canonical authenticated profile.
- Microsoft credentials, refresh/access tokens, AES secrets, RSA private keys, and live session data
  are never accepted in project configuration, fixtures, logs, telemetry, or CI.
- Bedrock-facing presentation is exactly `*<authenticated-name>` and authenticated UUID remains a
  separate field.
- Empty, unusual, colliding, and maximum-length valid Java names are tested. The implementation never
  removes `*` or silently truncates two identities into the same visible/internal identity.
- Synthetic internal identity cannot collide with or claim a genuine Bedrock XUID.

Evidence: mock-service matrix, cryptographic vectors, redacted live-auth result, name-boundary tests,
and the accepted identity ADR.

## Gate 5: Endlink API lifecycle

- A fake frontend can register, receive a backend registry snapshot, exchange canonical events,
  switch/fail over, and close without constructing a RakNet client session.
- EndlinkJava reports the verified remote address and participates in Endlink throttling/capacity rules.
- Backpressure exists in both directions; queued packets/bytes/time are bounded.
- Backend registry and palette replacement invalidates stale translation state atomically.
- Close is idempotent and leaves no roster entry, frontend session, listener task, timer, chunk cache,
  or backend reference behind.
- Existing native-Bedrock Endlink regression tests remain green.

Evidence: fake-frontend integration tests, switching/failure tests, leak assertions, and Endlink suite.

## Gate 6: playable milestone

Using an authenticated vanilla Java 26.2/protocol 776 client and each Endlink backend patch claimed in
the matrix:

- join reaches play state and the player appears with the `*` prefix;
- spawn terrain renders with correct representative blocks, biomes, lighting, and live block updates;
- two-way chat works and malformed/oversized components are contained to the sending session;
- walking, looking, jumping, sprinting/sneaking, server correction, teleport acknowledgement,
  respawn, and required dimension/backend transitions remain synchronized;
- client leave, kick, backend loss, authentication failure, timeout, Endlink shutdown, and plugin
  disable each close both sides exactly once;
- reconnecting after every close mode succeeds without stale state.

Raw authenticated captures are not release evidence. Store a sanitized scenario/result record and
hashes of synthetic/minimized fixtures only.

Evidence: versioned manual checklist, automated integration results, screenshots/log excerpts with
personal data removed, and issue disposition.

## Gate 7: hostile-input and resource limits

- Tests cover overlong VarInts, partial frames, invalid state/order, malformed UTF-8, oversized arrays
  and components, deep/large NBT, compression bombs, stale acknowledgements, and packet floods.
- Timeouts cover handshake, login, configuration, idle play, backend selection, and shutdown.
- Limits cover connections/attempts per address, frame sizes, decompressed sizes and ratios, queued
  bytes/packets, chunks, entities, registries, mappings, and diagnostics.
- Fuzz/property tests run for parsers reachable before authentication.
- The release documents a configured concurrent-Java-player capacity strictly below 100 and passes a
  soak test at that declared cap without unbounded memory, queue, task, or latency growth.
- Authentication HTTP calls use bounded timeouts, response sizes, concurrency, and retry behavior.

Evidence: limit table, fuzz corpus/result, load configuration, soak graphs, heap/task comparison, and
failure-injection results.

### Run of 2026-12-22 (desktop only, not the live proxy)

Setup: three desktop cores and a 1600 MB heap for the proxy, a flat vanilla BDS behind it, bots on protocol 776
from `java-test-client/rig/load/LoadBots.java`, Mojang's check replaced by a local one in a jar that is never
shipped. All bots walk in one spot, so every bot sees every other: the worst case for movement packets.

| Players | CPU, steady | Join, median / worst | Heap in use | Dropped |
| ---: | ---: | --- | ---: | ---: |
| 20 | 0.6 cores | 0.6 s / 0.9 s | 273 MB | 0 |
| 40 | 1.7 cores | 1.2 s / 12.8 s | 601 MB | 0 |
| 60 | 2.6 cores | 3.2 s / 13.3 s | 523 MB | 19 |
| 80 | 2.9 cores | 5.3 s / 45.7 s | 924 MB | 25, and 4 never joined |

- Forty is what three fast cores hold. the live host has three slower ones that also carry every Bedrock player, so
  **the live `max-java-players=80` is not safe**. Start public testing at 15 to 20 and measure there.
- Attackers, five at a time beside two honest players: malformed packets, dig floods, inventory click floods,
  oversized books, command floods, impossible positions, packet floods and clients that never read. The honest
  players were never disconnected and the heap returned to its idle size every time.
- Before login: 2,000 junk connections and 100 idle ones were all closed on time.
- Found by reading the code as an attacker, fixed the same night, covered by unit tests: silent connections
  could fill every player slot; one failed `accept` ended the listener and every Java session; an IPv6 network
  counted as unlimited addresses; sixteen stalled downloads blocked the resource pack server.
- A Bedrock player's command round trip was 147 ms alone, 289 ms beside 20 bots and 301 ms (one in ten 3.8 s or
  more) beside 40. With that player on a separate proxy it was no better (142, 735 and 3,974 ms), so the delay is
  the test server's and this rig cannot show what the proxy itself adds.
- Reloading: without players nothing stays behind. With a player each time, memory stops growing at six old copies,
  about 50 MB, after the fifth reload and stays flat through the ninth.
- Not covered: a run on the live host, and floods from many networks at once.

## Gate 8: operator and release review

- Configuration reference, secure defaults, install/upgrade/remove procedures, supported-version
  message, diagnostics, and known limitations are complete.
- `README.md`, `SUPPORT_MATRIX.md`, plugin metadata, artifact manifest, and release notes agree exactly.
- The release never calls protocol 2168 or Bedrock 1.26.40-1.26.44 “latest” or “current.” It states
  that 1.26.45/protocol 2169 is newer and unsupported until separately qualified.
- The artifact was tested from the exact candidate bytes, not a local development classpath.
- All commits remain local unless the user separately authorizes a push.

Evidence: documentation review, candidate SHA-256, clean-install test, signed-off gate checklist, and
maintainer release decision.

## Gate result format

For each candidate, record:

```text
candidate commit:
artifact path and SHA-256:
Java game/protocol: 26.2 / 776
Bedrock game/protocol: 1.26.40-1.26.44 / 2168
gate 0..8: PASS or NOT APPLICABLE, evidence link
manual account/backend tester and date:
open exceptions: none
reviewer:
```

Any `FAIL`, missing evidence, unresolved provenance entry, or open exception blocks the **Supported**
claim and public release.
