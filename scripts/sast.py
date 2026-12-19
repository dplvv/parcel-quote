"""Check CodeQL's SARIF output. An empty analysis must never pass."""
import json
from pathlib import Path

runs = []
for path in Path("reports/codeql").glob("*.sarif"):
    runs.extend(json.loads(path.read_text(encoding="utf-8"))["runs"])
if not runs or not any(run["tool"]["driver"]["name"] == "CodeQL" for run in runs):
    raise SystemExit("CodeQL did not produce a SARIF report")
if any(not item.get("executionSuccessful", False) for run in runs for item in run.get("invocations", [])):
    raise SystemExit("Incomplete CodeQL analysis")
alerts = [result for run in runs for result in run["results"]]
print(f"CodeQL Java security-extended: {len(alerts)} alerts")
if alerts:
    raise SystemExit("Review findings in the codeql artifact")
