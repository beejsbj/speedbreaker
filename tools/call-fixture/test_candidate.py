from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

from build_candidate import build, select_candidate


class CandidateTest(unittest.TestCase):
    def test_pre_flavor_and_current_outputs(self):
        for tasks, task, apk in [
            ("assembleDebug - Debug build", "assembleDebug", "debug/app-debug.apk"),
            ("assembleDebug\nassembleCommunityDebug - Community debug\nassemblePlayDebug",
             "assembleCommunityDebug", "community/debug/app-community-debug.apk"),
        ]:
            with (self.subTest(task=task), tempfile.TemporaryDirectory() as directory,
                  patch("subprocess.check_output", return_value=tasks),
                  patch("subprocess.run") as run):
                source = Path(directory)
                expected = source / "app/build/outputs/apk" / apk
                expected.parent.mkdir(parents=True)
                expected.touch()
                self.assertEqual(build(source), expected)
                self.assertEqual(run.call_args.args[0][1], f":app:{task}")
                self.assertTrue(run.call_args.kwargs["check"])

    def test_other_tasks_do_not_match(self):
        with self.assertRaises(ValueError):
            select_candidate("assembleCommunityDebugAndroidTest\nassembleDebugUnitTest")

    def test_no_fallback_on_build_failure(self):
        with (patch("subprocess.check_output", return_value="assembleDebug\nassembleCommunityDebug"),
              patch("subprocess.run", side_effect=subprocess.CalledProcessError(1, "gradlew")) as run,
              self.assertRaises(subprocess.CalledProcessError)):
            build(Path("source-app"))
        run.assert_called_once()

    def test_missing_apk_stops_before_emulator(self):
        with (tempfile.TemporaryDirectory() as directory,
              patch("subprocess.check_output", return_value="assembleDebug"),
              patch("subprocess.run"), self.assertRaises(FileNotFoundError)):
            build(Path(directory))
