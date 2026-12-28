# Let Java players join your Bedrock server

EndlinkJava is a free proxy addon that lets Minecraft Java Edition players onto a Bedrock Dedicated Server. It works like Geyser in reverse. Java and Bedrock players share the same world, and nobody needs a client mod.
{: .lead }

[Set it up](../../docs/JAVA-PLAYERS-ON-BEDROCK-SERVER.md) [Download](https://github.com/luibara2/endlinkjava/releases) [What works](../../docs/GAMEPLAY-CHECKS.md)
{: .actions }

![A Java player and a Bedrock player chat, build and share a chest on one Bedrock server](../../docs/images/java-and-bedrock.webp)

Java Edition 26.2 on the left, Bedrock Edition 1.26.71 on the right. Both are on the same vanilla Bedrock Dedicated Server.
{: .caption }

## It is a beta

Java players can join, build, fight, trade, chat and move between servers. Some things look different from Bedrock or are missing, and enchanting tables only work from the next release on. Read the [known issues](../../docs/KNOWN-ISSUES.md) and try it with a few players first.

## How it works

1. You run a Bedrock server: vanilla BDS, Endstone or another Bedrock server.
2. You put the [Endlink](https://luibara2.github.io/endlink/) proxy in front of it. Endlink is a proxy for Bedrock servers, like Velocity is for Java.
3. You add `EndlinkJava.jar` to the proxy. It takes Java players on their usual port and translates between the two editions.

The Bedrock server needs no plugin for this. Every Java account is checked with Mojang.

## Who it is for

It is for people who run their own Bedrock server. It cannot connect to Realms, featured servers or a server that someone else runs.

## What you need

- A Bedrock server from 1.26.40 to 1.26.71.
- Java 17 or newer for the proxy.
- Java Edition players on 26.2 to 26.4.1.

How many players it handles depends on the machine the proxy runs on, the view distance and the world. The [performance notes](../../docs/KNOWN-ISSUES.md#performance) have the results of a low-end test.

## Is your server Java instead?

Then you want [Geyser](https://geysermc.org), which lets Bedrock players join Java servers. See [how the projects differ](reverse-geyser.md).
