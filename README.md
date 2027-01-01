# EndlinkJava

[![Build](https://github.com/luibara2/endlinkjava/actions/workflows/build.yml/badge.svg)](https://github.com/luibara2/endlinkjava/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/luibara2/endlinkjava?include_prereleases&sort=semver)](https://github.com/luibara2/endlinkjava/releases)
[![Licence](https://img.shields.io/badge/licence-Apache--2.0-blue)](LICENSE)
[![Minecraft Java](https://img.shields.io/badge/Minecraft%20Java-26.2%20to%2026.4.1-brightgreen)](#versions)
[![Endlink](https://img.shields.io/badge/Endlink-0.9.0%2B-brightgreen)](https://github.com/luibara2/endlink/releases)

**Let Minecraft Java Edition players join your Bedrock server. Like Geyser, but in reverse.**

![A Java player and a Bedrock player chat, build and share a chest on one Bedrock server](docs/images/java-and-bedrock.webp)

*Java Edition 26.2 on the left and Bedrock 1.26.71 on the right, on the same vanilla Bedrock Dedicated Server.*

EndlinkJava is an addon for the [Endlink](https://github.com/luibara2/endlink) proxy. It adds crossplay to a Bedrock Dedicated
Server (BDS), Endstone or another Bedrock server behind the proxy: Java and Bedrock players share the same worlds. It is one jar
for the proxy. The Bedrock servers need no plugin or mod for it, and Java players need no mod.

**Who it is for:** people who run their own Bedrock server. It cannot be used to join Realms or other people's servers.

**New here?** Follow the guide: [How to let Java players join a Bedrock Dedicated Server](docs/JAVA-PLAYERS-ON-BEDROCK-SERVER.md).
The website is [luibara2.github.io/endlinkjava](https://luibara2.github.io/endlinkjava/).

> ### Status: beta
>
> Java players can join, build, fight, trade, chat and move between servers. Some things still look different from Bedrock or
> are missing, so read the [known issues](docs/KNOWN-ISSUES.md) and try it with a few players first.

**Contents:** [What works](#what-works) · [Versions](#versions) · [Install](#install) · [Settings](#settings) ·
[Custom content](#custom-blocks-items-and-entities) · [FAQ](#faq) · [Problems](#problems-and-questions) ·
[Building](#building) · [Related](#related) · [Licence](#licence)

## What works

| | |
| --- | --- |
| **World** | Terrain, light, water, weather, block entities, particles, sounds, the Nether and the End |
| **Items** | Inventory, crafting with the recipe book, chests and other containers, enchanting, anvils, brewing, villager trading, maps, books |
| **Entities** | Mobs, players, equipment, vehicles, leads, item frames, armour stands, Bedrock skins (not persona skins) |
| **Server features** | Chat, commands, forms, NPC dialogs, scoreboards, boss bars, titles, kick and ban messages |
| **Proxy** | Switching between backends without reconnecting |
| **Custom content** | Blocks, items and entities from Bedrock packs, after converting the pack |

The [gameplay checks](docs/GAMEPLAY-CHECKS.md) list what was tried on a vanilla BDS with a Java
and a Bedrock player together, and what failed.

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
| 1.26.70 to 1.26.71 | 2259 | Works from v0.2.0, tested with vanilla BDS 1.26.70 and 1.26.71. [Needs three settings](#vanilla-bds-12670-and-newer) |
| 1.26.60 to 1.26.66 | 2225 | Works, tested with vanilla BDS 1.26.60 |
| 1.26.50 to 1.26.52 | 2193 | Works, tested with vanilla BDS 1.26.51 |
| 1.26.45 | 2169 | Works |
| 1.26.40 to 1.26.44 | 2168 | Works, tested the most, with Endstone 1.26.44 |

**Proxy:** Endlink 0.9.0 or newer, with plugin API 2. Java 17 or newer to run it.

The [support matrix](docs/SUPPORT_MATRIX.md) has the details for each version.

## Install

This is for a proxy that already runs. To start from nothing, use the
[setup guide](docs/JAVA-PLAYERS-ON-BEDROCK-SERVER.md).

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
| `max-java-players` | `80` | Most Java players at once, 1 to 99. The server list shows everybody on the proxy and Endlink's `maxPlayers`, and nobody joins once that is reached. Set both to the same number for one shared limit. On a small VPS, start with 10 to 20. With more memory, raise it and watch heap use. See [performance](docs/KNOWN-ISSUES.md#performance) |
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

These servers answer only over NetherNet, even with `transport=raknet`, so Endlink has to be told to use it. They also do not tell
the proxy their version, and Java players are refused without it. In Endlink's config:

```properties
backend.<name>.transport=nethernet
backend.<name>.protocol=1.26.70
```

Use `1.26.70` for 1.26.71 too.

Then give the server a range of UDP ports in its `server.properties`, with at least one port per player:

```properties
server-udp-ports=19700-19799
```

Without the range every connection shares one port, and the server drops a player as soon as another one joins through the same
proxy. This is the same for Bedrock and Java players. Keep the ports closed to everyone but the proxy. If the server runs on the
same machine as the proxy, `server-ip=127.0.0.1` in `server.properties` does that.

## Custom blocks, items and entities

Java cannot read Bedrock packs. The converter in `tools` turns a Bedrock resource pack into a Java one, plus the mapping file
EndlinkJava needs. Put the results in `plugins/EndlinkJava/packs` and `plugins/EndlinkJava/mappings`. See
[Bedrock to Java](tools/BEDROCK-TO-JAVA.md). Without this, custom content is drawn as a placeholder.

## FAQ

**Can Java players join a Bedrock server?**
Not by themselves: the two editions speak different protocols. With Endlink and EndlinkJava in front of your Bedrock server they
can, with a normal Java Edition 26.2 to 26.4.1 client. The [setup guide](docs/JAVA-PLAYERS-ON-BEDROCK-SERVER.md) shows how.

**Is it a reverse Geyser?**
Yes, in what it does. [Geyser](https://geysermc.org) lets Bedrock players join Java servers. EndlinkJava goes the other way: it lets Java players join
Bedrock servers. It is a separate project with its own code.

**How is it different from ViaBedrock?**
[ViaBedrock](https://github.com/ViaVersionAddons/ViaBedrock) also connects Java clients to Bedrock servers, through ViaProxy or as
a client mod. EndlinkJava is an addon for a server network's own proxy, so Java and Bedrock players use the same proxy and can
both switch between its servers. The two projects share no code.

**Does it work on any server or Realm?**
No. You need to run the Bedrock server yourself, because it has to sit behind your own Endlink proxy with `online-mode=false`.
It cannot connect to Realms, featured servers or someone else's server.

**Do players need a mod or a Bedrock account?**
No. Java players use the normal game and their own Java account, which is checked with Mojang. They accept one small resource pack.

**How many players does it handle?**
It depends on the machine the proxy runs on: its CPU and memory, and also the view distance and the world. `max-java-players` can
be set from 1 to 99. The [performance](docs/KNOWN-ISSUES.md#performance) section has the results of a low-end test.

**Does the Bedrock server need `online-mode=false`?**
Yes. Endlink checks every player first and then logs them in to the server itself, which a server in online mode refuses. A
server in offline mode lets in anyone who can reach it, under any name, so **block its ports for everyone but the proxy**. The
guide shows [how to firewall it](docs/JAVA-PLAYERS-ON-BEDROCK-SERVER.md#5-close-the-bedrock-server-to-everyone-but-the-proxy).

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
Not affiliated with GeyserMC.
