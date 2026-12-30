"""The local release path must enforce the CI policy before it can ask for a credential."""
import importlib.util
import os
from pathlib import Path
import subprocess
import sys
import unittest
from unittest.mock import patch

SCRIPTS = Path(__file__).parents[1]
sys.path.insert(0, str(SCRIPTS))
SPEC = importlib.util.spec_from_file_location('package_release', SCRIPTS / 'package_release.py')
release = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(release)


class ReleasePolicyTest(unittest.TestCase):
    def test_local_build_collects_dependencies_then_verifies_manifest(self):
        calls = []
        release.enforce_release_policy(Path('a.apk'), Path('aapt'), True, runner=lambda c, **k: calls.append(c))
        self.assertEqual([c[2] for c in calls], ['collect', 'verify'])
        self.assertIn('--dependencies', calls[0])
        self.assertEqual(calls[1][calls[1].index('--channel') + 1], 'github')

    def test_hosted_input_only_verifies_final_manifest(self):
        calls = []
        release.enforce_release_policy(Path('a.apk'), Path('aapt'), False, runner=lambda c, **k: calls.append(c))
        self.assertEqual([c[2] for c in calls], ['verify'])

    def test_violation_propagates(self):
        def reject(command, **kwargs):
            raise subprocess.CalledProcessError(1, command)
        with self.assertRaises(subprocess.CalledProcessError):
            release.enforce_release_policy(Path('a.apk'), Path('aapt'), True, runner=reject)

    def test_policy_runs_before_password_prompt(self):
        source = (SCRIPTS / 'package_release.py').read_text()
        main = source[source.index('def main'):]
        self.assertLess(main.index('enforce_release_policy('), main.index('getpass.getpass'))
        self.assertLess(main.index('enforce_release_policy('), main.index('SPEEDBREAKER_RELEASE_PASSWORD'))


class ReleaseSourceTest(unittest.TestCase):
    def setUp(self):
        import tempfile

        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.enterContext(patch.object(release, "ROOT", self.root))
        # Hooks can export an absolute index or worktree outside this temporary repo.
        env = {k: v for k, v in os.environ.items() if not k.startswith("GIT_")}
        env.update(GIT_CONFIG_NOSYSTEM="1", GIT_CONFIG_GLOBAL=os.devnull)
        self.enterContext(patch.dict(os.environ, env, clear=True))
        release.run(["git", "init", "-q"])
        for name in ("gradlew", "gradlew.bat"):
            (self.root / name).write_text("original")
        self.commit()

    def commit(self):
        release.run(["git", "add", "."])
        release.run(["git", "-c", "user.name=Test", "-c", "user.email=test@example.org",
                     "commit", "-qm", "fixture"])

    def test_dirty_wrappers_stop_before_build(self):
        for name in ("gradlew", "gradlew.bat"):
            with self.subTest(name=name):
                (self.root / name).write_text("changed")
                if name.endswith(".bat"):
                    release.run(["git", "add", name])
                self.check_rejected("Commit source", expect_build=False)
                self.commit()

    def test_build_changes_stop_before_credentials(self):
        def dirty():
            (self.root / "gradlew").write_text("changed")

        self.check_rejected("Commit source", build=dirty)

        # Start clean again, then commit a change during the simulated build.
        self.commit()

        def change_revision():
            (self.root / "gradlew").write_text("new revision")
            self.commit()

        self.check_rejected("Source revision changed", build=change_revision)

    def check_rejected(self, message, build=None, expect_build=True):
        original_run = release.run
        builds = []

        def simulate(args, **kwargs):
            if args[0] == "git":
                return original_run(args, **kwargs)
            self.assertEqual(args[0], str(self.root / "gradlew"))
            builds.append(args)
            if build:
                build()

        with (patch.object(sys, "argv", ["package_release.py"]),
              patch.object(Path, "is_file", return_value=True),
              patch.object(release, "run", side_effect=simulate),
              patch.object(release, "read_badging"),
              patch.object(release, "enforce_release_policy"),
              patch.object(release.getpass, "getpass", side_effect=AssertionError),
              patch.object(release, "sign_release", side_effect=AssertionError),
              patch.object(sys, "stderr") as stderr,
              self.assertRaises(SystemExit)):
            release.main()
        self.assertIn(message, str(stderr.write.call_args_list))
        self.assertEqual(len(builds), int(expect_build))
