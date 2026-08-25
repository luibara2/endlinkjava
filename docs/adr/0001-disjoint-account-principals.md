# ADR 0001: disjoint account principals and Bedrock XUID claims

- Status: accepted; implemented in pinned Endlink API 2
- Date: 2026-08-25
- Owners: Endlink and EndlinkJava

## Context

Endlink must correlate one authenticated player across duplicate-login checks, backend reconnects,
permissions, and backend switches. Existing Bedrock sessions use the Xbox user ID (`XUID`) for that
purpose. Endlink API 1 also projected a direct frontend UUID into an arbitrary unsigned 64-bit number
and used that number as if it were an XUID.

Hashing makes an accidental collision unlikely, but it cannot make two values disjoint when both
occupy the complete unsigned 64-bit namespace. A Java account also has no Xbox-issued XUID to claim.
Keeping the synthetic number would therefore misrepresent the authentication authority and fail
release Gate 4.

The visible `*` prefix is not an identity boundary. Names can change and case-insensitive display
name uniqueness is only a separate operator-facing admission rule.

## Decision

Endlink will represent the following fields independently:

1. `principalId` is the internal, authority-qualified identity used for duplicate admission,
   reconnect routing, and any other account correlation owned by Endlink.
2. `identity` is the UUID placed in the self-signed Bedrock login identity claim.
3. `xuid` is only an Xbox-issued XUID claim. It is never synthesized for another authority.
4. `displayName` is presentation and routing text after the frontend prefix is applied.

The principal formats are versioned stable strings:

- authenticated Bedrock: `xbox-live:<decimal-xuid>`;
- direct frontend: `direct-frontend:<frontend-id>:<authority-account-uuid>`.

`frontend-id` already uses Endlink's strict lowercase namespace syntax. UUIDs are serialized in the
canonical lowercase hyphenated form. This makes the two principal domains structurally disjoint and
keeps two frontend authorities with an otherwise identical UUID separate.

A direct frontend sends an empty XUID in the self-signed Bedrock login and client-data claims. Empty
means “no Xbox identity asserted”; it cannot collide with or impersonate a genuine non-empty XUID.
The stable self-signed backend UUID is derived from `principalId`, so player persistence remains
stable across account renames without inventing an XUID.

Endlink code that specifically edits Bedrock XUID fields, such as a Bedrock player-list entry, keeps
using `xuid`. Code that means “which authenticated account is this?” uses `principalId`. Operator
authorization uses the genuine XUID for Bedrock accounts and the qualified principal for direct
frontends, while continuing to allow display-name rules for compatibility.

EndlinkJava derives the direct-frontend principal from the Mojang-returned profile UUID, never from the
claimed Login Start UUID or name. The `*` prefix remains presentation-only.

## Consequences

- Existing genuine Bedrock identities and XUID-based permission entries retain their behavior.
- Java accounts cannot collide with or claim the identity of a genuine Bedrock XUID.
- Direct-frontend permission entries can target a stable value such as
  `direct-frontend:java:12345678-1234-5678-9abc-def012345678`.
- A backend that requires a genuine Xbox XUID may reject a direct frontend. Such a backend is not
  compatible with a self-signed proxy login; EndlinkJava must fail the join rather than fabricate a
  credential.
- The change is pinned to Endlink API 2; tests inspect the actual forged login claims, not only
  internal objects.

## Rejected alternatives

- Reserve the high bit or a numeric range: Xbox XUID is an unsigned 64-bit domain, so no numeric
  subrange is provably unavailable.
- Keep a collision table: this detects only identities observed by one process and still asserts a
  credential the Java authority never issued.
- Key by prefixed display name: account renames would move identity and case folding can introduce
  collisions.
- Key only by UUID: different authentication authorities may issue the same UUID value.

## Verification

The pinned Endlink API 2 implementation proves the identity-boundary portion of Gate 4 with:

- two sessions with the same authority-qualified principal cannot be admitted concurrently;
- the same UUID under two frontend namespaces produces different principals;
- rename does not change a principal or stable self-signed backend identity;
- forged direct-frontend login and client-data claims contain an empty XUID/PlayFab identity;
- genuine Bedrock XUID claims remain unchanged;
- reconnect and authorization lookups use the qualified principal where account identity is meant.
