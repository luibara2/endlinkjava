# Provenance records

This directory contains two complementary records:

- [`sources.toml`](sources.toml) is the decision ledger for external sources, services, dependencies,
  datasets, generator inputs, and test oracles.
- A `*.source.json` manifest records how one generated/data-bearing artifact or fixture was produced.
  It must validate against [`source-manifest.schema.json`](source-manifest.schema.json).

The policy governing both is [`docs/PROVENANCE_POLICY.md`](../docs/PROVENANCE_POLICY.md). A manifest is
traceability evidence, not permission by itself: every referenced ledger entry must also be approved
for the exact declared use.

## Ledger statuses

| Status | Consequence |
| --- | --- |
| `approved-reference-only` | Facts may be researched for an independent specification; nothing from the source is redistributed or mechanically converted |
| `approved-local-analysis-only` | The pinned artifact may be run/inspected locally; neither it nor its raw output enters the repository |
| `approved-test-only` | The pinned source may serve as an external/differential test oracle; it must not enter runtime or packaged output |
| `approved-runtime-service` | Production may make the narrowly described ephemeral request; no response corpus is embedded |
| `approved-compile-only` | The exact host API may be used to compile and test; it is installed separately and not bundled |
| `approved-build-only` | The exact build tool/bootstrap may be used with pinned checksums; it is absent from runtime output |
| `pending-revision-pin` | No implementation/build use until an immutable revision is recorded and reviewed |
| `blocked-data-origin-review` | Do not use for implementation, generation, fixtures, or testing until file-level origin/licence review resolves it |
| `rejected` | Never use for this implementation |

The `classification` says what kind of source it is. The `status` is the current decision. Where they
appear to conflict, the more restrictive interpretation applies.

## Adding a source

Before the source influences a specification, implementation, generator, or test:

1. Add a `[[source]]` entry with a stable lowercase ID.
2. Pin an immutable release, commit, content-addressed URL, and/or cryptographic digest.
3. Link the exact licence/terms text and record the complete intended role.
4. State whether anything is downloaded, executed, transformed, bundled, or redistributed.
5. List only explicitly approved per-artifact roles in `manifest_roles`; an empty list means no
   source manifest may cite that ledger entry.
6. Review transitive code and data provenance separately; a repository-level licence is not enough
   for extracted game data.
7. Set the narrowest approved status and name the reviewer. A pending or blocked status cannot be
   overridden by a downstream manifest.

Do not replace immutable entries in place after they influence work. Add a new source ID/revision so
old artifact manifests remain explainable.

## Creating an artifact manifest

Copy [`source-manifest.template.json`](source-manifest.template.json) to
`provenance/<artifact-id>.source.json` and replace every template value. The template is
syntactically valid but remains `pending` and uses zero digests; it is never release evidence.

A manifest is required for:

- generated packet/registry/mapping facts included in source or resources;
- embedded lookup or exception tables;
- golden packet, cryptographic, NBT, chunk, or session-event fixtures;
- minimized project-owned black-box observations;
- any approved copied or modified third-party expression.

Pure project-authored code normally needs no per-file manifest, but its research specification must
cite ledger source IDs. Ordinary build dependencies remain in the ledger, Gradle verification state,
SBOM, and `NOTICE` rather than receiving one manifest per class.

For a completed manifest:

- `source_id` values exactly match `sources.toml` IDs;
- a wholly project-authored synthetic fixture may have an empty `sources` array and must set
  `contains_third_party_expression` to false; every other classification names at least one approved
  ledger source;
- every input has an immutable revision and digest where bytes were acquired;
- the generator/tool revision is immutable;
- steps describe minimization and sanitization, not merely “converted”;
- output path, byte length, and SHA-256 match the committed artifact;
- `contains_third_party_expression` is conservative;
- `redistribution_approved` remains false until a named reviewer approves the exact output;
- regeneration is byte-for-byte when `reproducible` is true.

## Review invariants

- An artifact cannot be approved from a `blocked`, `rejected`, mutable, or missing source.
- Official Mojang protocol-doc JSON cannot be transformed directly into shipped source under the
  current policy.
- A permissive oracle's output is not copied into fixtures merely because the oracle code is MIT or
  Apache-2.0; expected values must be independently reviewed or generated from synthetic inputs.
- Raw authenticated captures and official jars/reports are local inputs only and are never committed.
- Bedrock runtime palette IDs come from Endlink at runtime rather than a committed extracted palette.
- Release review recomputes hashes from the candidate commit and inspects the actual jar.
