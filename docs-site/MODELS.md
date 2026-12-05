# Install the on-device models

Notes and word search work as soon as you install SeBrain. ASK needs a chat model. Search by meaning uses a separate, optional embedding model. The APK includes neither model.

| Purpose | File for Pixel 10 (Tensor G5) | Download |
| --- | --- | --- |
| Chat and capture suggestions | `gemma-4-E2B-it_Google_Tensor_G5.litertlm` (about 3.2 GB) | [Gemma 4 E2B files](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/tree/main) |
| Search by meaning | `embeddinggemma-2-text-270m_Google_Tensor_G5.litertlm` (about 170 MB) | [EmbeddingGemma files](https://huggingface.co/litert-community/embeddinggemma-2-text-270m-litert-lm/tree/main) |

## Download in SeBrain

Open **Models**, select the Tensor G5 build and download it. The app verifies the file’s SHA-256 before using it. Allow about 4 GB of free space for the chat model.

## Import a file

1. Download the file above and place it somewhere the Android file picker can access.
2. Open **ASK → Import from file** for the chat model. You can also import models from **Profile → Device & models**.
3. Select the file and let SeBrain verify it. Once installed, the local assistant works offline.

To check the APK itself, see the [download verification guide](VERIFY.md).
