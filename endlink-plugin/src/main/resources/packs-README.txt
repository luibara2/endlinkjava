EndlinkJava resource packs
=========================

EndlinkJava ships a resource pack and serves it. You do not have to do anything.


The pack EndlinkJava ships
-------------------------

Minecraft draws an action bar, a title and a subtitle on ONE line. Its renderer never breaks a line:
a line break reaches the font as a character it has no glyph for and is drawn as a small box. That is
not something a setting changes, and it is not something a pack changes directly either, because a
pack supplies glyphs and where a line ends is layout.

What a pack CAN do is declare the same glyphs again at a different baseline, and supply characters
whose width is negative. With those two, several rows are drawn in one call: draw the first row, wind
the cursor back to the left margin, draw the next row in a font that sits a line lower, and so on.

That is what the pack contains, and it is the only reason a multi-line message is possible at all. A
client without it cannot draw one, so the pack is sent to every player and, by default, a player who
refuses it cannot join - the same way a Bedrock server's own pack can be required of a Bedrock
player.

The pack carries no artwork. It names the font textures the client already has, by the paths the
client already knows them by, and says where each letter is so it can be drawn at another height.

It is written to endlinkjava.zip in this directory on every start, so you can look at it, host it
somewhere else, or hand it to someone. The proxy logs its SHA-1 beside the address it is serving it
on.


Settings, in config.properties
------------------------------

    resource-pack-port=25566          the port the pack is served on; 0 stops serving it
    resource-pack-bind-address=       which address to serve on; blank is every address
    resource-pack-url=                the address players reach this on; blank builds one
    resource-pack-required=true       whether a player who refuses it can play

"resource-pack-url" is the one to look at if players cannot download the pack. Blank means the proxy
builds the address out of what it is serving on, which only works when that names a concrete host. If
the listener binds to everything, or the proxy sits behind a different public address or a port
mapping, set this to the address a PLAYER can reach - scheme, host and port, and nothing after them:

    resource-pack-url=http://play.example.com:25566

Give the way in and not the file. The file name carries the pack's own hash and the pack changes
whenever EndlinkJava's fonts do, so an address written down as far as the file stops working the next
time EndlinkJava is updated - and since the pack is required, that is a server nobody can join. The
path is added for you.

If you are hosting the file yourself rather than putting something in front of this proxy, name it -
an address ending in .zip is used exactly as written, and keeping it current is then yours to do.

Turning "resource-pack-required" off leaves players able to join without it. They lose nothing they
had before: a line break becomes a space, every word survives, and it stays on one line.

Setting "resource-pack-port" to 0 stops EndlinkJava listening at all. Host endlinkjava.zip yourself and
put its address in pack.properties below.


A pack of your own, on top of EndlinkJava's
------------------------------------------

Create pack.properties in this directory:

    url      = https://example.invalid/packs/yours.zip
    sha1     = 0000000000000000000000000000000000000000
    required = false
    prompt   = What this pack is for

This one is yours to host - Java fetches a pack from a URL itself, so EndlinkJava only carries the
address. It is pushed on top of the one above rather than instead of it, so both apply.

`sha1sum yours.zip` prints the hash. Without it a client re-downloads the pack every join. "required"
true disconnects a client that refuses it. "prompt" is the line shown in the accept dialog.

What goes in a pack of your own is the other half of mappings/: the models and textures that the item
models and block states named there resolve to. See mappings/README.txt.

Re-serving a Bedrock server's own resource pack to a Java client is not what any of this does, and is
not something EndlinkJava will do without being asked: it is redistributing someone's art, and that is
the pack author's decision to make, not a setting.
