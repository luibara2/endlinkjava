# Is there a reverse Geyser?

Yes. EndlinkJava lets Java Edition players join Bedrock servers, which is the opposite of what Geyser does. It is a separate project with its own code, and it is a beta.
{: .lead }

## Which one do you need?

| You have | You want | Use |
| --- | --- | --- |
| A Java server | Bedrock players to join it | [Geyser](https://geysermc.org) |
| Your own Bedrock server | Java players to join it | EndlinkJava with the [Endlink](https://github.com/luibara2/endlink) proxy |
| The Java game | To join a Bedrock server that is not yours | Not EndlinkJava. [ViaBedrock](https://github.com/ViaVersionAddons/ViaBedrock) is made for the client side too |

## How they compare

| | Geyser | ViaBedrock | EndlinkJava |
| --- | --- | --- | --- |
| Who joins what | Bedrock players join Java servers | Java players join Bedrock servers | Java players join Bedrock servers |
| Where it runs | A standalone proxy, or a plugin or mod on the Java side | In ViaProxy, or in the ViaFabricPlus client mod | In the Endlink proxy, in front of your own Bedrock servers |
| What its authors say about its state | "do not expect everything to work perfectly" | "in very early stages of development" | Beta, with a list of [known issues](../../docs/KNOWN-ISSUES.md) |
| Licence | MIT | GPL-3.0 | Apache-2.0 |

The columns for Geyser and ViaBedrock come from the projects' own readmes and documentation on 28 December 2026. They may have changed since. Nothing here measures which one is faster or more complete.

## Why a proxy addon

Bedrock and Java players connect to the same Endlink proxy, on their own ports. The proxy checks every account and then passes the player to a server behind it. Both kinds of player can move between those servers without joining again.

This also sets the limit: the Bedrock server has to accept logins from your proxy, so it has to be yours.

## Try it

The [setup guide](../../docs/JAVA-PLAYERS-ON-BEDROCK-SERVER.md) starts from nothing. The [gameplay checks](../../docs/GAMEPLAY-CHECKS.md) show what was tried on a vanilla server and what failed.
