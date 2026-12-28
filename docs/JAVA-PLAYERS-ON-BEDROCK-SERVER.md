# How to let Java players join a Bedrock Dedicated Server

This guide sets up a vanilla Bedrock Dedicated Server (BDS) that both Minecraft Java Edition and Bedrock players can join.
It uses two programs in front of the server:

- [Endlink](https://github.com/luibara2/endlink), a proxy for Bedrock servers. All players connect to it.
- [EndlinkJava](https://github.com/luibara2/endlinkjava), an addon for Endlink that lets Java players in. It is a beta, so read
  the [known issues](KNOWN-ISSUES.md) first.

You need to run the Bedrock server yourself. This does not work for Realms or for other people's servers.

The steps were tested on Windows with BDS 1.26.71, Endlink 0.9.0, EndlinkJava 0.2.0, one Java 26.2 player and one Bedrock player.
Everything runs on one machine here.

**Steps:** [What you need](#1-what-you-need) · [Bedrock server](#2-set-up-the-bedrock-server) · [Endlink](#3-set-up-endlink) ·
[EndlinkJava](#4-add-endlinkjava) · [Close the server](#5-close-the-bedrock-server-to-everyone-but-the-proxy) ·
[Open ports](#6-open-the-ports-for-players) · [First join](#7-join) · [Older servers](#bds-12666-and-older) ·
[Common errors](#common-errors)

## 1. What you need

- Java 17 or newer, to run the proxy.
- [Bedrock Dedicated Server](https://www.minecraft.net/en-us/download/server/bedrock).
- `Endlink.jar` from the [Endlink releases](https://github.com/luibara2/endlink/releases), 0.9.0 or newer.
- `EndlinkJava.jar` from the [EndlinkJava releases](https://github.com/luibara2/endlinkjava/releases).

## 2. Set up the Bedrock server

Change these lines in the server's `server.properties`:

```properties
online-mode=false
allow-list=false
server-port=19142
enable-lan-visibility=false
transport=nethernet
server-udp-ports=19700-19799
```

| Setting | Why |
| --- | --- |
| `online-mode=false` | Endlink checks the players and logs them in to the server itself. A server in online mode refuses that login. **Do step 5 as well**, because this lets in anyone who can reach the server |
| `allow-list=false` | New servers have it on, and it refuses everyone who is not in `allowlist.json` |
| `server-port` | Players use port 19132 on the proxy, so the server needs another one |
| `enable-lan-visibility=false` | On older servers this opens port 19132 too, which the proxy needs |
| `transport=nethernet` | BDS 1.26.70 and newer answers only over NetherNet |
| `server-udp-ports` | Needs at least one port per player. With a single port, the server drops a player as soon as another one joins |

`max-players` is 10 on a new server. Raise it if you expect more. Then start the server.

For a server older than 1.26.70, see [BDS 1.26.66 and older](#bds-12666-and-older).

## 3. Set up Endlink

Put `Endlink.jar` in its own folder and start it once:

```sh
java -jar Endlink.jar
```

It writes `config.properties` and creates a `plugins` folder. Stop it and change these lines in `config.properties`. Add the
ones that are not there yet:

```properties
backend.default.host=127.0.0.1
backend.default.port=19142
backend.default.transport=nethernet
backend.default.protocol=1.26.70
```

`default` is the name of the server in this file. `backend.default.protocol` is needed because a vanilla BDS does not tell the
proxy its version over NetherNet. Without it, Java players are refused. Use `1.26.70` for 1.26.71 as well, and change it when you
update the server to a version with a new protocol.

## 4. Add EndlinkJava

1. Put `EndlinkJava.jar` in Endlink's `plugins` folder and start the proxy once. This creates `plugins/EndlinkJava/config.properties`.
2. Set the address your players can reach in that file:

   ```properties
   resource-pack-url=http://play.example.com:25566
   ```

3. Restart the proxy.

Java players download a small resource pack from that address when they join. For a first test on your own computer, use
`http://127.0.0.1:25566`.

On a small VPS, set `max-java-players` to 10 to 20 at first. With more memory, raise it and watch heap use. See
[performance](KNOWN-ISSUES.md#performance).

When it works, the proxy's log ends with lines like these:

```text
Endlink 0.9.0 listening on 0.0.0.0:19132 ...
[EndlinkJava] Java listener bound to /0.0.0.0:25565 with online authentication required
```

## 5. Close the Bedrock server to everyone but the proxy

**Do not skip this.** With `online-mode=false` the Bedrock server lets in anyone who can reach it, under any name. Only the proxy
may reach it.

**Proxy and server on one machine:** add this line to the server's `server.properties` and restart the server:

```properties
server-ip=127.0.0.1
```

The server then accepts logins only from its own machine, and the proxy still reaches it. The server's log says
`Accepting clients on 127.0.0.1:19142`. The setting works only with `transport=nethernet`.

**Proxy and server on two Linux machines**, where `10.0.0.5` is the proxy: leave `server-ip` out, set `backend.default.host` in
Endlink to the server's address and close the ports with a firewall. Run this on the server's machine:

```sh
ufw allow from 10.0.0.5 to any port 19142
ufw allow from 10.0.0.5 to any port 19700:19799 proto udp
ufw deny 19142
ufw deny 19700:19799/udp
```

`ufw status` must say that the firewall is active.

**In both cases:** do not forward the server's ports (19142 and 19700 to 19799) on your router. Then test it from another
computer: adding the server's own address with port 19142 in Bedrock must not connect.

If you cannot do either, run [Endstone](https://github.com/EndstoneMC/endstone) with
[EndlinkGuard](https://github.com/luibara2/endlinkguard) instead of vanilla BDS. It refuses everyone who did not come through the proxy.

## 6. Open the ports for players

These are the proxy's ports. Open them in the firewall, and forward them if the machine is behind a router:

| Port | For |
| --- | --- |
| TCP 25565 | Java players |
| TCP 25566 | The resource pack for Java players |
| UDP 19132 and TCP 19132 | Bedrock players |
| UDP 19140 | Bedrock players on 1.26.60 and newer |

If the proxy is behind a router, also set `nethernet.advertisedAddresses` in Endlink's `config.properties` to your public address,
so Bedrock players on 1.26.60 and newer can connect.

## 7. Join

- **Java Edition** 26.2 to 26.4.1: add your address as a server, join and accept the resource pack. No mod or Bedrock account is needed.
- **Bedrock Edition:** add your address with port 19132.

Java players show up on the Bedrock server with `_` in front of their name, for example `_Steve`.

Everyone who can reach the proxy can join. To let in only some Java players, set `allowlist-enabled=true` in
`plugins/EndlinkJava/config.properties` and write their names in `allowlist.txt` next to it, one per line.

Operator rights on a vanilla BDS do not work through the proxy, because a server in offline mode does not see who a player really
is. Use the server's console, or Endstone with EndlinkGuard.

## BDS 1.26.66 and older

These servers can use RakNet, which needs less setup:

- In `server.properties` use `transport=raknet` and leave out `server-udp-ports`. BDS 1.26.44 and older has no `transport` setting.
- In Endlink's `config.properties` leave out `backend.default.transport` and `backend.default.protocol`. The proxy finds the version
  itself.
- `enable-lan-visibility=false` matters here: with it on, the server also takes port 19132.
- `server-ip` does nothing with RakNet, so use a firewall in step 5, also on one machine. Close UDP 19142 and the UDP port in
  `server-portv6`, for example `ufw deny 19142/udp`. The proxy on the same machine still gets through.

EndlinkJava works with servers from 1.26.40. The [readme](../README.md#versions) lists what each version was tested with.

## Common errors

| What you see | What to do |
| --- | --- |
| `rejected the proxy login (LOGIN_FAILED_CLIENT_OLD)` in Endlink's log, and Java players cannot join | Set `backend.default.protocol` to the server's version, see [step 3](#3-set-up-endlink) |
| `did not accept the proxy's offline backend login` in Endlink's log | Set `online-mode=false` in `server.properties` and restart the server |
| `Unable to connect to backend server` | The server is not running, or `backend.default.port` or `backend.default.transport` is wrong |
| A player is refused right after the proxy was restarted | The server still holds the old session. Try again after half a minute |
| The first player is dropped when a second one joins, with `Got STUN Binding error response, code=401` in the log | Set the `server-udp-ports` range, see [step 2](#2-set-up-the-bedrock-server) |
| `This server needs Minecraft 26.2 ...` | The Java player uses a version that cannot join. Use 26.2 to 26.4.1 |
| `cannot work out an address a client could fetch it from` in the log | Set `resource-pack-url`, see [step 4](#4-add-endlinkjava). Until then messages with more than one line are drawn on one |
| Java players are disconnected at the resource pack | They refused it, or `resource-pack-url` or TCP 25566 cannot be reached from outside |
| `The server is full for Java players` | Raise `max-java-players` |
| `sent StartGame for ... without consuming backend verification` in the log | Normal without EndlinkGuard. Make sure [step 5](#5-close-the-bedrock-server-to-everyone-but-the-proxy) is done |
| The proxy or the server cannot open port 19132 | Something else uses it. Check `server-port` and `enable-lan-visibility` in [step 2](#2-set-up-the-bedrock-server) |

Still stuck? Ask in the [discussions](https://github.com/luibara2/endlinkjava/discussions) or use the
[bug report form](https://github.com/luibara2/endlinkjava/issues/new/choose).
