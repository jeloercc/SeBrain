# SeBrain project rules

## Privacy and network access

- Keep notes, captures, embeddings and assistant processing on the device by default. Do not add analytics, telemetry or crash reporting, including through SDKs.
- Route all network access through `TailnetGateway` in `:core:net`. Use HTTPS and honor the setting that requires Tailscale. No other module or dependency may open a network connection independently.
- Network access is limited to model discovery and downloads chosen by the user, and requests to an external AI provider explicitly configured by the user. Requests to the model catalog or download host must never include note content. The optional AI provider is off by default. Send it only what the user types, plus notes they explicitly attach, and show the outgoing request before sending it. Keep provider credentials encrypted with an Android Keystore key.
- Verify model files by SHA-256 before use. Use a pinned hash or the published hash for a model the user selected and confirmed. Support local file import.

## Storage, keys and native code

- Keep private data encrypted at rest, including inbox and outbox files. Never write plaintext note content to logs, caches or temporary files. Preserve explicit user-directed exports. Disable Android backup, exclude app data from extraction and use `FLAG_SECURE` on screens with vault content.
- The vault closes when the phone locks. Its data encryption key must require an unlocked device. Preserve the documented Strict and Balanced key boundaries. Pass the vault key to SQLCipher as a raw key and clear sensitive buffers after use.
- Obtain explicit project owner approval **before** changing encryption, the key hierarchy or the database schema.
- Every native library packaged in the APK must be aligned for 16 KB pages. Verify alignment on the release artifact.

## Language

- Write code, identifiers, comments, repository documentation, commit messages, prompts and JSON keys in English. Preserve the source language of extracted user content.
- Converse with the project owner in Spanish.

## Git safety and private files

- `docs/` and `CLAUDE.md` are ignored local files. Treat them as private. Keep them and `secrets/` out of this public repository, its PRs and release assets. Public documentation belongs in `docs-site/`.
- Before any risky Git operation, back up `docs/`, `CLAUDE.md` and `secrets/` to a private directory named `~/SeBrain-backup-<date>/`. Restrict access to the owner and verify that all three copies are complete. Preserve earlier backups.
- Before switching branches or checking out a ref, inspect its tree for tracked paths under `docs/` and for `CLAUDE.md`. Never check out a branch or ref that tracks them. Older branches such as `phase1-vault` do. Never check out `main` locally if doing so could overwrite these files.
- Use `git fetch origin` to refresh remote references without changing the working tree. Inspect refs with `git show`, `git diff` or `git ls-tree` when a checkout is unnecessary.
