# Security policy

## Reporting a vulnerability

Please report security issues **privately**, not in public issues or pull requests:

1. Open https://github.com/jeloercc/SeBrain/security/advisories/new (GitHub private vulnerability reporting).
2. Describe the issue, the affected version, and how to reproduce it.

Only the maintainer sees the report. You will get an answer as soon as possible; once a fix is released, the advisory can be published with credit to you if you wish.

## Scope

Of most interest: anything that lets vault content leave the device, be read without the user's unlock, or be written to disk unencrypted; weaknesses in the Keystore key handling, the encrypted inbox or the backup format; and anything that bypasses model verification. The signing certificate SHA-256 of official builds is `6e9367f802e17fcfa7c41dc86fbfabe1d018af07c4aa653bd0a858df0fa201bf`; see `docs-site/VERIFY.md`.

## Supported versions

Only the latest release receives security fixes.
