# Changelog

## v0.1.1

**A fix for the view distance.**

### Fixed
- A Java player could keep the wrong view distance when the backend set it at the moment they joined.

## v0.1.0

**First beta. Java Edition players can join the Bedrock servers behind an Endlink proxy.**

### What works
- Java 26.2, 26.3, 26.4 and 26.4.1, on Bedrock backends 1.26.40 to 1.26.52. Backends 1.26.60 to 1.26.66 are reached too, but are less
  tested.
- World, light, blocks, entities, inventory, crafting, containers, villager trading, signs, books, maps and vehicles.
- Chat, commands, forms, NPC dialogs, scoreboards, boss bars, titles, sounds and particles.
- Switching between backends without leaving the proxy.
- Custom blocks, items and entities, with a tool that converts a Bedrock resource pack.
- Accounts are always checked with Mojang. An allowlist can limit who may join.

### Requirements
- Endlink 0.9.0 or newer
- Java 17 or newer
- TCP ports 25565 (game) and 25566 (resource pack)

### Before you use it
- Set `max-java-players` to 10 to 20 at first. The default of 80 is more than the proxy handled in tests on a large world.
- Read the [known issues](https://github.com/luibara2/endlinkjava/blob/main/docs/KNOWN-ISSUES.md).
