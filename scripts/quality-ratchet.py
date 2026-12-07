#!/usr/bin/env python3
"""Compares the local SonarQube's maintainability measures with their committed baseline (ADR-54).

Reads the answer of SonarQube's api/measures/component from standard input. The compared measures are better when lower
and do not grow with the size of the code: the maintainability rating (1 = A ... 5 = E), the technical debt ratio, and
the density of duplicated lines. The cognitive complexity and the lines of code are printed only. Every method over the
cognitive complexity limit is already an open issue (java:S3776), which fails the analysis by itself.

Exit codes: 0 no measure got worse and the baseline is current; 1 a measure got worse (fix it, or update the baseline
and state the reason in the changeset), or one got better or is new (the new baseline is written: commit it).

Usage: scripts/quality-ratchet.py <baseline.json> < measures.json
"""
import json
import os
import sys
from decimal import Decimal, ROUND_HALF_UP

COMPARED = ("sqale_rating", "sqale_debt_ratio", "duplicated_lines_density")
PRINTED = ("cognitive_complexity", "ncloc")


def rounded(value):
    return Decimal(str(value)).quantize(Decimal("0.001"), rounding=ROUND_HALF_UP)


def main(baseline_path):
    measures = {m["metric"]: float(m["value"]) for m in json.load(sys.stdin)["component"]["measures"]}
    try:
        with open(baseline_path, encoding="utf-8") as file:
            baseline = json.load(file)
    except FileNotFoundError:
        baseline = {}
    print("== Maintainability (ADR-54): compared * ==")
    worse, changed = [], False
    for name in COMPARED:
        current = rounded(measures[name])
        committed = baseline.get(name)
        print(f"*{name}: {current} (baseline {committed if committed is not None else 'none'})")
        if committed is None or current < rounded(committed):
            changed = True
        elif current > rounded(committed):
            worse.append(f"{name}: {rounded(committed)} -> {current}")
    for name in PRINTED:
        if name in measures:
            print(f"{name}: {rounded(measures[name])}")
    if worse:
        print("ADR-54: worse: " + "; ".join(worse) + f"; improve it, or update {baseline_path} and state the reason "
              "in the changeset's ## Acceptance Evidence")
        return 1
    if changed:
        os.makedirs(os.path.dirname(os.path.abspath(baseline_path)), exist_ok=True)
        with open(baseline_path, "w", encoding="utf-8") as file:
            json.dump({name: float(rounded(measures[name])) for name in COMPARED}, file, indent=2, sort_keys=True)
            file.write("\n")
        print(f"ADR-54: a measure improved or is new; the new baseline is written to {baseline_path}: commit it")
        return 1
    return 0


if __name__ == "__main__":
    if len(sys.argv) != 2:
        print(__doc__.strip().splitlines()[-1], file=sys.stderr)
        sys.exit(2)
    sys.exit(main(sys.argv[1]))
