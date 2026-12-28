# Gameplay checks on vanilla BDS

What was tried in the game with the released files, and what happened. This is a list of checks, not a promise: EndlinkJava is a
beta, and the [support matrix](SUPPORT_MATRIX.md) stays the place that says which versions work.

**Date:** 2026-12-28

| Part | Version |
| --- | --- |
| Server | Vanilla Bedrock Dedicated Server 1.26.71 on Windows, no plugins |
| Proxy | [Endlink 0.9.0](https://github.com/luibara2/endlink/releases/tag/v0.9.0) |
| Addon | [EndlinkJava 0.2.0](https://github.com/luibara2/endlinkjava/releases/tag/v0.2.0) |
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
| Crafting | Java crafted planks, and the server confirmed them |
| Villager trading | Java picked an offer and took the result, with a normal click and with shift-click |
| Brewing | Java brewed an Awkward Potion from a water bottle, and the server confirmed it |
| Fighting mobs | Java killed a zombie with a sword |
| Fighting players | Java killed the Bedrock player. Hits from the Bedrock player took health from Java |
| Boat and horse | Java got in and on by clicking them. Steering was not checked |
| Nether, End and Overworld | Java was moved there with a command, and the world loaded. Portals were not checked |
| Switching servers | Java moved between BDS 1.26.44, 1.26.60 and 1.26.71 with `/server`, without reconnecting |

## Did not work

| Check | What happened |
| --- | --- |
| Enchanting at a table | The three offers show, but the server refuses the choice and nothing is enchanted. The same on BDS 1.26.44, 1.26.60 and 1.26.71 |
| Look of a new double chest | It looks like two single chests to Java until the area loads again. It opens as one large chest |

Both are fixed in the code after 0.2.0 and come with the next release. The fixed build was tried on vanilla BDS 1.26.44, 1.26.60,
1.26.70 and 1.26.71:

| Check | What happened |
| --- | --- |
| Enchanting a sword, all three offers | It took 1, 2 or 3 levels and as much lapis. Handed to the Bedrock player, the sword still had its enchantments |
| Enchanting a book | It became an enchanted book, and the rest of the stack stayed |
| Enchanting in creative | A pickaxe was enchanted and nothing was taken |
| New double chest | Placed by Java it looks like one chest right away. With one half gone the other looks single again |

## Not checked here

Java 26.3 to 26.4.1, consoles and phones, more than two players, long sessions, redstone, and servers with add-ons.
