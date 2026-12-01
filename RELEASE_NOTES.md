# SeBrain 0.2.0

## Changes since 0.1.1

- **Overnight processing while locked (Balanced mode, the default).** While the phone charges with the screen locked, SeBrain now prepares the "Suggested" section (title, people, dates, topics, tasks) of new shares, without opening your vault. The results are added to the vault the next time you unlock. Strict mode keeps processing only while the phone is unlocked.
- Installs over 0.1.x and keeps your vault (same signing certificate). No change to the vault's format.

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
- **Background extraction:** captures shared from other apps get a read-only "Suggested" section (title, people, dates, topics, tasks), prepared while charging, including overnight with the phone locked (Balanced mode).
- **Privacy:** no analytics, telemetry or crash reporting; screenshots blocked by default; the keyboard is told not to learn from what you type.

## Privacy and network

- **Your notes stay on this phone.** They are encrypted, never synced, and never sent anywhere by SeBrain on its own.
- **SeBrain uses the internet for two things only, both over HTTPS:**
  1. downloading the models you choose (you can also import them from a file and never connect);
  2. an external AI provider, **only if you set one up** (off by default). It receives only what you type; a note is sent only if you attach it to a message, and you see exactly what will be sent before it leaves. General questions can be routed to it automatically only if you turn that on in Settings, and questions about you, your notes and "About me" always stay on the phone.
- With the phone's own model, nothing you ask leaves the phone, and the assistant works offline.
- Optional: Profile › Settings › Require Tailscale makes every connection go through your tailnet.

### What is exposed while the phone is locked

- **The vault never opens while the phone is locked,** in either mode: its key is held by the Android Keystore, which refuses to use it until you unlock.
- **Balanced mode (default):** shares that have not been processed yet, normally for one night and never longer than 7 days, are kept encrypted on the phone with a key that works while locked, so **SeBrain's own process can read them while the phone is locked** to prepare their suggestions. Nothing else can: they stay in SeBrain's private storage, are never backed up, and are deleted as soon as each share is processed. The results are encrypted to a separate key that only works after you unlock, and are added to the vault then.
- **Strict mode** (Profile › Settings): shares can only be read after you unlock, and nothing is processed while the phone is locked. Switching to Strict deletes the waiting copies; the shares themselves stay in the vault.
- Before the first unlock after a restart, SeBrain cannot run at all.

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

Download `sebrain-0.2.0-arm64-v8a.apk` below and open it on the phone (allow installing from your browser or file manager when asked).

**SHA-256 of the APK:**

```
711d0787b6eba36c4cf1f86c34041407af024df952f2df04b5800c1e8b7ee783
```

Check it on a computer with `shasum -a 256 sebrain-0.2.0-arm64-v8a.apk` (macOS/Linux) or `certutil -hashfile sebrain-0.2.0-arm64-v8a.apk SHA256` (Windows). Signing certificate SHA-256: `6e9367f802e17fcfa7c41dc86fbfabe1d018af07c4aa653bd0a858df0fa201bf`.

## Verify this download

- **In the browser:** drop the APK on the verifier, https://jeloercc.github.io/SeBrain/verify/ (the file never leaves your computer).
- **Signing certificate:** must be `6e9367f802e17fcfa7c41dc86fbfabe1d018af07c4aa653bd0a858df0fa201bf` (AppVerifier on Android, or `apksigner verify --print-certs`).
- **Checksums file:** `SHA256SUMS` below; with the APK in the same folder, `shasum -a 256 -c SHA256SUMS` must print `OK`.

Full guide: https://github.com/jeloercc/SeBrain/blob/main/docs-site/VERIFY.md

## Known limitations

- **Background extraction runs only while charging, and not while SeBrain is on screen.** Android decides when a locked-phone run starts; it can be delayed by many minutes, so give it a night.
- The small on-device model can still make mistakes; answers about your own life cite the notes they come from so you can check them.
- Saving notes from the assistant goes through a review screen; the model does not write to the vault by itself.
- Uninstalling SeBrain deletes the vault. Export an encrypted backup first (Profile › Backup).
- Only arm64 Pixel 10 builds; no Play Store release.
