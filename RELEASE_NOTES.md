# SeBrain 0.1.1

## Changes since 0.1.0

- **License:** SeBrain is now free software under the GNU General Public License v3.0 or later. The app has a new **Profile › Open source licenses** screen with SeBrain's license, a link to the source code and the notices of everything it bundles (also in `THIRD_PARTY_NOTICES.md`).
- No other changes to the app's behaviour. Installs over 0.1.0 and keeps your vault (same signing certificate).

## About SeBrain

A private second brain for Android: notes like Obsidian (tags, `[[links]]`, backlinks, graph), stored encrypted on the phone, with an assistant that runs on the phone's own AI chip and answers from your notes.

## What works

- **Notes:** write, edit, tag, link, search (by words, and by meaning with the optional search model), graph, folders, pinned notes, daily notes, Obsidian Markdown import and export.
- **Encrypted vault:** SQLCipher with a key protected by Android Keystore (StrongBox). The vault closes when the phone locks. No cloud backup; encrypted export and restore are in Profile › Backup.
- **Share into SeBrain:** text shared from any app becomes a note, even with the phone locked (it is encrypted until you unlock).
- **Assistant (ASK), fully on the phone:**
  - answers general questions from its own knowledge, and questions about you from your notes, with citations ([1], [2]) and a chip that opens the notes it used;
  - says when your notes do not have a fact instead of guessing;
  - searches your notes by itself when it needs to, and remembers what you tell it about yourself in a pinned "About me" note;
  - writes notes for you to review ("make a note about…", "apunta que…"), Regenerate, Go deeper, suggested next questions.
- **Background extraction:** captures shared from other apps get a read-only "Suggested" section (title, people, dates, topics, tasks).
- **Privacy:** no analytics, telemetry or crash reporting; screenshots blocked by default; the keyboard is told not to learn from what you type.

## Privacy and network

- **Your notes stay on this phone.** They are encrypted, never synced, and never sent anywhere by SeBrain on its own.
- **SeBrain uses the internet for two things only, both over HTTPS:**
  1. downloading the models you choose (you can also import them from a file and never connect);
  2. an external AI provider, **only if you set one up** (off by default). It receives only what you type; a note is sent only if you attach it to a message, and you see exactly what will be sent before it leaves. General questions can be routed to it automatically only if you turn that on in Settings, and questions about you, your notes and "About me" always stay on the phone.
- With the phone's own model, nothing you ask leaves the phone, and the assistant works offline.
- Optional: Profile › Settings › Require Tailscale makes every connection go through your tailnet.

## Requirements

- **Google Pixel 10 (Tensor G5), Android 16 or later.** Built and tested on a Pixel 10 with Android 17. The recommended model runs on the Tensor G5's AI chip; other phones are not supported in this release.
- **About 4 GB of free space** for the language model (3.2 GB), plus about 170 MB for the optional search model.

## Get and import the model

SeBrain does not include a model. Notes and search work without one; the assistant needs it.

1. Download **`gemma-4-E2B-it_Google_Tensor_G5.litertlm`** (about 3.2 GB) from the official page: https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm
2. In SeBrain, open **ASK** and tap **IMPORT FROM FILE**, then choose the file in the system file picker. SeBrain checks its SHA-256 (`72d056066f34362adcecf6b76995de67ad899f6f33dfe9079593c1acd2984191`) before using it.
3. Optional, for search by meaning: **`embeddinggemma-2-text-270m_Google_Tensor_G5.litertlm`** from https://huggingface.co/litert-community/embeddinggemma-2-text-270m-litert-lm, imported the same way (Profile › Device & models › IMPORT FROM FILE).

You can also download the model inside the app, under **MODELS**.

## Install

Download `sebrain-0.1.1-arm64-v8a.apk` below and open it on the phone (allow installing from your browser or file manager when asked).

**SHA-256 of the APK:**

```
10c0d026eed4717f3cab9368ee38ca79cb451f9523ffb5d45117dd1ea3d8ce90
```

Check it on a computer with `shasum -a 256 sebrain-0.1.1-arm64-v8a.apk` (macOS/Linux) or `certutil -hashfile sebrain-0.1.1-arm64-v8a.apk SHA256` (Windows). Signing certificate SHA-256: `6e9367f802e17fcfa7c41dc86fbfabe1d018af07c4aa653bd0a858df0fa201bf`.

## Verify this download

- **In the browser:** drop the APK on the verifier, https://jeloercc.github.io/SeBrain/verify/ (the file never leaves your computer).
- **Signing certificate:** must be `6e9367f802e17fcfa7c41dc86fbfabe1d018af07c4aa653bd0a858df0fa201bf` (AppVerifier on Android, or `apksigner verify --print-certs`).
- **Checksums file:** `SHA256SUMS` below; with the APK in the same folder, `shasum -a 256 -c SHA256SUMS` must print `OK`.

Full guide: https://github.com/jeloercc/SeBrain/blob/main/docs-site/VERIFY.md

## Known limitations

- **Background extraction runs only while the phone is unlocked and charging, and SeBrain is not on screen.** The vault's key is never used while the phone is locked, so nothing is processed overnight while locked; captures wait until the next time those conditions meet.
- The small on-device model can still make mistakes; answers about your own life cite the notes they come from so you can check them.
- Saving notes from the assistant goes through a review screen; the model does not write to the vault by itself.
- Uninstalling SeBrain deletes the vault. Export an encrypted backup first (Profile › Backup).
- Only arm64 Pixel 10 builds; no Play Store release.
