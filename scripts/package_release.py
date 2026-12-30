#!/usr/bin/env python3
"""Build and sign the shareable GitHub APK without putting passwords in arguments."""
import argparse
import getpass
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys

from fetch_store_artifacts import verify_signing_input
from sign_apk import BUILD_TOOLS, LINEAGE, read_badging, sign_release

ROOT = Path(__file__).resolve().parents[1]


def run(args, **kwargs):
    return subprocess.run(args, check=True, cwd=ROOT, **kwargs)


def enforce_release_policy(unsigned, aapt, built_locally, runner=run):
    """Apply the CI dependency and final-manifest policy before any credential is requested.

    Mirrors the "Collect POM licenses and verify final APK manifest" step of
    .github/workflows/android.yml. Dependency rejection needs the resolved graph, which
    only a local build produces; hosted inputs were already collected by CI, so their
    final manifest is re-verified here. Raises CalledProcessError on any violation.
    """
    output = ROOT / "app/build/store-inventory/github"
    inventory = [sys.executable, str(ROOT / "scripts/store_inventory.py")]
    if built_locally:
        runner(inventory + ["collect", "--dependencies", str(output / "dependencies.json"), "--output", str(output)])
    runner(inventory + ["verify", "--channel", "github", "--apk", str(unsigned),
                        "--aapt", str(aapt), "--output", str(output)])


def require_clean_source(parser):
    """Bind the receipt to a clean revision, including the wrapper we execute."""
    commit = run(["git", "rev-parse", "HEAD"], capture_output=True, text=True).stdout.strip()
    inputs = ["app", "gradle", "gradlew", "gradlew.bat", "scripts", "signing",
              "build.gradle.kts", "settings.gradle.kts", "gradle.properties"]
    changed = run(["git", "status", "--porcelain", "--untracked-files=all", "--", *inputs],
                  capture_output=True, text=True).stdout
    if changed:
        parser.error("Commit source and packaging changes before building a release")
    return commit


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--skip-build", action="store_true", help="Sign the already built release APK")
    parser.add_argument("--unsigned-apk", type=Path, help="Verified hosted GitHub APK (requires --skip-build)")
    parser.add_argument("--build-receipt", type=Path, help="Input receipt from fetch_store_artifacts.py (required with --skip-build)")
    parser.add_argument("--password-secret", help="Bitwarden secret ID, read through bjs-bws on bjslab")
    parser.add_argument("--output-dir", type=Path, default=ROOT / "dist")
    args = parser.parse_args()
    args.output_dir = args.output_dir.expanduser().resolve()
    sdk = Path(os.environ.get("ANDROID_SDK_ROOT", "/usr/lib/android-sdk")).expanduser().resolve()
    build_tools = sdk / "build-tools" / BUILD_TOOLS
    for tool in ("apksigner", "aapt"):
        if not (build_tools / tool).is_file():
            parser.error(f"Install Android build-tools {BUILD_TOOLS} in {sdk}")
    signing = Path(os.environ.get("SPEEDBREAKER_SIGNING_DIR", str(Path.home() / ".local/share/speedbreaker-signing"))).expanduser().resolve()
    release_key = signing / "release.jks"
    legacy_key = Path(os.environ.get("SPEEDBREAKER_LEGACY_KEYSTORE", str(Path.home() / ".android/debug.keystore"))).expanduser().resolve()
    if not all(path.is_file() for path in (release_key, legacy_key, LINEAGE)):
        parser.error("Restore the original release and legacy keys before signing; never generate replacements for an update")
    commit = require_clean_source(parser)
    tree = run(["git", "rev-parse", f"{commit}^{{tree}}"], capture_output=True, text=True).stdout.strip()
    if (args.unsigned_apk or args.build_receipt) and not args.skip_build:
        parser.error("Hosted inputs require --skip-build")
    if args.skip_build and not (args.unsigned_apk and args.build_receipt):
        parser.error("--skip-build requires --unsigned-apk and --build-receipt; fetch verified CI inputs first")
    if not args.skip_build:
        run([str(ROOT / "gradlew"), ":app:assembleGithubRelease", ":app:inventoryGithubRelease", "--no-daemon", "--no-configuration-cache", "--max-workers=1", "-Dorg.gradle.jvmargs=-Xmx1g -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8"])
    unsigned = args.unsigned_apk.expanduser().resolve() if args.unsigned_apk else ROOT / "app/build/outputs/apk/github/release/app-github-release-unsigned.apk"
    if not unsigned.is_file():
        parser.error("GitHub release APK missing; run assembleGithubRelease first")
    build_receipt = None
    if args.skip_build:
        build_receipt = json.loads(args.build_receipt.read_text())
        expected = {"repository": "beejsbj/speedbreaker", "source_commit": commit,
                    "source_tree": tree, "channel": "github", "kind": "apk",
                    "input_sha256": hashlib.sha256(unsigned.read_bytes()).hexdigest()}
        if any(build_receipt.get(key) != value for key, value in expected.items()):
            parser.error("Hosted input receipt does not match this committed source and APK")
        try:
            build_receipt = verify_signing_input(build_receipt, unsigned, commit, tree)
        except (ValueError, KeyError, TypeError) as error:
            parser.error(f"Hosted signing input rejected: {error}")
    try:
        package = read_badging(build_tools / "aapt", unsigned, run)
    except ValueError as error:
        parser.error(str(error))
    enforce_release_policy(unsigned, build_tools / "aapt", not args.skip_build)
    if require_clean_source(parser) != commit:
        parser.error("Source revision changed during release preparation")
    password = os.environ.get("SPEEDBREAKER_RELEASE_PASSWORD")
    if not password and args.password_secret:
        response = run(["bjs-bws", "secret", "get", args.password_secret], capture_output=True, text=True)
        password = json.loads(response.stdout)["value"]
    if not password:
        password = getpass.getpass("Release keystore password: ")
    env = os.environ.copy()
    env["SPEEDBREAKER_RELEASE_PASSWORD"] = password
    try:
        output, digest = sign_release(build_tools / "apksigner", unsigned, args.output_dir, package, commit, tree,
                                      legacy_key, release_key, build_receipt=build_receipt, env=env, runner=run)
    except ValueError as error:
        parser.error(str(error))
    print(f"Share: {output}\nSHA-256: {digest}")


if __name__ == "__main__":
    try:
        main()
    except subprocess.CalledProcessError:
        print("Release command failed; credential-bearing output suppressed.", file=sys.stderr)
        sys.exit(1)
