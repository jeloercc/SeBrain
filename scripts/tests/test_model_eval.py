# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 julian M

"""Exercise the model runner with a simulated debug device and small model fixtures."""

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
    "shell -T run-as com.sebrain.app.debug "*)
        if [ "$TRUNCATE" = yes ]; then head -c 1 > "$RECEIPT.part"; else cat > "$RECEIPT.part"; fi ;;
    "shell run-as com.sebrain.app.debug stat -c %s "*)
        case "$7" in
            *.part) wc -c < "$RECEIPT.part" | tr -d '[:space:]' ;;
            *) echo "${CACHED_BYTES:-missing}" ;;
        esac ;;
    "shell run-as com.sebrain.app.debug mv "*) basename "$6" >> "$RECEIPT" ;;
    "shell am instrument "*) echo "${EVAL_RESULT:-OK (1 test)}" ;;
    "shell settings get "*) echo 60000 ;;
esac
"""


class ModelEvalTest(unittest.TestCase):
    def exercise(self, chat, embedding, *overrides, result="OK (1 test)", cached_bytes="missing", truncate=False):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "scripts").mkdir()
            shutil.copy(SCRIPTS / "run-model-eval.sh", root / "scripts")
            models = root / "tools/models"
            models.mkdir(parents=True)
            for name in (CPU, NPU, SMALL, LARGE, TENSOR):
                (models / name).write_bytes(b"fixture")
            bin_dir = root / "platform-tools"
            bin_dir.mkdir()
            for path, content in (
                (root / "gradlew", "#!/bin/sh\nexit 0\n"),
                (bin_dir / "sleep", "#!/bin/sh\nexit 0\n"),
                (bin_dir / "adb", ADB),
            ):
                path.write_text(content)
                path.chmod(0o755)
            (root / "local.properties").write_text(f"sdk.dir={root}\n")
            receipt = root / "copies"
            receipt.touch()
            run = subprocess.run(
                ["sh", root / "scripts/run-model-eval.sh", "TrustEvalTest", "fixture", *overrides],
                env={
                    **os.environ,
                    "PATH": f"{bin_dir}:{os.environ['PATH']}",
                    "CHAT": chat, "EMBED": embedding, "RECEIPT": str(receipt),
                    "EVAL_RESULT": result, "CACHED_BYTES": cached_bytes, "TRUNCATE": "yes" if truncate else "no",
                },
                capture_output=True, text=True, timeout=30,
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

    def test_skipped_evaluation_fails_even_if_junit_prints_ok(self):
        run, _ = self.exercise(SMALL, CPU, result="INSTRUMENTATION_STATUS_CODE: -4\nOK (1 test)")
        self.assertNotEqual(run.returncode, 0)

    def test_invalid_override_stops_before_any_transfer(self):
        run, copied = self.exercise(SMALL, CPU, "other/weights.litertlm")
        self.assertNotEqual(run.returncode, 0)
        self.assertEqual(copied, [])

    def test_complete_files_are_reused_and_truncated_files_replaced(self):
        for size, expected in (("7", []), ("3", [CPU, SMALL])):
            with self.subTest(cached_bytes=size):
                run, copied = self.exercise(SMALL, CPU, cached_bytes=size)
                self.assertEqual(run.returncode, 0, run.stdout + run.stderr)
                self.assertEqual(copied, expected)

    def test_incomplete_transfer_is_never_published_as_a_model(self):
        run, copied = self.exercise(SMALL, CPU, truncate=True)
        self.assertNotEqual(run.returncode, 0)
        self.assertEqual(copied, [])

    def test_quality_gate_forwards_only_the_requested_models_and_rejects_incomplete_runs(self):
        with tempfile.TemporaryDirectory() as directory:
            scripts = Path(directory) / "scripts"
            scripts.mkdir()
            shutil.copy(SCRIPTS / "quality-gate.sh", scripts)
            (scripts / "run-trust-eval.sh").write_text(
                'echo "$*" >> "$CALLS"\necho "eval trust found=22/22 cited=22/22 honest=5/5 general=6/6"\n'
            )
            (scripts / "run-model-eval.sh").write_text(
                'echo "$*" >> "$CALLS"\necho "eval tools right=15/15"\nexit "$TOOL_STATUS"\n'
            )
            calls = scripts / "calls"
            for args, status in (([], 0), ([LARGE], 0), ([], 1)):
                with self.subTest(args=args, status=status):
                    calls.write_text("")
                    run = subprocess.run(
                        ["sh", scripts / "quality-gate.sh", "fixture", *args],
                        env={**os.environ, "CALLS": str(calls), "TOOL_STATUS": str(status)},
                        capture_output=True, text=True, timeout=30,
                    )
                    self.assertEqual(run.returncode, status, run.stdout + run.stderr)
                    forwarded = " ".join(["fixture", *args])
                    self.assertEqual(calls.read_text().splitlines(), [forwarded, "ToolCallEvalTest " + forwarded])


if __name__ == "__main__":
    unittest.main()
