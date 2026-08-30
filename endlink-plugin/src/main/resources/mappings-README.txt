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
    entity.<bedrock identifier>           text | hidden | a Java entity id
    default.block                         the placeholder for a block with no line of its own
    default.item                          the placeholder for an item with no line of its own
    default.entity                        the placeholder for an entity with no line of its own

A block value is either a Java block id this build knows the default state of, or a plain number,
which is a Java block-state id. The number is what lets you name a state - a particular facing of a
stair, a particular fence - that no name reaches.

An entity value of "text" draws Java's text display, which is what floating text is on Java.
"hidden" draws nothing, which is right for a marker the backend keeps invisible anyway. Anything
else is a Java entity id, drawn with the backend's own name tag over it.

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

Identifiers are yours, not EndlinkJava's: nothing about any server's content is built in, and every
name here is one your own backend declared at run time.
