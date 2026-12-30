"""Build the candidate's debug APK using the tasks registered by that revision."""
from pathlib import Path
import subprocess


def select_candidate(tasks):
    names = {line.split()[0] for line in tasks.splitlines() if line.strip()}
    if "assembleCommunityDebug" in names:
        return "assembleCommunityDebug", "community/debug/app-community-debug.apk"
    if "assembleDebug" in names:
        return "assembleDebug", "debug/app-debug.apk"
    raise ValueError("No supported debug task in the candidate app")


def build(source):
    flags = ["--no-daemon", "--no-configuration-cache", "--max-workers=2", "--console=plain"]
    tasks = subprocess.check_output(["./gradlew", ":app:tasks", "--all", *flags], cwd=source, text=True)
    task, relative = select_candidate(tasks)
    subprocess.run(["./gradlew", f":app:{task}", *flags], cwd=source, check=True)
    apk = source / "app/build/outputs/apk" / relative
    if not apk.is_file():
        raise FileNotFoundError(apk)
    return apk


if __name__ == "__main__":
    import os

    apk = build(Path("source-app"))
    with open(os.environ["GITHUB_OUTPUT"], "a") as output:
        print(f"apk={apk}", file=output)
