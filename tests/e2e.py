"""Exercise the running Parcel Quote container and export JUnit XML."""

import argparse
import http.client
import json
import time
import xml.etree.ElementTree as ET
from pathlib import Path
from urllib.parse import urlsplit


# Each row is (zone, grams, expected rubles). None means a rejected quote.
SCENARIOS = {
    "compare_zones": [("local", 1250, 260), ("regional", 1250, 390)],
    "add_one_gram": [("local", 500, 180), ("local", 501, 220)],
    "correct_zero": [("local", 0, None), ("local", 1, 180)],
    "reduce_overweight": [("regional", 30001, None), ("regional", 30000, 4095)],
}
REQUEST_ERRORS = (OSError, http.client.HTTPException, ValueError, AssertionError)


def get(host, path, status, timeout=5):
    connection = http.client.HTTPConnection(host, timeout=timeout)
    try:
        connection.request("GET", path)
        response = connection.getresponse()
        if response.status != status:
            raise AssertionError(f"{path} expected HTTP {status}, got {response.status}")
        if response.headers.get_content_type() != "application/json":
            raise AssertionError(f"{path} expected application/json")
        return json.loads(response.read())
    finally:
        connection.close()


def wait_ready(host):
    deadline = time.monotonic() + 45
    last_error = "timeout"
    while (remaining := deadline - time.monotonic()) > 0:
        try:
            if get(host, "/health", 200, timeout=min(2, remaining)) != {"status": "ok"}:
                raise AssertionError("Unexpected /health JSON")
            return
        except REQUEST_ERRORS as exc:
            last_error = str(exc)
            time.sleep(max(0, min(0.5, deadline - time.monotonic())))
    raise AssertionError(f"Service not ready after 45s ({last_error})")


def quote(host, zone, grams, rubles):
    path = f"/quote?zone={zone}&grams={grams}"
    if rubles is None:
        body = get(host, path, 400)
        if (not isinstance(body, dict) or set(body) != {"error"}
                or not isinstance(body["error"], str) or not body["error"].strip()):
            raise AssertionError(f"{path} expected an error message without a price")
        print(f"  {path} -> HTTP 400, rejected")
    else:
        body = get(host, path, 200)
        expected = {"zone": zone, "grams": grams, "rubles": rubles}
        if body != expected or type(body["grams"]) is not int or type(body["rubles"]) is not int:
            raise AssertionError(f"{path} expected {expected}")
        print(f"  {path} -> HTTP 200, {rubles} RUB")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("base_url")
    parser.add_argument("--report", type=Path, default=Path("reports/e2e.xml"))
    args = parser.parse_args()
    url = urlsplit(args.base_url)
    if (url.scheme != "http" or not url.hostname or url.username is not None
            or url.path.rstrip("/") or url.query or url.fragment):
        parser.error("Expected an HTTP origin such as http://127.0.0.1:18080")

    suite = ET.Element("testsuite", name="ParcelQuoteE2E", errors="0")
    started = time.monotonic()
    for name in ("readiness", *SCENARIOS):
        case = ET.SubElement(suite, "testcase", classname="ParcelQuoteE2E", name=name)
        begin = time.monotonic()
        try:
            if name == "readiness":
                wait_ready(url.netloc)
            else:
                for step in SCENARIOS[name]:
                    quote(url.netloc, *step)
            print(f"PASS {name}")
        except REQUEST_ERRORS as exc:
            print(f"FAIL {name} ({exc})")
            ET.SubElement(case, "failure", type=type(exc).__name__, message=str(exc))
            if name == "readiness":
                break
        finally:
            case.set("time", f"{time.monotonic() - begin:.3f}")

    failures = len(suite.findall("testcase/failure"))
    suite.set("tests", str(len(suite)))
    suite.set("failures", str(failures))
    suite.set("time", f"{time.monotonic() - started:.3f}")
    args.report.parent.mkdir(parents=True, exist_ok=True)
    ET.ElementTree(suite).write(args.report, encoding="utf-8", xml_declaration=True)
    print(f"{len(suite)} checks, {failures} failed. Report: {args.report}")
    return 1 if failures else 0


if __name__ == "__main__":
    raise SystemExit(main())
