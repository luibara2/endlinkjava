# Changelog

## v0.3.0

**Mobs have their real colours, moving matches the server, and beds, fishing and boats work.**

### Added
- Web addresses in chat and in menus open when a Java player clicks them.
- The Java server list shows the same player count and limit as the Bedrock one: everybody on the proxy, and Endlink's `maxPlayers`.

### Fixed
- The colours and kinds of mobs. Every sheep was white, every shulker purple, every horse white and every villager without a job, and the same went for cats, dogs and their collars, parrots, rabbits, axolotls, foxes, frogs, llamas, pandas, tropical fish, cows, pigs, chickens, mooshrooms, zombie villagers and copper golems.
- What mobs show about themselves: sheared sheep, bogged and snow golems, charged and swelling creepers, angry wolves and bees, pollen, sitting pets, horns, puffed pufferfish, rolled up armadillos, cold striders, chests on donkeys and llamas, blocks carried by endermen, shulkers opening, and the size of slimes and magma cubes.
- Falling sand, gravel, concrete powder and anvils were invisible while they fell.
- Dyed leather armour, armour trims, tipped arrows and thrown potions had no colour.
- Cushions were armour stands. They now have their colour, and players can sit on them and break them. Java 26.2, which has no cushions, shows a flat block of wool. In the hand and in menus, cushions and other items newer than 26.2 were sheets of paper.
- What mobs do: piglins and allays dance, guardians aim their beam, pillagers load their crossbow, illagers and evokers raise their arms, polar bears stand up, and sniffers sniff and dig.
- The block a sulfur cube swallowed, the one an enderman carries and the flower on a copper golem were missing.
- Poplar boats were oak boats. Java 26.2, which has no poplar, shows birch.
- The wither's boss bar showed `entity.wither.name`, started again every second and stayed on the screen after the wither was gone.
- Standing up from a cushion, or leaving a boat or a minecart on land, left the player one block deep in the ground. After a boat the server even had them deeper, and they suffocated there.
- Cats, rabbits, pufferfish, tropical fish and many baby animals were drawn in the wrong size.
- Launch plates in front of a wall. Where the server's player hit the wall and the Java player flew past it, they were only put back after the flight, about ten blocks later. Now they are put back at once.
- Ladders and vines while moving sideways. The server climbed almost twice as fast as the Java player and pulled them up by three blocks every two seconds.
- Climbing a block. The speed a player gets back after a corner could push them off the block they were jumping onto, and being a block lower than the server was noticed late.
- Standing still for good after changing servers. A server that holds its players in place, such as a waiting room, left the Java player unable to walk or jump on the next one until they rejoined.
- Beds. A Java player who sleeps lies in the bed, sees the sleep screen and can leave it. Before, they stood beside the bed while the server had them asleep in it.
- Eating and drinking with the button held. The client chewed the first bite forever, because it was never told that the server had finished it.
- Launch plates at an edge. On a slow connection the player had already walked off the edge when the throw reached them, so they kept speed that the server had lost to the ground, flew about nine blocks too far and were pulled back.
- Being hit while running. A hit was treated like a launch plate, so nothing was evened out until the player landed and stood still, and they were pulled back up to four blocks. Only real launches wait that long now.
- Swimming. The server could have a swimmer up to two blocks higher or lower for as long as they floated, because only the height of a player on the ground was evened out.
- Brushing a wall in a sprint. The Java client stops sprinting there and the server did not, because it ignores the end of a sprint while forward is held, so every jump afterwards was corrected.
- Boats, empty buckets, glass bottles and lily pads used on water. The click was sent as one into the air and the server ignored it.
- Driving a boat. The boat's place was reported at the height of the player's eyes, so the server corrected it several times a second, and every correction pulled the boat back by the length of the ping. The server's boat is now steered after the player's, and the player's is pushed gently instead of being put back.
- Blocks and the parts of entities drawn from a resource pack. Whatever came into view before the client had loaded its packs stayed a sheet of paper until the player left.
- Jumping on with the key held, over slabs and stairs above all. The server jumps a few ticks beside the player there, and the screen shook because every difference that came from that alone was evened out and then back again.
- Small corrections while walking no longer shake the screen or carry the player into a stair or a slab: the player is pushed along instead of moved.
- A server that renews a speed effect every few seconds no longer takes the sprint away from a player who starts running at that moment.
- Mining while standing on a chest or another block lower than a full one. The player was put back to where they had started mining.
- Jumping past the corner of a block. A Java client loses its speed there where a Bedrock server does not, and fell further behind with every jump. It now gets that speed back.
- A player who was moved before they pressed their first key was walked away by the server.
- Depth Strider, Efficiency, Aqua Affinity and Swift Sneak now work for Java players. The client never learned what they do, so it swam, mined and sneaked slower than the server expected and was corrected all the time.
- Movement corrections. Small sideways differences between a Java player and the server are evened out at once in small steps that keep their speed, instead of growing until the player is pulled back by two blocks or more. Height is only evened out while both stand on the ground, so a jump is never disturbed.
- After a teleport a Java player could be thrown the same distance again.
- Mining. A Java player who walked into a block they had just mined was sometimes pulled back to where they came from, although the server had broken the block.
- A player whose resource packs could not be loaded sees the vanilla item behind every custom one, worn armour included, instead of purple and black cubes. A client that refuses required packs is always disconnected and told why.
- Fishing. The bobber and its line are visible, for your own rod and other players', the trail of a fish swimming to the bobber can be seen, and the bobber dips with a splash when it bites.
- A Java player whom the server allows neither to build nor to mine (visitors, protected areas) no longer sees blocks break and come back: the client is in adventure mode there.
- Swimming, sinking and wading in water, and moving in lava. Java players fell through any water that was there when the area loaded as if it was air, and the server pulled them back all the time.
- Ladders. The server climbed ahead of a Java player and pulled them up about every second and a half.
- A Java player who held the sprint key in shallow water before ever sprinting was pulled forward.
- Dimensions registered by an add-on (custom dimensions). Java players saw an empty world or stayed on the loading screen.
- A chest with a custom name shows that name as its window title. Before, Java players read "Large Chest" on server menus.
- The always visible name of an entity drawn as a model hangs above it. Before, it was at its feet.

## v0.2.1

**Enchanting tables work, and new double chests look right.**

### Fixed
- Enchanting at an enchanting table. A vanilla server refused every choice, because the lapis was not paid.
- A double chest that was just placed looked like two single chests until the area loaded again.

## v0.2.0

**Java players can join Bedrock 1.26.70 and 1.26.71 servers.**

### Added
- Backends on 1.26.70 and 1.26.71 (protocol 2259).
- The blocks added in 1.26.60 and 1.26.70, drawn as a close relative. The 1.26.60 ones were invisible or plain stone before.
- Items of blocks Java does not have look like that relative instead of a sheet of paper.

### Fixed
- Prismarine brick stairs were shown as paper in the inventory.

### Before you use it
- Vanilla BDS 1.26.70 and newer needs `backend.<name>.transport=nethernet` in Endlink and a `server-udp-ports` range on the server.
  See the [readme](https://github.com/luibara2/endlinkjava/blob/main/README.md#vanilla-bds-12670-and-newer).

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
