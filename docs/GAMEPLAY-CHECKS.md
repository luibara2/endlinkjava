# Gameplay checks on vanilla BDS

What was tried in the game with the released files, and what happened. This is a list of checks, not a promise: EndlinkJava is a
beta, and the [support matrix](SUPPORT_MATRIX.md) stays the place that says which versions work.

**Date:** 2026-12-28, mobs and cushions 2027-01-01

| Part | Version |
| --- | --- |
| Server | Vanilla Bedrock Dedicated Server 1.26.71 on Windows, no plugins |
| Proxy | [Endlink 0.9.0](https://github.com/luibara2/endlink/releases/tag/v0.9.0) |
| Addon | [EndlinkJava 0.2.0](https://github.com/luibara2/endlinkjava/releases/tag/v0.2.0), enchanting and new double chests with [0.2.1](https://github.com/luibara2/endlinkjava/releases/tag/v0.2.1) |
| Java player | Minecraft Java Edition 26.2 |
| Bedrock player | Minecraft Bedrock Edition 1.26.71 for Windows |

Both were the real games, on the server together, and scripts played them through our own test tools inside the games. Players need
no such tools. The setup is the one from the [setup guide](JAVA-PLAYERS-ON-BEDROCK-SERVER.md).

![A Java player and a Bedrock player chat, build and share a chest on one Bedrock server](images/java-and-bedrock.webp)

## Worked

| Check | How it was checked |
| --- | --- |
| Chat in both directions | Both players saw both messages |
| Building together | Both placed blocks and saw each other's blocks |
| Sharing a double chest | Java put in diamonds, gold and bread. Bedrock took the diamonds and gold while Java had the chest open, and the server confirmed Bedrock had the diamonds |
| Placing a double chest | Placed by Java or Bedrock it looks like one large chest right away. With one half gone the other looks single again |
| Enchanting | Java enchanted a sword with each of the three offers, a book, and a pickaxe in creative. Levels and lapis went down by the right amount, and the items still had their enchantments when the Bedrock player picked them up. Tried on BDS 1.26.44, 1.26.60, 1.26.70 and 1.26.71, and with Java 26.2 and 26.3 |
| Crafting | Java crafted planks, and the server confirmed them |
| Villager trading | Java picked an offer and took the result, with a normal click and with shift-click |
| Brewing | Java brewed an Awkward Potion from a water bottle, and the server confirmed it |
| Fighting mobs | Java killed a zombie with a sword |
| Fighting players | Java killed the Bedrock player. Hits from the Bedrock player took health from Java |
| Water, lava and ladders | With the build after 0.2.1. Java and Bedrock did the same swims, jumps and climbs side by side on BDS 1.26.44 and 1.26.71, with Java 26.2 and 26.3. The server never had to move the Java player visibly |
| Mobs | With 0.3.0 on BDS 1.26.71 and Java 26.2 to 26.4.1. Colours and kinds of most mobs, the guardian's beam, sulfur cubes with a block inside, endermen carrying a block, thrown potions, a tipped arrow's trail, a polar bear standing up, armour trims and the wither's boss bar were looked at in the game. The dances, the sniffer's poses and the golem's flower were seen with states set by a test addon, because the server did not show them by itself |
| Cushions | With 0.3.0 on Java 26.2 to 26.4.1. Placed in their colour and sat on. Standing up 15 times in a row left the player on the ground every time. Breaking was checked with 26.2 and 26.3 |
| Boat and horse | Java got in and on by clicking them. With 0.3.0 leaving a boat puts the player on top of it, and leaving a minecart puts them on the ground. Steering was not checked |
| Nether, End and Overworld | Java was moved there with a command, and the world loaded. Portals were not checked |
| Switching servers | Java moved between BDS 1.26.44, 1.26.60 and 1.26.71 with `/server`, without reconnecting |

## Not checked here

The other checks with Java 26.3 to 26.4.1, consoles and phones, more than two players, long sessions, redstone, and servers with add-ons.
