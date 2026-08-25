# EndlinkJava standalone architecture

Status: design contract for the initial milestone
Date: 2026-08-25

## Goals

EndlinkJava is an independently implemented Java Edition frontend for Endlink. The default release is
one ordinary Endlink plugin jar. It accepts authenticated Java clients, translates their sessions to
Endlink's canonical frontend model, and relies on Endlink for the Bedrock backend connection.

The initial protocol pair is deliberately pinned:

- frontend: Java 26.2, protocol 776;
- backend through Endlink: Bedrock 1.26.40 through 1.26.44, protocol 2168.

Bedrock 1.26.45/protocol 2169 is newer. It is not an alias for 2168 and is not in the initial support
claim.

The first playable scope is authenticated join, initial terrain, bidirectional chat, movement, and
clean leave. Every Java player's Bedrock-facing display name is `*<authenticated Java name>`.

## Distribution boundary

`EndlinkJava.jar` must contain the core, the Java 776 implementation, translation logic, and compact
approved protocol facts. It must not contain a nested proxy, nested jars, Via-family code or data,
Mojang artifacts, a required native binary, or an extracted helper process.

Older Java versions may later be provided as optional protocol-module jars loaded through a small,
versioned EndlinkJava SPI. A module adapts one historical Java protocol into the same canonical Java
model; it does not open a second listener, own a Bedrock connection, or duplicate the shared
translation engine.

## Runtime boundary

```text
Authenticated Java 26.2 client (protocol 776)
                |
                | TCP, Java framing/compression/encryption
                v
        EndlinkJava Java frontend
        - handshake/status/login/configuration/play states
        - Mojang session verification
        - Java codec and canonical Java model
        - per-session semantic translation and reconciliation
                |
                | versioned, transport-neutral Endlink frontend API
                v
        Endlink frontend session
        - lifecycle, backend selection, switching and failover
        - canonical Bedrock events and live runtime registries/palettes
        - permissions, throttling and operational policy
                |
                v
  Endlink-supported Bedrock 1.26.40-1.26.44 backend (protocol 2168)
```

There is no loopback RakNet hop. EndlinkJava does not impersonate a normal Bedrock client to Endlink,
construct a self-signed Bedrock login chain, or receive a trusted-authentication bypass.

## Responsibility split

| Concern | EndlinkJava | Endlink |
| --- | --- | --- |
| Java TCP listener and Java protocol state | Owns | Does not expose |
| Java online-mode encryption and session verification | Owns | Receives only verified identity |
| Java packet codecs and version adapters | Owns | Does not expose |
| Java-to-canonical semantic state | Owns | Consumes canonical events |
| Bedrock transport, encryption and compression | Does not own | Owns |
| Bedrock backend login and connection | Does not own | Owns |
| Backend selection, switching and failover | Requests/observes | Owns |
| Live Bedrock runtime IDs and palettes | Resolves through API | Owns and supplies |
| Session limits and real-address policy | Enforces frontend limits | Coordinates global policy |
| Player presentation prefix | Produces `*<name>` | Preserves or reports rejection |

## Required Endlink frontend API

The API is versioned independently of EndlinkJava. The current API-2 attachment boundary passes
Cloudburst `BedrockPacket` objects at the packet boundary because that is Endlink's canonical backend
model; those host classes are compile-only and are not bundled. Before terrain translation is
declared complete, registry/palette snapshots and edition-neutral lifecycle events must be added so
translation logic does not depend on listener internals. The API must settle these capabilities:

1. Register and close a frontend connection with the verified remote address.
2. Create a frontend player from an authenticated Java UUID and profile name without accepting a
   caller-supplied Bedrock login JWT or XUID.
3. Keep authenticated UUID, authority-qualified principal, genuine XUID claim, and displayed name
   as distinct fields.
4. Deliver canonical client actions to the selected backend and receive canonical backend events.
5. Expose the selected backend's edition version, network protocol, dimensions, block/item/biome
   registries, and current runtime palettes as immutable session snapshots.
6. Notify EndlinkJava of backend selection, switch, failover, registry replacement, and close events.
7. Apply Endlink throttling, permissions, roster, capacity, and shutdown behavior to frontend
   sessions consistently with native sessions.
8. Return structured unsupported-event and unmapped-value errors rather than silently discarding
   state required for join or terrain.

The public boundary must not expose Endlink's RakNet session, raw listener internals, private keys,
Bedrock login-chain internals, or a flag equivalent to "trust this unauthenticated player."

## Protocol and mapping strategy

Java packet IDs and field layouts are owned by the Java 776 module. Edition-neutral concepts are
converted to small canonical records rather than passing Java packet objects into Endlink.

Bedrock numeric runtime IDs are session data, not durable mapping keys. Endlink supplies the live
backend registries and palettes; EndlinkJava resolves them by namespaced identifier plus normalized
properties. The distributable may include only reviewed, independently authored semantic rules and
small exception tables. It must not embed wholesale Bedrock palettes or copied cross-edition mapping
datasets.

An unmapped value must follow an explicit policy:

- fail the join when it is required to establish a coherent dimension or initial registry;
- use a documented safe fallback only for non-critical presentation data;
- emit bounded diagnostics containing semantic identifiers, not private player data;
- never guess a Bedrock numeric runtime ID from a different backend version.

## Session state machine

```text
accepted
  -> handshake
      -> status -> closed
      -> login -> authenticated -> configuration -> play -> closing -> closed
```

Only state-valid packets are decoded beyond their frame boundary. Authentication fails closed.
Packets queued while Endlink selects or switches a backend are bounded by count, bytes, and time.
Close is idempotent and releases both the Java connection and the corresponding Endlink frontend
session.

The playable path through `play` is:

1. project the Endlink/backend registry snapshot into Java configuration data;
2. establish dimension, spawn, abilities, game mode, time/weather, and required commands;
3. translate initial chunks, block states, biomes, lighting, and subsequent world updates;
4. translate bounded chat/components in both directions;
5. reconcile movement, corrections, teleport acknowledgements, and basic action state;
6. propagate client, backend, proxy, timeout, and authentication closes exactly once.

## Authentication and identity

Production has online mode only. EndlinkJava performs the vanilla encryption challenge and verifies
the session with Mojang. It never accepts an offline UUID fallback, Microsoft credentials, refresh
tokens, or a pre-authenticated username supplied by configuration.

One RSA login key pair belongs to one plugin-enable lifetime. Listener shutdown first prevents late
accepts, closes every session, interrupts bounded Session Server work, and then drops all key
references. The JDK's default RSA provider may reject `Destroyable.destroy()`, so EndlinkJava treats
explicit private-key destruction as best effort and does not claim guaranteed heap zeroization; a
reload generates fresh material. From the start of Encryption Request emission until AES is fully
installed, failures are close-only so an ambiguous transition can never emit plaintext.

The Java UUID and profile name used after login come from successful session verification. The
Bedrock-facing presentation name is formed from that authenticated name and always begins with `*`.
The prefix does not change the authenticated UUID. A maximum-length Java name must be covered by an
integration test; if an Endlink/backend field cannot represent the prefixed value, the API must
return a defined error or use a separately approved collision-safe representation. It must not
silently remove `*` or truncate names into collisions.

[ADR 0001](adr/0001-disjoint-account-principals.md) requires authority-qualified internal principals
and forbids synthesizing an XUID for a Java account. Endlink must send an empty direct-frontend XUID
while using `direct-frontend:<frontend-id>:<Mojang UUID>` for account correlation. Endlink API 2 now
implements that contract, and its regression tests inspect the forged backend identity, XUID, and
PlayFab claims. The remaining Gate 4 evidence is tracked separately from this completed identity
boundary.

## Version evolution

Each Java module declares the exact protocols it accepts. The default listener rejects unknown
protocols with a clear supported-version message; it does not attempt nearest-version decoding.

Endlink's backend descriptor is checked before session construction. Protocol 2169 requires a
separate reviewed adapter and regression corpus even where packets appear unchanged. It must not be
enabled by widening a numeric range or relabelling protocol 2168.

See [`SUPPORT_MATRIX.md`](SUPPORT_MATRIX.md) for claims and [`RELEASE_GATES.md`](RELEASE_GATES.md)
for the evidence required to change a claim to supported.
