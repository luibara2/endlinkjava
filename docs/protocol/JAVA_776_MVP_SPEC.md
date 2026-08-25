# Java Edition 26.2 protocol 776 MVP specification

Status: verified independent behavior specification for the EndlinkJava MVP.

- Primary source ID: `minestom-java-26.2`
- Source revision: `84ab796cc87ae6b84613f56b106c66283c55f559`
- Source tag: `2026.07.22-26.2`
- Source license: Apache License 2.0

This document records independently implementable wire facts. It does not reproduce source code. Fact IDs are stable: do not reuse or renumber them when a fact is changed; mark the old fact superseded instead.

## Notation

- Server means the EndlinkJava Java listener.
- Serverbound means Java client to EndlinkJava.
- Clientbound means EndlinkJava to Java client.
- `VarInt` is a signed 32-bit Minecraft VarInt.
- `String` is a VarInt UTF-8 byte length followed by those bytes.
- `ByteArray` is a VarInt byte count followed by those bytes.
- Integers, floating-point values, and UUID halves are big-endian.
- Optional normally means one Boolean byte followed by the value when true.

## Wire and status facts

- **WIRE-001**: The supported client version is Java Edition `26.2`, protocol `776`.
- **WIRE-002**: A VarInt carries seven data bits per byte, is not ZigZag encoded, and occupies at most five bytes. Negative values occupy five bytes.
- **WIRE-003**: An uncompressed packet is `VarInt framedLength`, `VarInt packetId`, then payload. `framedLength` counts the packet ID and payload, not its own bytes.
- **WIRE-004**: After compression is enabled, every packet is `VarInt framedLength`, `VarInt uncompressedLength`, then packet data. `uncompressedLength=0` means packet data is uncompressed. A positive value means zlib data that must inflate to exactly that many bytes, including packet ID.
- **WIRE-005**: Set Compression itself uses the old framing. Compression applies to every later packet in both directions.
- **WIRE-006**: Encryption covers the complete framed byte stream, including length prefixes. Outbound order is packet encode, optional compression wrapper, outer frame, then encryption; inbound order is decryption, outer-frame split, then optional decompression.
- **WIRE-007**: UUID encoding is the most-significant 64 bits followed by the least-significant 64 bits.
- **WIRE-008**: Lists and maps begin with a VarInt entry count. A variable BitSet begins with a VarInt long count followed by 64-bit words.
- **WIRE-009**: The reference limit is 8,192 framed bytes in HANDSHAKE and LOGIN and 2,097,151 bytes in other states. STATUS is not covered by the smaller reference limit.
- **WIRE-010**: Generic String and ByteArray serializers have no field-specific reference cap beyond the containing packet. Every EndlinkJava decoder must therefore apply an explicit semantic cap before allocation.
- **WIRE-011**: Reject negative lengths, over-five-byte VarInts, truncated values, trailing bytes in strict packets, inflate-length mismatches, excessive inflate ratios, and values over the state limit.

### Handshake and status packets

| Fact ID | Direction/state | ID | Fields in wire order |
|---|---|---:|---|
| **WIRE-012** | Serverbound HANDSHAKE | `0x00` | protocol VarInt; server address String; port unsigned short; intent VarInt |
| **WIRE-013** | Serverbound STATUS | `0x00` | empty |
| **WIRE-014** | Clientbound STATUS | `0x00` | status JSON String |
| **WIRE-015** | Serverbound STATUS | `0x01` | ping payload long |
| **WIRE-016** | Clientbound STATUS | `0x01` | the same ping payload long |

- **WIRE-017**: Intent values are `1` status, `2` login, and `3` transfer. The MVP rejects transfer.
- **WIRE-018**: The verified normal server-address limit is 255 characters.
- **WIRE-019**: Status JSON reports `version.name="26.2"` and `version.protocol=776`. Supported fields include `description`, `players`, optional PNG favicon, and `enforcesSecureChat`.
- **WIRE-020**: Flush the status ping reply before closing the connection. Login rejects any protocol other than 776; status may answer other protocol probes while advertising 776.

## Authentication facts

### Login packets

| Fact ID | Direction | ID | Fields in wire order |
|---|---|---:|---|
| **AUTH-001** | Serverbound | `0x00` | username String; claimed profile UUID |
| **AUTH-002** | Clientbound | `0x01` | server ID String; public-key ByteArray; verify-token ByteArray; should-authenticate Boolean |
| **AUTH-003** | Serverbound | `0x01` | RSA-encrypted shared-secret ByteArray; RSA-encrypted verify-token ByteArray |
| **AUTH-004** | Clientbound | `0x03` | compression threshold VarInt |
| **AUTH-005** | Clientbound | `0x02` | profile UUID; profile name String; property list; session UUID |
| **AUTH-006** | Serverbound | `0x03` | empty Login Acknowledged |
| **AUTH-007** | Clientbound failure | `0x00` | JSON text-component String |

- **AUTH-008**: A profile property is name String, value String, then optional signature String. The verified property-count limit is 1,024.
- **AUTH-009**: The verified username limit is 16 characters. Online account names match `[A-Za-z0-9_]{3,16}`.
- **AUTH-010**: Generate a 1,024-bit RSA key pair for each plugin enable lifetime and a new unpredictable four-byte verify token for each connection.
- **AUTH-011**: Send an empty server ID, the RSA public key in X.509 SubjectPublicKeyInfo DER form, the token, and `shouldAuthenticate=true`.
- **AUTH-012**: RSA ciphertexts are the modulus size. Decrypt using RSA PKCS#1 v1.5 padding, require a 16-byte AES secret, require a four-byte token, and compare the token in constant time.
- **AUTH-013**: After Encryption Response, use `AES/CFB8/NoPadding` with the shared secret as both key and IV. Encryption Response is plaintext; all following bytes are encrypted.
- **AUTH-014**: The server digest is SHA-1 of server-ID ISO-8859-1 bytes, shared-secret bytes, then public-key DER bytes.
- **AUTH-015**: Encode the digest as a signed two's-complement hexadecimal integer: lowercase, no zero padding, and a leading minus sign for a negative value.
- **AUTH-016**: Verify the join with `GET https://sessionserver.mojang.com/session/minecraft/hasJoined?username=<encoded>&serverId=<encoded>`. An optional `ip` query value may bind the real peer address.
- **AUTH-017**: Require a successful, bounded JSON response containing a valid 32-hex profile UUID and canonical profile name. Bound and preserve profile properties; ignore unknown JSON fields.
- **AUTH-018**: HTTP failure, TLS failure, timeout, non-success response, empty response, malformed JSON, invalid identity, or token/crypto failure rejects login. Authentication is fail-closed.
- **AUTH-019**: The Session Server identity is authoritative. The Login Start UUID and name are not authorization evidence.
- **AUTH-020**: Microsoft/Mojang credentials stay in the Java client. EndlinkJava does not request, read, log, or store them.
- **AUTH-021**: Authenticate the unprefixed Mojang name. After success, expose `*` plus the canonical name to Endlink while retaining the canonical unprefixed profile on the Java connection.
- **AUTH-022**: Do not attach the Endlink frontend until Session Server verification succeeds.
- **AUTH-023**: Once writing Encryption Request begins, an indeterminate or incomplete encryption transition is close-only. Do not risk a plaintext Login Disconnect until the AES stream is installed; after installation, all disconnect bytes use that stream.
- **AUTH-024**: Login timeout is an absolute resource deadline. It closes the socket and interrupts in-flight Session Server verification; verifier implementations must respond promptly to interruption.
- **AUTH-025**: Once the Session Server's HTTP status is known to be 429, classify the attempt as rate limited even if its body is oversized, truncated, fails, or times out, then apply the configured shared authentication backoff.

## Directional state facts

- **STATE-001**: Maintain independent inbound and outbound protocol states.
- **STATE-002**: The client Handshake changes inbound and outbound state from HANDSHAKE to STATUS or LOGIN.
- **STATE-003**: Clientbound Login Success uses a LOGIN packet ID and then changes outbound state to CONFIGURATION.
- **STATE-004**: Inbound remains LOGIN until serverbound Login Acknowledged, which changes inbound state to CONFIGURATION.
- **STATE-005**: Clientbound Finish Configuration uses a CONFIGURATION packet ID and then changes outbound state to PLAY.
- **STATE-006**: Inbound remains CONFIGURATION until serverbound Finish Configuration, which changes inbound state to PLAY.
- **STATE-007**: Later reconfiguration begins with clientbound Play `0x76` Start Configuration. Serverbound Play `0x10` Configuration Acknowledged changes inbound state to CONFIGURATION.
- **STATE-008**: Do not send initial Play packets until the serverbound Finish Configuration is received.

## Configuration facts

| Fact ID | Direction | ID | Packet |
|---|---|---:|---|
| **CONFIG-001** | Serverbound | `0x00` | Client Settings |
| **CONFIG-002** | Serverbound | `0x03` | Finish Configuration, empty |
| **CONFIG-003** | Serverbound | `0x04` | Keep Alive, long |
| **CONFIG-004** | Serverbound | `0x07` | Selected Known Packs |
| **CONFIG-005** | Clientbound | `0x01` | Plugin Message |
| **CONFIG-006** | Clientbound | `0x02` | Disconnect, NBT component |
| **CONFIG-007** | Clientbound | `0x03` | Finish Configuration, empty |
| **CONFIG-008** | Clientbound | `0x04` | Keep Alive, long |
| **CONFIG-009** | Clientbound | `0x07` | Registry Data |
| **CONFIG-010** | Clientbound | `0x0C` | Enabled Features |
| **CONFIG-011** | Clientbound | `0x0D` | Tags |
| **CONFIG-012** | Clientbound | `0x0E` | Select Known Packs |

- **CONFIG-013**: Client Settings fields are locale String; view distance byte; chat mode VarInt (`0` all, `1` system, `2` none); chat colors Boolean; displayed skin-parts byte; main hand VarInt (`0` left, `1` right); text filtering Boolean; server listings Boolean; particles VarInt (`0` all, `1` decreased, `2` minimal).
- **CONFIG-014**: Known Packs is a VarInt count followed by namespace, ID, and version Strings per entry. The verified limit is 64 entries.
- **CONFIG-015**: Offer `minecraft`, `core`, `26.2`. Reject duplicates and any response entry that was not offered.
- **CONFIG-016**: Registry Data is registry-ID String and VarInt entry count. Each entry is entry-ID String, Boolean data-present, then nameless NBT when present.
- **CONFIG-017**: A client that confirms the core pack can resolve core entries whose Registry Data has `data-present=false` — but only if the tags those entries reference are already bound. Observed 2026-08-25 against a stock 26.2 client: with an empty Tags packet the client aborted with `Failed to load registries due to errors`, because `dimension_type` carries `infiniburn = "#minecraft:infiniburn_overworld"` (a block tag) and every `enchantment` carries `exclusive_set`, `supported_items` and `primary_items` (an enchantment tag and two item tags). Tags are therefore mandatory, not optional, whenever `data-present=false` is used.
- **CONFIG-018**: Enabled Features is a VarInt count and feature Strings, with a verified maximum of 1,024. Include `minecraft:vanilla`.
- **CONFIG-019**: Tags is a VarInt registry count. Each registry has an ID String and VarInt tag count. Each tag has an ID String, VarInt entry count, and numeric VarInt entries.
- **CONFIG-020**: The verified client plugin-message limits are 256 channel characters and 32,767 payload bytes. Plugin payload consumes the remaining packet bytes rather than carrying another outer length.
- **CONFIG-021**: The brand message uses channel `minecraft:brand`; its raw payload contains one String, such as `EndlinkJava`.
- **CONFIG-022**: The reference sends 27 dynamic registry packets: chat type, biome, dialog, damage type, trim material, trim pattern, banner pattern, enchantment, painting variant, jukebox song, instrument, wolf variant, wolf sound variant, cat variant, cat sound variant, chicken variant, chicken sound variant, cow variant, cow sound variant, frog variant, pig variant, pig sound variant, zombie-nautilus variant, world clock, timeline, dimension type, and sulfur-cube archetype.
- **CONFIG-023**: Reference order is brand, Select Known Packs and response, Enabled Features, Registry Data, Tags, then Finish Configuration.

## Initial play facts

| Fact ID | Direction | ID | Packet and fields |
|---|---|---:|---|
| **PLAY-001** | Serverbound | `0x00` | Teleport Confirm: teleport ID VarInt |
| **PLAY-002** | Serverbound | `0x0B` | Chunk Batch Received: target chunks/tick float |
| **PLAY-003** | Serverbound | `0x0D` | Tick End, empty |
| **PLAY-004** | Serverbound | `0x1C` | Keep Alive: long |
| **PLAY-005** | Serverbound | `0x2C` | Player Loaded, empty |
| **PLAY-006** | Clientbound | `0x0A` | Difficulty: difficulty VarInt; locked Boolean |
| **PLAY-007** | Clientbound | `0x0B` | Chunk Batch Finished: batch size VarInt |
| **PLAY-008** | Clientbound | `0x0C` | Chunk Batch Start, empty |
| **PLAY-009** | Clientbound | `0x20` | Disconnect: NBT component |
| **PLAY-010** | Clientbound | `0x26` | Change Game State: reason VarInt; value float |
| **PLAY-011** | Clientbound | `0x2C` | Keep Alive: long |
| **PLAY-012** | Clientbound | `0x2D` | Chunk Data and Light |
| **PLAY-013** | Clientbound | `0x30` | Update Light: chunk X VarInt; chunk Z VarInt; light data |
| **PLAY-014** | Clientbound | `0x31` | Join Game |
| **PLAY-015** | Clientbound | `0x48` | Player Position and Look |
| **PLAY-016** | Clientbound | `0x49` | Player Rotation |
| **PLAY-017** | Clientbound | `0x5E` | View Position: chunk X VarInt; chunk Z VarInt |
| **PLAY-018** | Clientbound | `0x5F` | View Distance: VarInt |
| **PLAY-019** | Clientbound | `0x6F` | Simulation Distance: VarInt |
| **PLAY-020** | Clientbound | `0x76` | Start Configuration, empty |

- **PLAY-021**: Join Game fields are entity ID int; hardcore Boolean; world String list; max players VarInt; view distance VarInt; simulation distance VarInt; reduced-debug Boolean; respawn-screen Boolean; limited-crafting Boolean; spawn info; online-mode Boolean; secure-chat-enforcement Boolean.
- **PLAY-022**: Spawn info is dimension-type ID VarInt; world String; hashed seed long; game-mode byte; previous-game-mode byte; debug Boolean; flat Boolean; optional death location; portal cooldown VarInt; sea level VarInt.
- **PLAY-023**: Game modes are `0` survival, `1` creative, `2` adventure, and `3` spectator. Previous game mode uses `-1` for absent.
- **PLAY-024**: A death location is a world String and one packed block-position long.
- **PLAY-025**: The verified Join Game world-list maximum is 32,767. Apply a much smaller EndlinkJava policy cap.
- **PLAY-026**: Online mode must be true. Secure-chat enforcement remains false until EndlinkJava validates the complete signature and acknowledgment protocol.
- **PLAY-027**: A reference-compatible minimum sequence is Join Game, Difficulty, View Position, Chunk Batch Start, one or more Chunk Data packets, Chunk Batch Finished, absolute Position and Look, then Change Game State reason `13` with float `0`.
- **PLAY-028**: Position and Look fields are teleport ID VarInt; position X/Y/Z doubles; delta X/Y/Z doubles; yaw float; pitch float; relative-flags int.
- **PLAY-029**: Relative flags are X `0x01`, Y `0x02`, Z `0x04`, yaw `0x08`, pitch `0x10`, delta X `0x20`, delta Y `0x40`, delta Z `0x80`, and rotate delta `0x100`.
- **PLAY-030**: Initial spawn uses absolute flags `0`, zero delta, and a nonnegative teleport ID. Do not accept movement until the matching Teleport Confirm.
- **PLAY-031**: The verified reference sanitizes NaN chunk rates and clamps the effective rate to `0.01..64` chunks per tick.

## Chunk and light facts

- **CHUNK-001**: Chunk Data begins with chunk X int and chunk Z int.
- **CHUNK-002**: Heightmaps are a VarInt map count. Each entry is heightmap-type VarInt, VarInt long-array count, then longs. World Surface has type ID `1`; Motion Blocking has type ID `4`.
- **CHUNK-003**: Section bytes are carried in one ByteArray. Sections are ordered bottom to top; their count is implied by the selected dimension height.
- **CHUNK-004**: Each section is non-air block count short, liquid count short, block-state palette, then biome palette.
- **CHUNK-005**: A palette starts with a bits-per-entry byte. Bits `0` means one global-value VarInt and no packed longs.
- **CHUNK-006**: Indirect block palettes use `4..8` bits, followed by VarInt palette length and global state-ID VarInts. Direct block palettes use exactly 15 bits and omit the palette list.
- **CHUNK-007**: Indirect biome palettes use `1..3` bits. Direct biome width is derived from the configured biome count.
- **CHUNK-008**: Protocol 776 does not prefix palette packed longs with a long-array count. The count is `ceil(entryCount / floor(64 / bitsPerEntry))`.
- **CHUNK-009**: A block palette contains 4,096 entries and a biome palette 64 entries. Values occupy low bits first and never cross a long boundary.
- **CHUNK-010**: Palette coordinate order is X fastest, then Z, then Y. Block index is `(y << 8) | (z << 4) | x`; biome index is `(y << 4) | (z << 2) | x`.
- **CHUNK-011**: After section bytes comes a VarInt block-entity count. Each block entity is packed local X/Z byte, absolute Y short, block-entity-type VarInt, then nameless NBT.
- **CHUNK-012**: Vanilla overworld uses minimum Y `-64` and height `384`, therefore 24 sections.
- **CHUNK-013**: Overworld heightmaps use nine-bit values. X is fastest, then Z. Values are offsets from `minimumY - 1`; an empty column is zero.
- **CHUNK-014**: Light data is sky mask, block mask, empty-sky mask, empty-block mask, sky-light ByteArray list, then block-light ByteArray list.
- **CHUNK-015**: Each light mask is a variable BitSet. Each light list begins with a VarInt count and has a verified maximum of 256 arrays.
- **CHUNK-016**: Each populated section light array is 2,048 bytes. Because masks include an outer section below and above, real section index `i` maps to bit `i+1`.
- **CHUNK-017**: Light nibble index is `(y << 8) | (z << 4) | x`; an even index occupies the low nibble.
- **CHUNK-018**: Chunk Batch Finished carries the exact number of Chunk Data packets between the preceding start and finish. Bound outstanding batches and wait for Chunk Batch Received acknowledgments.

## Movement facts

| Fact ID | Direction | ID | Fields |
|---|---|---:|---|
| **MOVE-001** | Serverbound | `0x1E` | X/Y/Z doubles; flags byte |
| **MOVE-002** | Serverbound | `0x1F` | X/Y/Z doubles; yaw/pitch floats; flags byte |
| **MOVE-003** | Serverbound | `0x20` | yaw/pitch floats; flags byte |
| **MOVE-004** | Serverbound | `0x21` | flags byte |
| **MOVE-005** | Serverbound | `0x2A` | entity ID VarInt; action VarInt; horse-jump boost VarInt |
| **MOVE-006** | Serverbound | `0x2B` | input flags byte |

- **MOVE-007**: Movement flags bit `0` means on ground and bit `1` means horizontal collision.
- **MOVE-008**: Input bits are forward `0x01`, backward `0x02`, left `0x04`, right `0x08`, jump `0x10`, shift `0x20`, and sprint `0x40`.
- **MOVE-009**: Entity action IDs are `0` leave bed, `1` start sprinting, `2` stop sprinting, `3` start horse jump, `4` stop horse jump, `5` open horse inventory, and `6` start Elytra flight.
- **MOVE-010**: Reject non-finite coordinates and rotations. The verified reference coordinate bound is absolute `2,000,000,000`; EndlinkJava may apply a stricter world-aware bound.
- **MOVE-011**: Java movement Y is feet position. Coordinate translation must not assume Bedrock uses the same vertical anchor.

## Chat facts

| Fact ID | Direction | ID | Fields |
|---|---|---:|---|
| **CHAT-001** | Serverbound | `0x06` | acknowledgment offset VarInt |
| **CHAT-002** | Serverbound | `0x07` | command String |
| **CHAT-003** | Serverbound | `0x08` | signed command fields |
| **CHAT-004** | Serverbound | `0x09` | chat-message fields |
| **CHAT-005** | Serverbound | `0x0A` | chat-session update fields |
| **CHAT-006** | Clientbound | `0x21` | disguised-chat fields |
| **CHAT-007** | Clientbound | `0x41` | signed player-chat fields |
| **CHAT-008** | Clientbound | `0x79` | NBT component; overlay Boolean |

- **CHAT-009**: Command and chat content have a verified maximum of 256 characters.
- **CHAT-010**: Chat Message is content String; timestamp long milliseconds; salt long; optional raw 256-byte signature; acknowledgment offset VarInt; fixed 20-bit acknowledgment set; checksum byte.
- **CHAT-011**: The fixed 20-bit acknowledgment set occupies exactly three bytes, least-significant bits first.
- **CHAT-012**: Signed Command is command String; timestamp long; salt long; argument-signature list; last-seen update; checksum byte. The verified argument-signature maximum is eight and every signature is 256 raw bytes.
- **CHAT-013**: A last-seen update is offset VarInt followed by the same fixed three-byte set. The verified last-seen window is 20.
- **CHAT-014**: Chat Session Update is session UUID; expiration timestamp long milliseconds; public-key ByteArray; signature ByteArray.
- **CHAT-015**: Disguised Chat is NBT message component; chat-type VarInt; NBT sender-name component; optional NBT target-name component.
- **CHAT-016**: MVP output uses System Chat `0x79`, `overlay=false`, and a plain text component such as `<*Alice> hello`. This avoids manufacturing a signed-player-chat chain.
- **CHAT-017**: Parse and bound all incoming signature, acknowledgment, and checksum fields even when secure-chat enforcement is disabled.
- **CHAT-018**: Login Disconnect uses a JSON component String. Configuration Disconnect, Play Disconnect, Disguised Chat, and System Chat use nameless NBT components.
- **CHAT-019**: A sufficient plain NBT component is a nameless compound containing String tags `type="text"` and `text="<message>"`.

## Keepalive and leave facts

- **LEAVE-001**: Configuration Keep Alive is clientbound and serverbound ID `0x04`, carrying one long.
- **LEAVE-002**: Play Keep Alive is clientbound `0x2C` and serverbound `0x1C`, carrying one long.
- **LEAVE-003**: Maintain one outstanding keepalive ID and require the exact echo. Reject an incorrect or duplicate response.
- **LEAVE-004**: The protocol does not mandate an interval. The verified reference sends after 10 seconds and times out at 15 seconds.
- **LEAVE-005**: Java clients send no leave packet. EOF, connection reset, timeout, or local close constitutes leave.
- **LEAVE-006**: On a server-side close, use Login Disconnect `0x00`, Configuration Disconnect `0x02`, or Play Disconnect `0x20` for the current stable outbound state, flush with a deadline, then close TCP. Hard-close without a packet when encryption, compression, or a state-registry transition is indeterminate.
- **LEAVE-007**: Endlink frontend close is idempotent and occurs exactly once. Authentication failure closes without ever attaching it.

## Authoritative confirmation from the official generator

On 2026-08-25 the hash-pinned official 26.2 server artifact
(`sha1:823e2250d24b3ddac457a60c92a6a941943fcd6a`) was run locally with `--reports`, which is the use
`docs/PROVENANCE_POLICY.md` permits for an `authoritative-reference-only` source. Neither the jar nor
the reports are committed. Two results are recorded here as facts.

- **CONFIRM-001**: Every packet identifier this document records was checked against the generated
  packet report and matched exactly, in all five states and both directions. That covers
  `WIRE-012` .. `WIRE-016`, `AUTH-001` .. `AUTH-007`, `CONFIG-001` .. `CONFIG-012`, and
  `PLAY-001` .. `PLAY-020`. No identifier needed correcting.
- **CONFIRM-002**: The vanilla datapack carries exactly the 27 dynamic registry directories
  `CONFIG-022` names, confirming both the count and the category list. Their wire identifiers are
  `minecraft:<directory>`, with the biome registry at `minecraft:worldgen/biome`.
- **CONFIRM-003**: A tag file path is `data/minecraft/tags/<registry path>/<tag name>.json`, where the
  tag name may itself contain slashes (`block/mineable/pickaxe` is registry `minecraft:block`, tag
  `minecraft:mineable/pickaxe`). The registry is recovered by longest-prefix match against the known
  registry set. A tag value is an identifier, a `#`-prefixed reference to another tag in the same
  registry, or an object with `id` and an optional `required` flag; the wire form carries only
  numbers, so references are flattened and unresolvable non-required values are dropped.

## UNKNOWN and RELEASE-GATE items

- **UNKNOWN-001**: Protocol 776 requires the trailing Login Success session UUID. The reference sends the all-zero UUID, but its intended vanilla meaning was not established.
- **UNKNOWN-002**: *Superseded by `CONFIRM-002` and `GATE-JAVA-776-001`.* The entry identifiers are now
  extracted by a reproducible project generator. The resulting numeric ids are **not** a vanilla
  ordering: the client numbers entries by their position in the Registry Data packets EndlinkJava
  sends, so the emitted order is itself the contract and is fixed by sorting each registry.
- **UNKNOWN-003**: *Partly answered.* An empty tag set is definitively **not** accepted; see `CONFIG-017`. EndlinkJava now sends every vanilla tag whose registry the client knows. The true minimum subset is still unestablished and is not worth establishing: sending them all is what the reference does.
- **UNKNOWN-004**: The semantic validation algorithm for the protocol-776 chat checksum was not established.
- **UNKNOWN-005**: Java feet-position to Bedrock movement-position Y conversion requires Bedrock-side verification.
- **UNKNOWN-006**: The reference successfully sends an empty Join Game world list, but vanilla-client behavior must be confirmed in EndlinkJava's exact initial sequence.

- **GATE-JAVA-776-001**: *Partly met.* The registry entry order, biome ids, and the default state ids
  of the fourteen blocks the terrain encoder names are generated, pinned, and manifested by
  `provenance/java-776-generated-catalog.source.json`; the generator reproduces byte for byte.
  Outstanding: the full Java block-state table needed for real terrain, block-entity ids, tag
  memberships, and **maintainer ratification of the redistribution decision**, which no automated
  review can supply.
- **GATE-JAVA-776-002**: A stock paid-account 26.2 client completes encryption, Session Server authentication, Login Acknowledged, known-pack negotiation, configuration, and initial Play transition.
- **GATE-JAVA-776-003**: Confirm whether stock 26.2 always returns `minecraft/core/26.2`; if it does not, implement and provenance-review full registry NBT.
- **GATE-JAVA-776-004**: Confirm the Login Success session UUID value with a real client and a captured state assertion.
- **GATE-JAVA-776-005**: Confirm Join Game, first chunk batch, teleport confirmation, reason-13 game-state packet, and Player Loaded order without a terrain-loading hang.
- **GATE-JAVA-776-006**: Confirm non-air block palettes, biome palettes, heightmaps, light masks, liquid counts, block entities, chunk replacement, and unload behavior.
- **GATE-JAVA-776-007**: Confirm Java-to-Bedrock movement position, rotation, on-ground, sprint, sneak, and teleport conversions.
- **GATE-JAVA-776-008**: Keep `enforcesSecureChat=false` until signature, last-seen, and checksum validation is implemented and tested.
- **GATE-JAVA-776-009**: Exercise malformed framing, allocation bounds, compression bombs, slow login, Session Server failure, wrong nonce, wrong keepalive, duplicate finish packets, and close races.
- **GATE-JAVA-776-010**: Real-account tests use operator-provided interactive credentials only; automated tests use an injected fake Session Server and never persist tokens.
