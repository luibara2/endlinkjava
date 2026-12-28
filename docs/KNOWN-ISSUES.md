# Known issues

EndlinkJava is a beta. What a Java player does not get yet:

- Keyframed entity animations and animations the server starts. Animations written as a formula over time do play.
- Bedrock persona skins. They show as a default skin unless GeyserMC has a rendered copy.
- Blocks newer than Java 26.2. They are drawn as a close relative, also for 26.3 and 26.4 clients. A red
  concrete slab, for example, looks like a red nether brick slab.
- Containers a 1.26.70 server opens without a block (virtual containers), and screens its scripts build from a data store.
- Education blocks. Some are drawn as an ordinary relative, the rest as air.
- Camera shake, camera paths, fog and hiding parts of the HUD. Java has no packet for them.
- Lectern pages turned by another player, and emotes.

Only Java 26.2, 26.3, 26.4 and 26.4.1 can join. Older clients are refused with a message.

## Fixed after 0.2.0

These are still in the 0.2.0 download. The fix is in the code and comes with the next release.

- Enchanting at an enchanting table. The offers show, but a vanilla BDS refuses the choice.
- The joined look of a double chest that was just placed. It looks like two single chests until the area loads again, but opens as
  one large chest.

## Performance

How many Java players a proxy holds depends on the machine it runs on: its CPU and memory, and also the view distance and the world.
The tests below are not a limit. `max-java-players` can be set from 1 to 99.

A low-end test, measured on a desktop with the proxy held to three cores and a 1600 MB heap, on a large real world:

- 10 players joining within two seconds: no drops, about 20 MB of memory a player once settled.
- 20 players joining within two seconds: 2 dropped, with the heap close to full while the map loads.

The default is `max-java-players=80`. On a small VPS, start with 10 to 20. With more memory, raise it and watch heap use.
