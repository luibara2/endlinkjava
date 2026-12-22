EndlinkJava content mappings
===========================

A Bedrock server can define blocks, items and entities of its own. A Java client has never heard of
any of them, so EndlinkJava draws each as a placeholder: a solid block, a piece of paper carrying the
item's own name, an armour stand carrying the entity's name tag, and floating text where the backend
had floating text. That happens with no configuration at all and is what stops the world being
empty.

This directory is how you make it look right instead of merely visible.

Put any number of .properties files here. Every one is read, in file-name order, and a later file
wins. The keys are:

    block.<bedrock identifier>            what a Java client draws where that block stands
    block.<identifier>[state=value,...]   one state of it, which beats the line above
    item.<bedrock identifier>             the Java item a stack of it is drawn as
    item-model.<bedrock identifier>       the item model your resource pack supplies for it
    entity.<bedrock identifier>           text | display | hidden | a Java entity id
    entity-model.<bedrock identifier>     the item model your pack supplies, for "display"
    entity-scale.<bedrock identifier>     how much larger than the model that is drawn
    default.block                         the placeholder for a block with no line of its own
    default.item                          the placeholder for an item with no line of its own
    default.entity                        the placeholder for an entity with no line of its own

A block value is either a Java block id this build knows the default state of, or a plain number,
which is a Java block-state id. The number is what lets you name a state - a particular facing of a
stair, a particular fence - that no name reaches.

An entity value of "text" draws Java's text display, which is what floating text is on Java.
"hidden" draws nothing, which is right for a marker the backend keeps invisible anyway. Anything
else is a Java entity id, drawn with the backend's own name tag over it.

"display" is the one that draws your entity as itself. Java has no way to add an entity, and a
resource pack cannot add one either - but a pack can give an ITEM any model at all, and Java's item
display is an entity whose whole appearance is one item. So the model goes in your pack, an
entity-model line names it, and your statue, prop or shopkeeper is drawn where the backend put it.
The item underneath is never seen.

An entity-scale line exists because Java will not take an element more than two blocks across. A
model larger than that is written divided down and grown back here; if you built the model yourself
and it already fits, leave the line out.

A screen line redraws one container for a resource pack that gives it a layout of its own. The title is
the exact name the backend gives the container, section signs included. Slots names the backend slot
drawn in each square of a nine-wide chest, row by row, with - for a square that is no slot. The name,
its colour, and a background of glyphs in a font from one of your packs are optional:

    screen.press.title = §p§r§e§s§s
    screen.press.slots = 0 - - - - - - - 1
    screen.press.name = Press
    screen.press.colour = #404040
    screen.press.font = decor:screens
    screen.press.glyphs = \ue000\ue001

Menu lines let a pack give a server's menus two-line buttons and icons. A Java button draws one line, so
the second line of a label is its tooltip unless a pack supplies two fonts, one drawing four pixels
higher and one five pixels lower than the default font, with the same letters at the same widths. An
icon is named by the picture the backend asks for, and is a glyph of the icon font followed by how far
that glyph moves the cursor. Button-width is 150 unless a line says otherwise, up to 300:

    menu.button-width = 220
    menu.font.top = decor:menu_top
    menu.font.bottom = decor:menu_bottom
    menu.font.icons = decor:menu_icons
    menu.icon.textures/ui/cancel = \ue001 17

Colours a server picked for a light panel can be swapped, in menus only, by their section sign codes:

    menu.colours = 0:7 1:9 4:c

A character the default font's own sheets do not hold needs its width in both fonts named, by its code:

    menu.glyph.27a5 = 8

A picture one of your packs adds to the default font, such as a rank badge, needs its width named so
that text of several lines (action bar, titles, name tags) stays centred. The pack has to add it to
the fonts endlinkjava:down1 to endlinkjava:down15 too, each with an ascent 9 lower than the last:

    text.glyph.e870 = 41

An action bar of several lines grows down into the hotbar. When one of your packs has the fonts
endlinkjava:up0, endlinkjava:up1 and so on, each with an ascent 9 higher than the last, name the
highest one: the last line is drawn in up0, wherever that puts it, and the others stack above it.
Java refuses an ascent above the height, so the sheets need empty space under every letter:

    text.actionbar.raised = 9

A backend whose own HUD moves the bar by a tag in the text can name the tag. It is taken out, and a
bar that had it is drawn in endlinkjava:low0, endlinkjava:low1 and so on instead, as many as above:

    text.actionbar.low-tag = <creative>

The rows of an action bar are centred, or lined up at their left. A panel behind them reaches this
many pixels past the text on both sides. It is drawn from endlinkjava:panel_up2 and panel_low2 for two
rows, panel_up3 and panel_low3 for three and so on, up to one more than the raised fonts: \ue000 to
\ue007 are 1, 2, 4 to 128 pixels of it and \ue00f is the pixel at its edges:

    text.actionbar.align = left
    text.actionbar.panel = 6

A sidebar shows the score of each line, as it does on Bedrock. A server whose own Bedrock pack hides
those numbers hides them here too:

    text.sidebar.numbers = hidden

What the backend actually calls its content is in the proxy log: every identifier EndlinkJava meets
and cannot place is named there once, with its states, which is the list to write lines for.

Example, for a server whose decoration pack is called "decor":

    default.block  = minecraft:stone
    block.decor:beam = minecraft:oak_fence
    block.decor:beam[decor:facing=1] = 5432
    item.decor:coin = minecraft:paper
    item-model.decor:coin = decor:coin
    entity.decor:hologram = text
    entity.decor:guard = minecraft:armor_stand
    entity.decor:statue = display
    entity-model.decor:statue = decor:statue
    entity-scale.decor:statue = 2

Identifiers are yours, not EndlinkJava's: nothing about any server's content is built in, and every
name here is one your own backend declared at run time.
