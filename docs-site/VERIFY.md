# Verify a SeBrain download

Two independent checks. Each one answers a different question:

| Check | Proves |
| --- | --- |
| **SHA-256 of the APK** | You have exactly the file that was published. |
| **Signing certificate** | The APK was signed by the SeBrain author's key, the same key for every version. |

## Published values

| | Value |
| --- | --- |
| Package name | `com.sebrain.app` |
| Signing certificate SHA-256 | `6e9367f802e17fcfa7c41dc86fbfabe1d018af07c4aa653bd0a858df0fa201bf` |
| SeBrain 0.2.0 APK (`sebrain-0.2.0-arm64-v8a.apk`) SHA-256 | `711d0787b6eba36c4cf1f86c34041407af024df952f2df04b5800c1e8b7ee783` |
| SeBrain 0.1.1 APK (`sebrain-0.1.1-arm64-v8a.apk`) SHA-256 | `10c0d026eed4717f3cab9368ee38ca79cb451f9523ffb5d45117dd1ea3d8ce90` |
| SeBrain 0.1.0 APK (`sebrain-0.1.0-arm64-v8a.apk`) SHA-256 | `a7ff4f8f51bf69d1d23651d1955bd53a9b163176714995300766bb4aba53c64c` |

Releases: https://github.com/jeloercc/SeBrain/releases (the commands below use 0.1.0; for another version, use its file name and hash).

## 1. In the browser

Open the verifier at https://jeloercc.github.io/SeBrain/verify/ and drop the APK on it. It computes the SHA-256 in your browser (Web Crypto) and compares it with the published value. The file never leaves your computer, and the page makes no network requests.

## 2. On Android

Use **AppVerifier**, an open-source app that shows the signing certificate of any installed app or APK:

1. Install AppVerifier from [Accrescent](https://accrescent.app/) (recommended by its author) or from its [GitHub releases](https://github.com/soupslurpr/AppVerifier/releases). Check AppVerifier's own certificate as its README explains.
2. Share SeBrain (the installed app, or the downloaded APK) to AppVerifier.
3. Compare the SHA-256 it shows with `6e9367f8…a201bf` above. Package name must be `com.sebrain.app`.

Android also protects you after the first install: an update to SeBrain installs only if it is signed with the same certificate. If Android refuses an update with "App not installed" or a signature conflict, do not uninstall SeBrain to force it (that deletes your vault): the update was not signed by the author.

## 3. On a computer (command line)

APK hash (macOS and Linux; on Windows use `certutil -hashfile sebrain-0.1.0-arm64-v8a.apk SHA256`):

```sh
shasum -a 256 sebrain-0.1.0-arm64-v8a.apk
# a7ff4f8f51bf69d1d23651d1955bd53a9b163176714995300766bb4aba53c64c  sebrain-0.1.0-arm64-v8a.apk
```

Or, with `SHA256SUMS` from the release page in the same folder as the APK:

```sh
shasum -a 256 -c SHA256SUMS
# sebrain-0.1.0-arm64-v8a.apk: OK
```

Signing certificate, with `apksigner` from the Android SDK build tools:

```sh
apksigner verify --print-certs sebrain-0.1.0-arm64-v8a.apk
# Signer #1 certificate SHA-256 digest: 6e9367f802e17fcfa7c41dc86fbfabe1d018af07c4aa653bd0a858df0fa201bf
```

`apksigner verify` with no error also confirms the signature covers the whole file.
