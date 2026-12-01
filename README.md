# SeBrain

SeBrain is a private second brain for the Google Pixel 10: notes like Obsidian (tags, `[[links]]`, backlinks, graph), stored encrypted on the phone, with an assistant that runs on the phone's own AI chip and answers from your notes.

<img width="411" height="844" alt="Screenshot 2026-11-12 at 12 28 31 PM" src="https://github.com/user-attachments/assets/ae3ac12f-6dda-4415-b535-a9d7926753b0" /> <img width="413" height="862" alt="Screenshot 2026-11-12 at 12 29 00 PM" src="https://github.com/user-attachments/assets/68ed10ff-d213-4916-a26f-bd76f44172fe" /> <img width="411" height="851" alt="Screenshot 2026-11-12 at 12 30 09 PM" src="https://github.com/user-attachments/assets/c8b73ed7-72f3-431d-a38f-6c7eb89d5926" /> <img width="411" height="833" alt="Screenshot 2026-11-12 at 12 30 34 PM" src="https://github.com/user-attachments/assets/46f34dc4-ca46-4ed0-af01-17a01050805f" /> <img width="408" height="870" alt="Screenshot 2026-11-12 at 12 31 00 PM" src="https://github.com/user-attachments/assets/9f235eaa-960c-4f48-9e2a-6f72ef350dca" />

## Features

- **Notes:** write, edit, tag, link, search by words and by meaning, graph, folders, pinned notes, daily notes, Obsidian Markdown import and export.
- **Encrypted vault:** SQLCipher, with the key protected by Android Keystore (StrongBox). The vault closes when the phone locks.
- **Share into SeBrain:** text shared from any app becomes a note, even with the phone locked (it stays encrypted until you unlock).
- **Assistant (ASK), on the phone:** answers general questions from its own knowledge and questions about you from your notes, with citations and a chip that opens the notes it used; says when your notes do not have a fact instead of guessing; searches your notes by itself when needed; remembers what you tell it about yourself in a pinned "About me" note; drafts notes for you to review; Regenerate, Go deeper and suggested next questions.
- **Background extraction:** captures shared from other apps get a read-only "Suggested" section (title, people, dates, topics, tasks).
- **Encrypted backup** and restore (Profile › Backup), brains to keep memories apart, and a privacy panel for the other apps on the phone.

## Requirements

- **Google Pixel 10 (Tensor G5) with Android 16 or later.** Built and tested on a Pixel 10 with Android 17. Other phones are not supported in this release.
- **About 4 GB of free space** for the language model, plus about 170 MB for the optional search model.

## Download and verify

Download the APK from the [latest release](https://github.com/jeloercc/SeBrain/releases/latest). Before installing, check that it is the original:

- **In the browser:** drop it on the [verifier](https://jeloercc.github.io/SeBrain/verify/). It computes the SHA-256 locally; the file never leaves your computer.
- **On Android or the command line:** compare the signing certificate SHA-256, `6e9367f802e17fcfa7c41dc86fbfabe1d018af07c4aa653bd0a858df0fa201bf`.
- **Checksums file:** `SHA256SUMS` on the release; `shasum -a 256 -c SHA256SUMS` checks the APK against it.

Step-by-step guide: [VERIFY.md](docs-site/VERIFY.md).

## Install

Open the APK on the phone and allow installing from your browser or file manager when Android asks. Updates install over the existing app only if they are signed with the same certificate. Uninstalling SeBrain deletes the vault; export an encrypted backup first (Profile › Backup).

## Get and import the model

SeBrain does not include a model. Notes and search work without one; the assistant needs it.

1. Download **`gemma-4-E2B-it_Google_Tensor_G5.litertlm`** (about 3.2 GB) from https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm
2. In SeBrain, open **ASK** and tap **IMPORT FROM FILE**, then choose the file in the system file picker. SeBrain checks its SHA-256 before using it.
3. Optional, for search by meaning: **`embeddinggemma-2-text-270m_Google_Tensor_G5.litertlm`** from https://huggingface.co/litert-community/embeddinggemma-2-text-270m-litert-lm, imported the same way (Profile › Device & models).

You can also download models inside the app, under **MODELS**.

## Privacy and network

- **Your notes stay on this phone.** They are encrypted, never synced, and never sent anywhere by SeBrain on its own.
- **SeBrain uses the internet for two things only, both over HTTPS:** downloading the models you choose (you can also import them from a file and never connect), and an external AI provider **only if you set one up** (off by default). The provider receives only what you type; a note is sent only if you attach it to a message, and you see exactly what will be sent before it leaves.
- With the phone's own model, nothing you ask leaves the phone, and the assistant works offline.
- No analytics, telemetry or crash reporting. Screenshots are blocked by default, and the keyboard is told not to learn from what you type.
- Optional: Profile › Settings › Require Tailscale makes every connection go through your tailnet.
- **Processing while locked (Balanced mode, the default):** while the phone charges locked, SeBrain prepares suggestions for new shares. The vault never opens while the phone is locked; its key cannot be used then. Shares not yet prepared (normally one night, at most 7 days) stay encrypted on the phone, but SeBrain's own process can read them while locked; the results are encrypted to a key that only works after you unlock, and are added to the vault then. Strict mode (Profile › Settings) turns this off.

## Known limitations

- **Background extraction needs the phone to be charging, and SeBrain not on screen.** In Balanced mode (the default) it also runs while the phone is locked, without opening the vault; in Strict mode only while unlocked. See "Privacy and network" for what that exposes.
- The small on-device model can still make mistakes; answers about your own life cite the notes they come from so you can check them.
- Saving notes from the assistant goes through a review screen; the model does not write to the vault by itself.
- arm64 Pixel 10 builds only; no Play Store release.

## For developers

Android app in Kotlin (Compose) with native SQLCipher and sqlite-vec, LiteRT-LM for on-device models, and Android Keystore for keys.

| Module | Responsibility |
| --- | --- |
| `:app` | Compose UI, chat routing and orchestration, background worker |
| `:ingest` | Share intent, normalization, encryption and deduplication |
| `:cognition` | Inbox import, chunking, note markup, indexing and extraction rules |
| `:core:crypto` | Keystore-backed keys, encrypted segments and payloads |
| `:core:vault` | SQLCipher database, FTS5, sqlite-vec and vault schema |
| `:core:ml` | LiteRT-LM chat, embeddings and model verification |
| `:core:net` | The single HTTPS network gateway and Hugging Face client |

Build with JDK 21, Android SDK API 37 and NDK `30.0.16248370`:

```sh
./gradlew :app:assembleDebug        # debug build (installs beside the release as com.sebrain.app.debug)
./gradlew test                      # unit tests
./gradlew :app:assembleRelease && scripts/check-release-privacy.sh
scripts/run-phone-tests.sh <serial> # device tests on a connected Pixel
scripts/quality-gate.sh <serial>    # assistant quality gate (run before changing prompts, routing or search)
```

## Contributing

Contributions are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) first: it explains how to build and test, the privacy and security rules every change must follow (no telemetry, one HTTPS network client, notes stay on the phone, nothing unencrypted on disk, 16 KB native alignment), and the DCO sign-off (`git commit -s`). By taking part you agree to the [code of conduct](CODE_OF_CONDUCT.md). Report security issues privately as described in [SECURITY.md](SECURITY.md).

## License

SeBrain is free software, licensed under the [GNU General Public License v3.0 or later](LICENSE) (`GPL-3.0-or-later`). Copyright (C) 2026 julian M.

It bundles third-party software under its own licenses (Apache-2.0, BSD-style, MIT and public domain), all compatible with GPL-3.0-or-later; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). The same notices are in the app under Profile › Open source licenses.
