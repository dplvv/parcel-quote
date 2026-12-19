"""Check resolved Maven dependencies, including test scope, against OSV."""

import json
import subprocess
from pathlib import Path

ENDPOINT = "https://api.osv.dev/v1/querybatch"


def walk(node, depth=1):
    for dep in node.get("children", []):
        yield {
            "name": dep["groupId"] + ":" + dep["artifactId"],
            "version": dep["version"],
            "scope": dep["scope"],
            "kind": "direct" if depth == 1 else "transitive",
        }
        yield from walk(dep, depth + 1)


def main():
    tree = json.loads(Path("target/dependencies.json").read_text(encoding="utf-8"))
    deps = list(walk(tree))
    direct = sum(dep["kind"] == "direct" for dep in deps)
    if not 0 < direct < len(deps):
        raise SystemExit("Expected both direct and transitive dependencies")

    queries = [
        {"package": {"ecosystem": "Maven", "name": dep["name"]}, "version": dep["version"]}
        for dep in deps
    ]
    response = subprocess.run(
        ["curl", "-fsS", "--retry", "3", "--retry-all-errors", "--max-time", "30",
         "-H", "Content-Type: application/json", "--data-binary", "@-", ENDPOINT],
        input=json.dumps({"queries": queries}), text=True, stdout=subprocess.PIPE, check=True,
    )
    results = json.loads(response.stdout)["results"]
    if not isinstance(results, list) or len(results) != len(deps):
        raise SystemExit("Incomplete OSV response")

    for dep, result in zip(deps, results):
        # OSV returns {} for an unaffected version. Do not silently accept errors or partial pages.
        if not isinstance(result, dict) or set(result) - {"vulns"}:
            raise SystemExit("Unexpected or incomplete OSV result")
        advisories = result.get("vulns", [])
        if not isinstance(advisories, list):
            raise SystemExit("Invalid OSV advisory list")
        dep["advisories"] = [v["id"] for v in advisories]

    affected = sum(bool(dep["advisories"]) for dep in deps)
    report = {"source": ENDPOINT, "direct": direct, "transitive": len(deps) - direct,
              "affected": affected, "dependencies": deps}
    path = Path("reports/sca.json")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(f"OSV: {direct} direct, {len(deps) - direct} transitive, {affected} affected. See {path}")
    return 1 if affected else 0


if __name__ == "__main__":
    raise SystemExit(main())
