# Security policy

## Reporting a vulnerability

**Please do not open a public issue for a security problem.**

Report it privately through GitHub's
[security advisory form](https://github.com/luibara2/endlinkjava/security/advisories/new). That opens a
channel only you and the maintainer can see, and lets a fix exist before the problem is public.

Tell me what you can: what the flaw allows, how to reproduce it, and which versions you tested. A
proof of concept helps but is not required to report.

## What is in scope

EndlinkJava accepts Java players from the internet and vouches for them to Endlink, so these matter most:

- **Bypassing authentication**: joining without a valid Mojang session, or as another Java or Bedrock player.
- **Bypassing the allowlist** while `allowlist-enabled=true`.
- **Remote crashes or resource exhaustion** reachable before login, or by one player beyond the configured limits.
- **Reading files or data** through the resource pack server that it does not mean to serve.
- **Leaking one player's data to another**, including IP addresses and account ids.

## What is not

- Problems in the proxy itself. Report those to [Endlink](https://github.com/luibara2/endlink/security/advisories/new).
- Anything requiring local code execution or file access on the proxy host.
- Bugs in Minecraft, Bedrock Dedicated Server, Endstone or other backends. Report those upstream.

## Supported versions

This is a beta with no long-term support branches. Fixes land on `main` and go out in the next release. Only the latest
release is supported.
