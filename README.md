# EndlinkJava

[![Build](https://github.com/luibara2/endlinkjava/actions/workflows/build.yml/badge.svg)](https://github.com/luibara2/endlinkjava/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/luibara2/endlinkjava?include_prereleases&sort=semver)](https://github.com/luibara2/endlinkjava/releases)
[![Licence](https://img.shields.io/badge/licence-Apache--2.0-blue)](LICENSE)
[![Minecraft Java](https://img.shields.io/badge/Minecraft%20Java-26.2%20to%2026.4.1-brightgreen)](#versions)
[![Endlink](https://img.shields.io/badge/Endlink-0.9.0%2B-brightgreen)](https://github.com/luibara2/endlink/releases)

Lets Minecraft: Java Edition players join the Bedrock servers behind an [Endlink](https://github.com/luibara2/endlink) proxy.

It is one addon jar for the proxy. The Bedrock servers behind it need no plugin or mod for it, and Java players need no mod.
Java and Bedrock players share the same worlds.

> ### Status: beta
>
> Java players can join, build, fight, trade, chat and move between servers. Some things still look different from Bedrock or
> are missing, so read the [known issues](docs/KNOWN-ISSUES.md) and try it with a few players first.

**Contents:** [What works](#what-works) · [Versions](#versions) · [Install](#install) · [Settings](#settings) ·
[Custom content](#custom-blocks-items-and-entities) · [Problems](#problems-and-questions) · [Building](#building) ·
[Related](#related) · [Licence](#licence)

## What works

| | |
| --- | --- |
| **World** | Terrain, light, water, weather, block entities, particles, sounds, the Nether and the End |
| **Items** | Inventory, crafting with the recipe book, chests and other containers, anvils, enchanting, brewing, villager trading, maps, books |
| **Entities** | Mobs, players, equipment, vehicles, leads, item frames, armour stands, Bedrock skins (not persona skins) |
| **Server features** | Chat, commands, forms, NPC dialogs, scoreboards, boss bars, titles, kick and ban messages |
| **Proxy** | Switching between backends without reconnecting |
| **Custom content** | Blocks, items and entities from Bedrock packs, after converting the pack |

## Versions

**Java Edition clients**

| Version | Protocol | State |
| --- | ---: | --- |
| 26.4.1 | 779 | Works, tested with a real client on every backend below except 1.26.45 to 1.26.52 |
| 26.4 | 778 | Works, tested with a real client |
| 26.3 | 777 | Works, played with a real client |
| 26.2 | 776 | Works, played with a real client the most |
| Older | | Refused with a message that names the versions that work |

**Bedrock backends**

| Version | Protocol | State |
| --- | ---: | --- |
| 1.26.70 to 1.26.71 | 2259 | Works in versions after v0.1.1, tested with vanilla BDS 1.26.70 and 1.26.71. [Needs two settings](#vanilla-bds-12670-and-newer) |
| 1.26.60 to 1.26.66 | 2225 | Works, tested with vanilla BDS 1.26.60 |
| 1.26.50 to 1.26.52 | 2193 | Works, tested with vanilla BDS 1.26.51 |
| 1.26.45 | 2169 | Works |
| 1.26.40 to 1.26.44 | 2168 | Works, tested the most, with Endstone 1.26.44 |

**Proxy:** Endlink 0.9.0 or newer, with plugin API 2. Java 17 or newer to run it.

The [support matrix](docs/SUPPORT_MATRIX.md) has the details for each version.

## Install

1. Download `EndlinkJava.jar` from the [releases](https://github.com/luibara2/endlinkjava/releases), put it in Endlink's
   `plugins` folder and start the proxy once.
2. Edit `plugins/EndlinkJava/config.properties`. Set `resource-pack-url` to an address your players can reach, for example
   `http://play.example.com:25566`.
3. Open TCP ports 25565 (game) and 25566 (resource pack), then restart the proxy.

Players then add your address in Java Edition as usual. They get a small resource pack when they join. It has no pictures; it
lets Java show messages with more than one line.

## Settings

All settings are in `plugins/EndlinkJava/config.properties`, each with an explanation. The ones you are most likely to change:

| Setting | Default | What it does |
| --- | --- | --- |
| `listener-port` | `25565` | Port Java players join on |
| `max-java-players` | `80` | Most Java players at once. **Start with 10 to 20**, see the [player limits](docs/KNOWN-ISSUES.md#player-limits) |
| `status-description` | | Text in the server list. A 64x64 `server-icon.png` in the same folder is the picture |
| `resource-pack-url` | | Address players download the resource pack from |
| `resource-pack-required` | `true` | Whether a player who refuses the pack can still play |
| `allowlist-enabled` | `false` | Only lets in the accounts in `allowlist.txt`, one name per line |
| `view-distance` | `8` | Most chunks a Java player sees, 2 to 16. More needs more memory |
| `mineskin-api-key` | | Your own MineSkin key, to show Bedrock players' current skins |

**Accounts.** Every Java account is checked with Mojang. There is no offline mode.

**Names.** Java players appear on the Bedrock servers with `_` in front of their name, so they cannot be mistaken for a Bedrock
player with the same name.

**Text.** Some servers send messages as Bedrock translation keys that Java does not know. Copy
`resource_packs/vanilla/texts/en_US.lang` from a Bedrock Dedicated Server to `plugins/EndlinkJava/lang/en_US.lang` to show them
as text. The file is Mojang's and is not part of this project.

### Vanilla BDS 1.26.70 and newer

These servers answer only over NetherNet, even with `transport=raknet`, so Endlink has to be told to use it. In Endlink's config:

```properties
backend.<name>.transport=nethernet
```

Then give the server a range of UDP ports in its `server.properties`, with at least one port per player:

```properties
server-udp-ports=19700-19799
```

Without the range every connection shares one port, and the server drops a player as soon as another one joins through the same
proxy. This is the same for Bedrock and Java players. Keep the ports closed to everyone but the proxy.

## Custom blocks, items and entities

Java cannot read Bedrock packs. The converter in `tools` turns a Bedrock resource pack into a Java one, plus the mapping file
EndlinkJava needs. Put the results in `plugins/EndlinkJava/packs` and `plugins/EndlinkJava/mappings`. See
[Bedrock to Java](tools/BEDROCK-TO-JAVA.md). Without this, custom content is drawn as a placeholder.

## Problems and questions

- **Bugs:** use the [bug report form](https://github.com/luibara2/endlinkjava/issues/new/choose). If Bedrock players have the
  same problem, report it to [Endlink](https://github.com/luibara2/endlink/issues) instead.
- **Questions:** ask in the [discussions](https://github.com/luibara2/endlinkjava/discussions).
- **Security problems:** report them privately, as described in [SECURITY.md](SECURITY.md).

What changed in each version is in the [changelog](CHANGELOG.md).

## Building

You need JDK 21.

```sh
./gradlew check assemble
```

The plugin is written to `dist/EndlinkJava.jar`. It contains no Endlink, Cloudburst or Netty classes.

The build compiles against the newest [Endlink release](https://github.com/luibara2/endlink/releases), which it downloads.
If `../endlink/dist/Endlink.jar` exists, it uses that one. To name another jar, add `-PendlinkJar=path/to/Endlink.jar`.

For developers: [architecture](docs/ARCHITECTURE.md), [Java protocol 776](docs/protocol/JAVA_776_MVP_SPEC.md),
[release gates](docs/RELEASE_GATES.md), [provenance policy](docs/PROVENANCE_POLICY.md) and
[source records](provenance/README.md).

## Related

| Project | What it is |
| --- | --- |
| [Endlink](https://github.com/luibara2/endlink) | The Bedrock proxy this addon runs in |
| [EndlinkGuard](https://github.com/luibara2/endlinkguard) | Lets backends refuse players who did not come through the proxy |

## Licence

EndlinkJava is licensed under the **Apache License 2.0**, see [LICENSE](LICENSE). Copyright 2026 luibara2.

**It is not part of the Via family.** It does not package, load, link, or derive implementation code or mapping data from
ViaProxy, ViaVersion, ViaBackwards, ViaRewind, ViaLegacy, or ViaBedrock. The earlier GPL project `viaendlink` is a separate
code base that this one does not use, and is archived.

EndlinkJava is not an official Minecraft product and is not approved by or associated with Mojang or Microsoft.
