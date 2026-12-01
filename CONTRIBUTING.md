# Contributing to SeBrain

Thank you for helping. SeBrain is licensed under GPL-3.0-or-later; by contributing you agree that your contribution is licensed under the same terms.

## Build and test

Requirements: JDK 21, Android SDK API 37, Android NDK `30.0.16248370`, and the Gradle wrapper in the repository. Clone with submodules (`git clone --recurse-submodules`), since SQLCipher is a submodule.

```sh
./gradlew :app:assembleDebug        # debug build; installs beside the release as com.sebrain.app.debug
./gradlew test                      # unit tests
./gradlew :app:assembleRelease && scripts/check-release-privacy.sh
scripts/run-phone-tests.sh <serial> # device tests on a connected Pixel
scripts/quality-gate.sh <serial>    # assistant quality gate: run before changing prompts, routing, search or the default model
python3 -I scripts/third-party-notices.py   # regenerate THIRD_PARTY_NOTICES.md after changing dependencies
```

## Rules every change must follow

- **No telemetry.** No analytics, crash reporting or tracking SDKs of any kind (Firebase, Crashlytics and the like), and no dependency that phones home.
- **One network client.** Only `TailnetGateway` in `:core:net` opens connections, and only over HTTPS. No other module or dependency may use the network.
- **Notes stay on the phone.** Nothing from the vault leaves the device unless the user sends it to an external AI provider they set up, and then only what they type, plus a note only when they attach it and see the request first.
- **Nothing unencrypted on disk** except model files. No plaintext vault data in files, logs or caches; logs carry counts and ids, never note content.
- **Keep the protections:** `allowBackup="false"`, data extraction rules that exclude everything, and `FLAG_SECURE` on screens with vault content.
- **Models are verified** by SHA-256 before use.
- **16 KB page alignment** for every native library (`-Wl,-z,max-page-size=16384`, NDK r27 or later).
- **Keys and schema:** changes to the key hierarchy or the vault schema need a written design that is approved before any code.
- **English** for code, comments, identifiers, documentation, commit messages and system prompts.
- **License headers:** new source files start with `SPDX-License-Identifier: GPL-3.0-or-later` and a copyright line. Third-party code keeps its own license and is not changed.

## Sign your commits (DCO)

Every commit must carry a Developer Certificate of Origin sign-off, which states that you wrote the change or have the right to submit it under the project's license (https://developercertificate.org/). Add it with:

```sh
git commit -s
```

This appends `Signed-off-by: Your Name <your-email>` to the commit message. Use the name and email you want on public record (GitHub's noreply address works).

## Pull requests

Keep each pull request focused, describe what changed and how you tested it, and include tests for new behaviour. Security issues are not reported in pull requests or issues; see `SECURITY.md`.
