import unittest

from verify_benchmark_budget import medians


class VerifyBenchmarkBudgetTest(unittest.TestCase):
    def test_extracts_startup_medians_without_accepting_unrelated_metrics(self) -> None:
        report = {
            "benchmarks": [
                {
                    "metrics": {
                        "timeToInitialDisplayMs": {"median": 812.5},
                        "frameDurationCpuMs": {"median": 2000.0},
                    }
                }
            ]
        }

        self.assertEqual([812.5], medians(report))


if __name__ == "__main__":
    unittest.main()
