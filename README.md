# SeBrain

Encrypted notes and an on-device assistant for the Google Pixel 10. Ask a question and follow the citations back to your notes.

[![Latest release](https://img.shields.io/github/v/release/jeloercc/SeBrain?label=latest%20release)](https://github.com/jeloercc/SeBrain/releases/latest)
[![GPL-3.0-or-later](https://img.shields.io/badge/license-GPL--3.0--or--later-blue)](LICENSE)
[![Verify your download](https://img.shields.io/badge/verify-your%20download-276749)](https://jeloercc.github.io/SeBrain/verify/)
[![Android 16+ on Pixel 10](https://img.shields.io/badge/Android%2016%2B-Pixel%2010-374151)](#requirements)

## Why SeBrain

- **Private by default.** Your notes stay on your phone. There is no sync, analytics or crash reporting.
- **AI that works offline.** Ask about your notes with a model running on the Pixel’s own chip. Tap a source to read the original.
- **An encrypted vault.** SQLCipher protects your notes with a key held by Android Keystore. Locking the phone closes the vault.
- **Open source.** Inspect how the app handles a shared note, builds an answer or verifies a download.

## Screenshots

| Browse notes | Read a linked note | Explore the graph |
| :---: | :---: | :---: |
| <img src="assets/screenshots/notes.png" width="240" alt="Notes list with tagged entries from a demonstration garden"> | <img src="assets/screenshots/note.png" width="240" alt="Garden notebook with links to the seed library and planting calendar"> | <img src="assets/screenshots/graph.png" width="240" alt="Graph showing connections between notes in the demonstration garden"> |

Captured in the 0.2.0 Android debug app using fictional garden notes.

## Features

- Write Markdown with `#tags` and `[[links]]`. Browse backlinks, pin a note, or import and export an Obsidian vault.
- Search by word or, with the optional embedding model, by meaning. Use separate brains to keep projects apart.
- Share text from another app. While charging, SeBrain can suggest a title, people, dates, topics and tasks.
- Ask follow-up questions, review AI-drafted notes before saving, and export or restore an encrypted backup.

## How it works

```mermaid
flowchart LR
    Share[Share text] --> Inbox[Encrypted inbox]
    Inbox -->|Import on unlock| Vault[(Encrypted vault)]
    Inbox -->|Queued capture| AI[On-device AI]
    AI -->|Save suggestions on unlock| Vault
    Vault -->|Notes and citations| Ask[Ask]
```

A capture is available after import. Suggestions can arrive later. In the default Balanced mode, the phone can prepare them while locked and charging, then add them to the vault after unlock. Strict mode waits for an unlocked phone.

## Download and verify

1. Download `sebrain-0.2.0-arm64-v8a.apk` from the [0.2.0 release](https://github.com/jeloercc/SeBrain/releases/tag/v0.2.0).
2. Drop it on the [download verifier](https://jeloercc.github.io/SeBrain/verify/). Your browser computes the SHA-256 locally.
3. To check the signing certificate or use the release’s `SHA256SUMS` file, follow the [verification guide](docs-site/VERIFY.md).

## Install and get the model

1. Open the verified APK on your Pixel. Allow installation from that browser or file manager when Android asks. Updates install over the existing app. Uninstalling deletes the vault.
2. Start taking notes immediately. For ASK, open **Models** to download Gemma 4 E2B for Tensor G5, or open **ASK → Import from file** to use a local download.
3. For search by meaning, add the optional EmbeddingGemma model. The [model setup guide](docs-site/MODELS.md) lists the exact files and downloads.

## Privacy and network

- **Your notes stay on this phone.** They are encrypted, never synced, and never sent anywhere by SeBrain on its own.
- **SeBrain uses the internet for two things only, both over HTTPS:**
  1. downloading the models you choose (you can also import them from a file and never connect);
  2. an external AI provider, **only if you set one up** (off by default). It receives only what you type; a note is sent only if you attach it to a message, and you see exactly what will be sent before it leaves. General questions can be routed to it automatically only if you turn that on in Settings, and questions about you, your notes and "About me" always stay on the phone.
- With the phone's own model, nothing you ask leaves the phone, and the assistant works offline.
- Optional: Profile › Settings › Require Tailscale makes every connection go through your tailnet.

In Balanced mode, SeBrain’s own process can read pending shares while locked. Results stay encrypted until unlock. [What is exposed while the phone is locked](RELEASE_NOTES.md#what-is-exposed-while-the-phone-is-locked)

## Requirements

- Google Pixel 10 with Tensor G5 and Android 16 or later. Tested on Android 17.
- About 4 GB free for the chat model, plus about 170 MB for the optional search model.

## Roadmap

Version 0.2.0 adds overnight suggestions for shared text. Ongoing work focuses on finding the right notes, citing them accurately and checking the assistant’s answers on the Pixel. Follow the [release notes](https://github.com/jeloercc/SeBrain/releases) for shipped changes.

## Contributing

The [contributor guide](CONTRIBUTING.md) covers the Android toolchain, builds, tests and contribution sign-off. Report security issues through the [private reporting process](SECURITY.md).

## License

SeBrain is licensed under [GPL-3.0-or-later](LICENSE). Bundled libraries are listed in the [third-party notices](THIRD_PARTY_NOTICES.md).
