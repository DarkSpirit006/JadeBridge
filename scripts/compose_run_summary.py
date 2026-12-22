#!/usr/bin/env python3
"""Compose the C9 run-summary evidence page from the actual per-cell result files.

Fail-closed: missing or mismatched inputs exit 1 with a reason on stderr.
Inputs (environment):
  SMOKE_RESULTS_DIR  directory with 40 smoke-result-*/result.json files (or flat *.json)
  WIRE_RESULTS_DIR   directory with 24 wire-result-*/result.json files
  TESTS_JSON         build job's machine-readable test counts
  REGISTRY_SOURCE    bukkit-core PlatformSupportRegistry.java (the40 checked-in tuples)
  UNIVERSAL_SHA      build job's single artifact sha256
  HEAD_SHA           commit under test
  RUN_URL / RUN_ID   GitHub run links
  BUILD_RESULT / LINKAGE_RESULT / SMOKE_RESULT / WIRE_RESULT  job results
Output: markdown on stdout (the workflow appends it to GITHUB_STEP_SUMMARY).
"""

import glob
import json
import os
import re
import sys


def fail(message):
    print(f"compose_run_summary: {message}", file=sys.stderr)
    raise SystemExit(1)


def env(name, default=None):
    value = os.environ.get(name, default)
    if value is None or value == "":
        fail(f"required environment variable {name} is missing")
    return value


def load_json(path):
    try:
        with open(path, encoding="utf-8") as handle:
            return json.load(handle)
    except Exception as exc:  # noqa: BLE001 - fail-closed by design
        fail(f"cannot read {path}: {exc}")


def collect_results(directory, kind, expected):
    if not directory or not os.path.isdir(directory):
        fail(f"{kind} results directory missing: {directory}")
    files = sorted(glob.glob(os.path.join(directory, "**", "result.json"), recursive=True))
    by_cell = {}
    for path in files:
        data = load_json(path)
        if data.get("kind") != kind:
            continue
        cell = data.get("cell")
        if not cell:
            fail(f"{path}: result has no cell field")
        if cell in by_cell:
            fail(f"{cell}: duplicate {kind} result ({path})")
        by_cell[cell] = data
    if len(by_cell) != expected:
        fail(f"expected {expected} {kind} results, found {len(by_cell)}: "
             f"{sorted(by_cell)}")
    return by_cell


def registry_tuples(source_path):
    """Parse the40 checked-in (family, version) tuples from the registry source."""
    try:
        with open(source_path, encoding="utf-8") as handle:
            text = handle.read()
    except Exception as exc:  # noqa: BLE001
        fail(f"cannot read registry source {source_path}: {exc}")
    tuples = []
    for match in re.finditer(r'addPaper\(entries,\s*"([^"]+)",\s*(\d+)\)', text):
        tuples.append(("PAPER", match.group(1), int(match.group(2))))
    for match in re.finditer(
            r'addDerivative\(entries,\s*RuntimePlatform\.(PURPUR|FOLIA),\s*"([^"]+)",\s*(\d+)',
            text):
        tuples.append((match.group(1), match.group(2), int(match.group(3))))
    if len(tuples) != 40:
        fail(f"registry source yielded {len(tuples)} tuples, expected 40")
    if len(set(t[:2] for t in tuples)) != 40:
        fail("registry source contains duplicate (family, version) tuples")
    return tuples


def cell_name(family, minecraft):
    # smoke matrix cell naming: the 1.21 paper row is published as
    # "paper-1.21.0" while the registry tuple says "1.21"
    if family == "PAPER" and minecraft == "1.21":
        return "paper-1.21.0"
    return f"{family.lower()}-{minecraft}"


def mark(ok):
    return "✅" if ok else "❌"


def main():
    smoke_dir = env("SMOKE_RESULTS_DIR")
    wire_dir = env("WIRE_RESULTS_DIR")
    tests_json = env("TESTS_JSON")
    registry_source = env("REGISTRY_SOURCE")
    universal_sha = env("UNIVERSAL_SHA")
    head_sha = env("HEAD_SHA")
    run_url = env("RUN_URL")
    run_id = env("RUN_ID")
    build_result = env("BUILD_RESULT")
    linkage_result = env("LINKAGE_RESULT")
    smoke_result = env("SMOKE_RESULT")
    wire_result = env("WIRE_RESULT")

    smoke = collect_results(smoke_dir, "smoke", 40)
    wire = collect_results(wire_dir, "wire", 24)
    tests = load_json(tests_json)
    tuples = registry_tuples(registry_source)

    wire_by_tuple = {}
    for data in wire.values():
        key = (data.get("family"), data.get("minecraft"))
        if key in wire_by_tuple:
            fail(f"duplicate wire result for tuple {key}")
        wire_by_tuple[key] = data

    out = []
    out.append("# JadeBridge run summary (evidence page)")
    out.append("")
    out.append(f"- Run: [{run_id}]({run_url})")
    out.append(f"- Commit: `{head_sha}`")
    out.append(f"- Single artifact (universal JAR) sha256: `{universal_sha}`")
    out.append(f"- Job results: build `{build_result}`, linkage-audit `{linkage_result}`, "
               f"smoke `{smoke_result}` ({len(smoke)}/40 cells), "
               f"wire-validation `{wire_result}` ({len(wire)}/24 cells)")
    out.append(f"- Test counts: {tests.get('total', '?')} total, "
               f"{tests.get('passed', '?')} passed, {tests.get('failed', '?')} failed, "
               f"{tests.get('skipped', '?')} skipped "
               f"(source: build job `tests.json`, {tests.get('suites', '?')} suites)")
    out.append("")
    out.append("Every status below is evidence-backed: ✅ only when the cited job "
               "result files exist and are green; missing files fail this job.")
    out.append("")

    failures = []
    for family, minecraft, java_floor in tuples:
        smoke_cell = cell_name(family, minecraft)
        smoke_data = smoke.get(smoke_cell)
        if smoke_data is None:
            fail(f"registry tuple ({family}, {minecraft}) has no smoke result "
                 f"(expected cell {smoke_cell})")
        wire_data = wire_by_tuple.get((family, minecraft))
        smoke_ok = smoke_data.get("status") == "pass" and smoke_data.get("exit") == 0
        linkage_ok = linkage_result == "success"
        build_ok = build_result == "success"
        if wire_data is None:
            wire_ok = None  # not in the24-cell wire scope
        elif wire_data.get("status") == "skipped":
            # honest status-only skip (no pinned protocol data): neither a
            # pass nor a failure — rendered with a stated reason, never faked
            wire_ok = None
        else:
            wire_ok = (wire_data.get("status") == "pass"
                       and wire_data.get("exit") == 0
                       and wire_data.get("wire_results_present") is True
                       and wire_data.get("assertions_failed") == 0)
        block_ok = smoke_ok and linkage_ok and build_ok and (wire_ok is not False)
        if not block_ok:
            failures.append(f"{family} {minecraft}")
        out.append(f"### {family} {minecraft} — {mark(block_ok)}")
        out.append("")
        cite_registry = (f"`PlatformSupportRegistry` tuple ({family}, {minecraft}, "
                         f"Java {java_floor}+) — docs/PLATFORM_SUPPORT_REGISTRY.md, "
                         f"§Evidence record → registry entry → CI cell")
        out.append(f"- Registry row: {'qualified' if build_ok else 'build job red'} "
                   f"(source: {cite_registry})")
        out.append(f"- Smoke cell `{smoke_cell}`: {mark(smoke_ok)} "
                   f"(exit {smoke_data.get('exit')}, command gate "
                   f"`{smoke_data.get('command_gate')}`, Java {smoke_data.get('java')}, "
                   f"fixture `{smoke_data.get('fixture_sha256', '')[:16]}…`; "
                   f"source: smoke-result-{smoke_cell}/result.json)")
        if wire_data is None:
            if family == "PURPUR":
                out.append("- Wire: not in the24-cell wire scope — Purpur is "
                           "lifecycle-only (owner decision; registry wording "
                           "\"lifecycle smoke; not client-verified\")")
            else:
                out.append("- Wire: not in the24-cell wire scope "
                           "(source: wire matrix, 16 Paper + 8 Folia cells)")
        elif wire_data.get("status") == "skipped":
            skips = wire_data.get("skipped", [])
            reason = (skips[0].get("reason") if skips else None) or "no stated reason"
            out.append(f"- Wire cell `{wire_data.get('cell')}`: \u23ed skipped "
                       f"(status pin only — {reason}; "
                       f"source: wire-result-{wire_data.get('cell')}/result.json)")
        else:
            out.append(f"- Wire cell `{wire_data.get('cell')}`: {mark(bool(wire_ok))} "
                       f"({wire_data.get('assertions_passed')}/"
                       f"{wire_data.get('assertions_total')} assertions, "
                       f"era `{wire_data.get('wire_cell')}`; "
                       f"source: wire-result-{wire_data.get('cell')}/result.json)")
        out.append(f"- Linkage audit: {mark(linkage_ok)} "
                   "(source: per-era linkage audit job result)")
        out.append("")

    out.append("<details><summary>Smoke summary (40 cells, per-cell evidence)</summary>")
    out.append("")
    out.append("| cell | family | minecraft | java | status | exit | command gate | "
               "universal sha (short) | fixture sha (short) |")
    out.append("|---|---|---|---|---|---|---|---|---|")
    for family, minecraft, _floor in tuples:
        data = smoke[cell_name(family, minecraft)]
        out.append(
            f"| {data['cell']} | {data['family']} | {data['minecraft']} | {data['java']} "
            f"| {data['status']} | {data['exit']} | {data.get('command_gate', '?')} "
            f"| `{str(data.get('universal_jar_sha256', ''))[:16]}…` "
            f"| `{str(data.get('fixture_sha256', ''))[:16]}…` |")
    out.append("")
    out.append(f"Test counts (whole run, build job): {json.dumps(tests, sort_keys=True)}")
    out.append("")
    out.append("</details>")
    out.append("")

    out.append("<details><summary>Wire summary (24 cells, assertions + byte quotes + "
               "stated skips)</summary>")
    out.append("")
    for family, minecraft, _floor in tuples:
        data = wire_by_tuple.get((family, minecraft))
        if data is None:
            continue
        out.append(f"#### wire {data['cell']} — {data['status']} "
                   f"({data.get('assertions_passed')}/{data.get('assertions_total')} "
                   f"assertions; era `{data.get('wire_cell')}`)")
        out.append("")
        results_path = None
        # The bot's full report rides in the same artifact directory.
        candidates = glob.glob(os.path.join(
            wire_dir, "**", f"*{data['cell']}*", "wire-results.json"), recursive=True)
        if not candidates:
            candidates = glob.glob(os.path.join(wire_dir, "**", "wire-results.json"),
                                   recursive=True)
        for candidate in candidates:
            report = load_json(candidate)
            if report.get("cell", data["cell"]) in (data["cell"], data.get("wire_cell")):
                results_path = report
                break
        if results_path is None and candidates:
            results_path = load_json(candidates[0])
        if results_path is None:
            fail(f"wire {data['cell']}: wrapper present but wire-results.json missing")
        for assertion in results_path.get("assertions", []):
            status = assertion.get("status", "?")
            line = (f"- `{assertion.get('id', '?')}` **{status}** — "
                    f"{assertion.get('detail', '')}")
            if assertion.get("bytes_hex"):
                line += f" — bytes `{assertion['bytes_hex']}`"
            if status != "pass" and assertion.get("reason"):
                line += f" — skip reason: {assertion['reason']}"
            out.append(line)
        out.append("")
    out.append("</details>")
    out.append("")

    if failures:
        fail("non-green evidence blocks: " + ", ".join(failures))
    print("\n".join(out))
    return 0


if __name__ == "__main__":
    sys.exit(main())
