# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 julian M

"""Exercise the model runner with a simulated debug device and empty model fixtures."""

import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

SCRIPTS = Path(__file__).resolve().parents[1]
CPU = "embeddinggemma-2-text-270m.litertlm"
NPU = "embeddinggemma-2-text-270m_Google_Tensor_G5.litertlm"
SMALL = "gemma-4-E2B-it-Uncensored-MAX.litertlm"
LARGE = "gemma-4-E4B-it-abliterated.litertlm"
TENSOR = "gemma-4-E2B-it_Google_Tensor_G5.litertlm"

ADB = """#!/bin/sh
shift 2
case "$*" in
    *DeviceModelProfileTest*)
        printf '%s\\n' "INSTRUMENTATION_RESULT: chat=$CHAT" "INSTRUMENTATION_RESULT: embedding=$EMBED" 'OK (1 test)'
        ;;
    "shell run-as com.sebrain.app.debug ls "*) exit 1 ;;
    "push "*) basename "$2" >> "$RECEIPT" ;;
    "shell am instrument "*) echo "${EVAL_RESULT:-OK (1 test)}" ;;
    "shell settings get "*) echo 60000 ;;
esac
"""


class ModelEvalTest(unittest.TestCase):
    def exercise(self, chat, embedding, *overrides, result="OK (1 test)"):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "scripts").mkdir()
            shutil.copy(SCRIPTS / "run-model-eval.sh", root / "scripts")
            models = root / "tools/models"
            models.mkdir(parents=True)
            for name in (CPU, NPU, SMALL, LARGE, TENSOR):
                (models / name).touch()
            bin_dir = root / "platform-tools"
            bin_dir.mkdir()
            for path, content in ((root / "gradlew", "#!/bin/sh\nexit 0\n"),
                                  (bin_dir / "sleep", "#!/bin/sh\nexit 0\n"), (bin_dir / "adb", ADB)):
                path.write_text(content)
                path.chmod(0o755)
            (root / "local.properties").write_text(f"sdk.dir={root}\n")
            receipt = root / "copies"
            receipt.touch()
            run = subprocess.run(
                ["sh", root / "scripts/run-model-eval.sh", "TrustEvalTest", "fixture", *overrides],
                env={**os.environ, "PATH": f"{bin_dir}:{os.environ['PATH']}", "CHAT": chat,
                     "EMBED": embedding, "RECEIPT": str(receipt), "EVAL_RESULT": result},
                capture_output=True, text=True, timeout=10,
            )
            return run, receipt.read_text().splitlines()

    def test_copies_the_recommended_files(self):
        for chat, embedding in ((TENSOR, NPU), (SMALL, CPU), (LARGE, CPU)):
            with self.subTest(chat=chat):
                run, copied = self.exercise(chat, embedding)
                self.assertEqual(run.returncode, 0, run.stdout + run.stderr)
                self.assertEqual(copied, [embedding, chat])

    def test_explicit_chat_models_keep_the_device_embedding(self):
        run, copied = self.exercise(LARGE, CPU, SMALL, LARGE)
        self.assertEqual(run.returncode, 0, run.stdout + run.stderr)
        self.assertEqual(copied, [CPU, SMALL, LARGE])

    def test_missing_device_recommendation_stops_before_copy(self):
        run, copied = self.exercise(SMALL, "")
        self.assertNotEqual(run.returncode, 0)
        self.assertEqual(copied, [])

    def test_failed_instrumentation_fails_the_run(self):
        run, _ = self.exercise(TENSOR, NPU, TENSOR, result="FAILURES!!!")
        self.assertNotEqual(run.returncode, 0)


if __name__ == "__main__":
    unittest.main()
