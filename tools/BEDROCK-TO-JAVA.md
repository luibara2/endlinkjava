# Turning a Bedrock resource pack into a Java one

`GenerateJavaPackFromBedrock.java` takes a Bedrock server's own resource pack - and, if you have it,
the behaviour pack beside it - and writes a Java resource pack that draws the same content. It is a
general-purpose converter: nothing in it knows any server, and every identifier, geometry, texture
and state in the output came out of the packs named on the command line.

It also writes the EndlinkJava mapping that points a proxy at what it made, but that part is optional.
Leave `--mapping-output` off and you get a plain Java pack.

```sh
java tools/GenerateJavaPackFromBedrock.java \
    --resource-pack   path/to/bedrock/resource_pack \
    --behaviour-pack  path/to/bedrock/behavior_pack \
    --client-jar      ~/.minecraft/versions/26.2/26.2.jar \
    --blocks-report   generated/reports/blocks.json \
    --reserved-states endlink-plugin/src/main/resources/org/endstone/endlinkjava/plugin/bedrock-2168-blocks.txt \
    --namespace       yourserver \
    --pack-output     yourserver-java.zip \
    --mapping-output  yourserver.properties
```

`--resource-pack` and `--behaviour-pack` may each be given more than once. `blocks.json` is what the
official server jar's own data generator writes:

```sh
java -DbundlerMainClass=net.minecraft.data.Main -jar server.jar --reports --output out
```

## What crosses, and what a Java client actually does with it

| Bedrock | Java |
| --- | --- |
| a block's geometry and its material | a block model, and a texture beside it |
| a permutation's rotation | the `y` in a blockstate variant, turned the other way |
| a permutation's translation | baked into the model, because a variant cannot carry one |
| each of the block's states | one Java block state whose model this replaced |
| a client entity's geometry and texture | an item model, and the item that names it |

### Blocks: which Java state each one is hung on

A Java client draws a block state the way its pack says to, so a backend's block is drawn by taking a
Java block state the world does not otherwise use and giving it a new model. Three rules decide which
states may be taken, and each of them is about the game rather than about any world:

- **It must not occlude.** A Java client hides the face of a block that touches an opaque neighbour,
  so a full cube standing in for a flowerpot deletes the top face of the floor under every pot. A
  plaza full of decoration becomes a plaza full of holes.
- **Vanilla must write it as `variants`, not `multipart`.** Only the taken states are replaced and
  the rest have to keep the appearance they had, which cannot be done for a file that composes
  several models per state.
- **It must have no block entity and no particles of its own**, either of which the client draws on
  top of the model whatever the pack says.

`--reserved-states` is the second half of it: a Bedrock-to-Java block mapping, read only for which
Java states it can produce, so a real oak door somewhere in the world is never drawn as a barrel.
Every state it names is struck off the pool. Without the flag nothing is reserved, which is only safe
for a world you know holds no vanilla blocks at all.

When the spare states run out, `--host-all` takes a block's whole state list and replaces its
blockstate file outright. That is a claim about one particular world - that it holds none of that
block - rather than a fact about the game, so it is used last and the defaults are the woods and
metals a lobby is least likely to be built out of.

### Entities: a model, not an entity

Java has no way to add an entity and a resource pack cannot add one either. What a pack *can* do is
give an item any model at all, and Java's item display is an entity whose whole appearance is one
item. So a client entity crosses as a model in the pack, an item that names it, and two mapping
lines. Which of the backend's entities you actually want drawn that way is yours to choose; the
mapping is a text file.

**An entity whose render controller hides parts is refused rather than guessed at.** Those geometries
are kitbashes - one rig carrying every variant the server has, with a controller picking which bones
show from a property the entity is given at run time - and converting one wholesale draws a villager
holding a hoe, a pitchfork, a hammer, a sword and an axe at once. The refusal is named in the notes
along with the identifier, so you can see exactly which ones need doing by hand.

**An entity whose geometry has no cubes is not refused: it has no body, and says so.** Bedrock draws
one as its name tag and nothing else, so it is mapped `text` - Java's text display, which draws the
name with nothing under it, and nothing at all when there is none. One whose behaviour pack answers
a tap (`minecraft:interact`) is a click target instead, and is mapped `hidden` with an
`entity-hitbox` line of the size its `minecraft:custom_hit_test` declares, or its collision box
where it has none; the proxy draws that as an invisible box a player can click and nothing else.
Both come straight out of the packs - the geometry and the behaviour components - rather than out of
what an entity is called.

**A rig whose render controller shows bones by a property value is split, not refused.** A
kitbash rig names each variant's bones in `part_visibility` as `q.property('P') == N` (or an enum
compared by name, which becomes the index the behaviour pack declares for it). A geometry chosen
by an expression, arithmetic in a condition, or two controllers each hiding bones is still
refused.

**A rig that animates, or shows bones by property, is cut into limbs.** A display is one rigid
model and a posed NPC is not rigid, so every bone at the top, every bone an animation moves and
every bone the geometry itself turns starts a limb, and each limb is a model of its own per part
condition, with its turn taken out of the cubes. The mapping names the rig and its limb tree:

```
entity-rig.<id> = <rig>
entity-model.<id> = <model of the body's limb>      entity-model-bone.<id> = <limb>
entity-part.<id>[P=N@<limb>] = <model> <limb>       drawn while P is N
entity-part.<id>[@<limb>] = <model> <limb>          always drawn
rig-bone.<rig>.<limb> = <parent limb, or -> px py pz rx ry rz
rig-rotation.<rig>.<limb> = e1 ,, e2 ,, e3          likewise rig-position and rig-size
```

Each limb's expressions are every animation in the `animate` list that moves it, turns and moves
summed and sizes multiplied, each kept under its own condition, enum names turned into indices.
The proxy composes each limb's transform down the tree with `BedrockMolang` against the entity's
real values and stands every model where its limb has been carried. Time is zero, so an idle or a
swing is at rest, while a pose, a held tool's grip and a child's sizes are drawn. Bedrock turns
clockwise about x and y and anticlockwise about z in its own frame; the display's frame mirrors z,
so all three are plain right-handed turns there, applied x, then y, then z - checked against a
Bedrock client on the hub's tilted captions, which turn by the same rule.

**A line of glyph text becomes Java text.** When every render controller of an entity picks its
geometry as `Array.g[math.mod(q.property('slot'), M)]`, the entity is a row of characters: the
slots, `M`, and the colour index `floor(value / M)` come out of the controllers, the palette is
sampled from each colour's texture, and what each glyph index means is printable ASCII from one
plus any `SYMBOLS` table in the behaviour pack's scripts. The mapping gets `entity-text*` lines,
and a flip bit and a tilt read off the entity's own animation.

An older mapping's `entity-pivot`, `entity-rotation`, `entity-position` and `entity-size` lines,
which carried a single root bone's animation, are still read, by the same rule; the converter no
longer writes them, since a rig's root is a limb like any other.

**Entity models are written mirrored in x** - where each cube stands, and the sense of its
rotation, but not its face textures - because Java draws a display through a half turn that
lands a point at (-x, y, -z) where both editions draw an entity at (x, y, -z).

`--geometry` adds a `.geo.json` that no pack carries. A client entity often names one of the game's
own rigs, `geometry.humanoid.custom` above all, and the file naming it is not in the pack. Give it
more than once for more than one rig. Mojang's `bedrock-samples` carries `geometry.humanoid.custom`
as a file of its own, but `geometry.humanoid.customSlim` - the slim-armed rig - only inside the
legacy `models/mobs.json`, which is the pre-1.12 shape this does not read; rewrapping that one entry
as a `minecraft:geometry` list is enough. Without it, every client entity on the slim rig is refused.

## Items, worn armour, plain cubes and glyphs

- A behaviour-pack block without a geometry is a full cube, and also gets an item that looks like it and carries its display name. If all its faces name one Java block (or `--cube-block <texture>=minecraft:<block>` says so), it is that block. Otherwise it is a model on a display inside a barrier. `destructible_by_mining` becomes `block-seconds.<id>`, and the plugin finishes the dig after that time whatever the Java client thinks the block is.
- Items come from both packs' `items/` and `item_texture.json`: a Java base item, an item model, a name from `en_US.lang` and a glint.
- Armour attachables become Java equipment assets and `item-equipment.<id>` lines; a head attachable with its own geometry becomes a 3D item model that a Java player can put on.
- `font/glyph_XX.png` pages become a bitmap font. Each page is cropped to the area its glyphs use.

The SkyGen pack (`<in>` holds the six unpacked resource packs):

```
java tools/GenerateJavaPackFromBedrock.java \
  --resource-pack <in>/RP_SkyGen_S5_addon --resource-pack <in>/casino --resource-pack <in>/crown_rp \
  --resource-pack <in>/generators_rp --resource-pack <in>/rank_rp --resource-pack <in>/winter_rp \
  --behaviour-pack path/to/behavior_pack \
  --behaviour-pack "path/to/behavior_pack SkyGen S4 addon" \
  --behaviour-pack path/to/behavior_pack \
  --client-jar <26.2 client jar> --blocks-report <blocks.json of the 26.2 server report> \
  --reserved-states endlink-plugin/src/main/resources/org/endstone/endlinkjava/plugin/bedrock-2168-blocks.txt \
  --namespace skygen --pack-description "luibara2 SkyGen" \
  --cube-block magma=minecraft:magma_block --cube-block wood=minecraft:oak_wood \
  --texture-alias book_normal=minecraft:item/book --texture-alias icon_lock=minecraft:item/spyglass \
  --pack-output 20-skygen.zip --mapping-output skygen.properties
```

## The three things this had to work out rather than carry across

**Which way each edition turns.** A Bedrock pack that answers `cardinal_direction == 'west'` with 90
degrees is answered here with 270, which is what vanilla Java's own furnace and ladder blockstates
use for west.

**Where a face's texture is.** Bedrock's box UV names no faces: it gives one corner and unwraps the
cube around it. The layout was settled from the packs themselves - a humanoid geometry in them is the
vanilla player rig, head at (0,0) and right arm at x = -5 with its texture at (40,16) - so the strip
is west, north, east, south, with up then down above it. Java's own rule is that a texture appears
unmirrored when its face is looked at from outside, and reading the unwrap around the box gives the
opposite sense, so every side face is emitted with its u reversed and the two square patches with
their v reversed. `SIDE_U_REVERSED` and `UP_DOWN_V_REVERSED` are those two decisions and nothing else
depends on them.

**How big a model may be.** Java refuses an element more than sixteen units outside the block, and a
backend's entity is very often taller than that. The model is divided down until it fits and the
divisor is written into the mapping as the scale that grows it back.

## Looking at what came out

```sh
python tools/render_block_model.py <vanilla-texture-dir> <unpacked-pack> [@yaw,pitch] name...
```

Draws a model to `render.png`. A bare name is a block model; `entity/<name>` is an entity one. This
is how the shapes, the atlas patches, the rotation and the up-and-down of every face were checked
without a client, and it is the fastest way to see that a converted model is inside out, mirrored,
or reading its texture from the wrong part of an atlas.

## What it does not do

- **Animations.** Bedrock animates an entity through its bones; a Java item model has no bones. What
  crosses is the rest pose.
- **Bone rotations Java will not take.** A Java element rotates about one axis, by one of five
  angles. Anything else is dropped and the cube stands unrotated, which is noted.
- **Render controllers, entity properties, molang.** See the refusal above.
- **Anything about who owns the art.** Re-serving a server's own pack to a different client is
  redistributing someone's work. This converts a pack you already have the right to serve; whether
  you have that right is not a question a program can answer.
