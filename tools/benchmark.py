#!/usr/bin/env python3
"""Compares unmodified Minecraft, Cornea without Pupil, and Cornea with Pupil. Opens one game at a time.

Usage: tools/benchmark.py ROUNDS OUTPUT_FOLDER [PACK.zip ...]
The packs have to be in run/benchmark/shaderpacks. Don't use the computer while it runs.
"""
import json
import os
import shutil
import statistics
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RUN = os.path.join(ROOT, "run", "benchmark")
WORLD = os.path.join(RUN, "saves", "benchmark")
READY_WORLD = os.path.join(RUN, "benchmark-world")
SETUPS = ["minecraft", "pupil-off", "pupil"]
# More Gradle arguments, for example BENCHMARK_ARGS=-PbenchmarkSize=640x360
EXTRA = os.environ.get("BENCHMARK_ARGS", "").split()


def play(setup, output="", packs="off"):
    gradlew = "gradlew.bat" if os.name == "nt" else "./gradlew"
    log = os.path.join(RUN, "last-run.log")
    with open(log, "w") as file:
        subprocess.run([gradlew if os.name != "nt" else os.path.join(ROOT, gradlew), "runBenchmark", "-PbenchmarkSetup=" + setup,
                        "-PbenchmarkOutput=" + output, "-PbenchmarkPacks=" + packs] + EXTRA, cwd=ROOT, stdout=file, stderr=file)
    if output and not os.path.exists(output):
        sys.exit("No result, see " + log)


def main():
    rounds, folder, packs = int(sys.argv[1]), os.path.abspath(sys.argv[2]), sys.argv[3:]
    os.makedirs(folder, exist_ok=True)
    os.makedirs(RUN, exist_ok=True)

    if not os.path.isdir(READY_WORLD):
        shutil.rmtree(WORLD, ignore_errors=True)
        play("minecraft")
        shutil.copytree(WORLD, READY_WORLD)

    results = []
    for number in range(rounds):
        # The other way round every second time, so that heat and the like don't favor one of them
        for setup in SETUPS if number % 2 == 0 else reversed(SETUPS):
            shutil.rmtree(WORLD, ignore_errors=True)
            shutil.copytree(READY_WORLD, WORLD)
            output = os.path.join(folder, f"{setup}_{number + 1}.json")
            play(setup, output, ",".join(["off"] + packs))
            with open(output) as file:
                results += json.load(file)["results"]
            print("done:", os.path.basename(output), flush=True)

    groups = {}
    for result in results:
        groups.setdefault((result["pack"], result["scene"], result["setup"]), []).append(result)
    for (pack, scene, setup), runs in sorted(groups.items()):
        values = {key: [run[key] for run in runs] for key in runs[0] if isinstance(runs[0][key], (int, float))}
        print(f"{pack:36} {scene:6} {setup:10}", "  ".join(
            f"{key}={statistics.mean(value):.1f} ({min(value):.1f}-{max(value):.1f})" for key, value in values.items() if key != "frames"))


main()
