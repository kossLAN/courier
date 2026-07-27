#!/usr/bin/env python3
"""Fail when a Macrobenchmark startup median exceeds the configured budget."""

import argparse
import json
from pathlib import Path
from typing import Any


METRIC = "timeToInitialDisplayMs"


def medians(node: Any) -> list[float]:
    """Collect TTID medians from the Android Benchmark JSON tree."""
    found: list[float] = []
    if isinstance(node, dict):
        metric = node.get(METRIC)
        if isinstance(metric, dict) and isinstance(metric.get("median"), (int, float)):
            found.append(float(metric["median"]))
        for value in node.values():
            found.extend(medians(value))
    elif isinstance(node, list):
        for value in node:
            found.extend(medians(value))
    return found


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("reports", nargs="+", type=Path)
    parser.add_argument("--budget-ms", type=float, default=1500.0)
    arguments = parser.parse_args()
    measured: list[float] = []
    for report in arguments.reports:
        with report.open(encoding="utf-8") as source:
            measured.extend(medians(json.load(source)))
    if not measured:
        parser.error(f"no {METRIC} median found in benchmark reports")
    slowest = max(measured)
    print(f"Cold-start median: {slowest:.1f} ms (budget {arguments.budget_ms:.1f} ms)")
    return 1 if slowest > arguments.budget_ms else 0


if __name__ == "__main__":
    raise SystemExit(main())
