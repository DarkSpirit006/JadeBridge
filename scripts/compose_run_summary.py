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


def load_inputs():
    """Read the environment and collect every result set (fail-closed)."""
    inputs = {
        "smoke_dir": env("SMOKE_RESULTS_DIR"),
        "wire_dir": env("WIRE_RESULTS_DIR"),
        "tests_json": env("TESTS_JSON"),
        "registry_source": env("REGISTRY_SOURCE"),
        "universal_sha": env("UNIVERSAL_SHA"),
        "head_sha": env("HEAD_SHA"),
        "run_url": env("RUN_URL"),
        "run_id": env("RUN_ID"),
        "build_result": env("BUILD_RESULT"),
        "linkage_result": env("LINKAGE_RESULT"),
        "smoke_result": env("SMOKE_RESULT"),
        "wire_result": env("WIRE_RESULT"),
    }
    inputs["smoke"] = collect_results(inputs["smoke_dir"], "smoke", 40)
    inputs["wire"] = collect_results(inputs["wire_dir"], "wire", 24)
    inputs["tests"] = load_json(inputs["tests_json"])
    inputs["tuples"] = registry_tuples(inputs["registry_source"])
    wire_by_tuple = {}
    for data in inputs["wire"].values():
        key = (data.get("family"), data.get("minecraft"))
        if key in wire_by_tuple:
            fail(f"duplicate wire result for tuple {key}")
        wire_by_tuple[key] = data
    inputs["wire_by_tuple"] = wire_by_tuple
    return inputs


def header_lines(data):
    """Run/commit/artifact header of the evidence page."""
    out = ["# JadeBridge run summary (evidence page)", ""]
    out.append(f"- Run: [{data['run_id']}]({data['run_url']})")
    out.append(f"- Commit: `{data['head_sha']}`")
    out.append(f"- Single artifact (universal JAR) sha256: `{data['universal_sha']}`")
    out.append(f"- Job results: build `{data['build_result']}`, "
               f"linkage-audit `{data['linkage_result']}`, "
               f"smoke `{data['smoke_result']}` ({len(data['smoke'])}/40 cells), "
               f"wire-validation `{data['wire_result']}` ({len(data['wire'])}/24 cells)")
    out.append(f"- Test counts: {data['tests'].get('total', '?')} total, "
               f"{data['tests'].get('passed', '?')} passed, "
               f"{data['tests'].get('failed', '?')} failed, "
               f"{data['tests'].get('skipped', '?')} skipped "
               f"(source: build job `tests.json`, {data['tests'].get('suites', '?')} suites)")
    out.append("")
    out.append("Every status below is evidence-backed: ✅ only when the cited job "
               "result files exist and are green; missing files fail this job.")
    out.append("")
    return out


def wire_verdict(wire_data):
    """(verdict, None) — True/False for in-scope cells, None for out-of-scope
    or honest status-only skips (never counted as pass or failure)."""
    if wire_data is None:
        return None  # not in the24-cell wire scope
    if wire_data.get("status") == "skipped":
        # honest status-only skip (no pinned protocol data): neither a
        # pass nor a failure — rendered with a stated reason, never faked
        return None
    return (wire_data.get("status") == "pass"
            and wire_data.get("exit") == 0
            and wire_data.get("wire_results_present") is True
            and wire_data.get("assertions_failed") == 0)


def tuple_block(family, minecraft, java_floor, data):
    """One registry-tuple evidence block; returns (lines, ok)."""
    smoke = data["smoke"]
    smoke_cell = cell_name(family, minecraft)
    smoke_data = smoke.get(smoke_cell)
    if smoke_data is None:
        fail(f"registry tuple ({family}, {minecraft}) has no smoke result "
             f"(expected cell {smoke_cell})")
    wire_data = data["wire_by_tuple"].get((family, minecraft))
    smoke_ok = smoke_data.get("status") == "pass" and smoke_data.get("exit") == 0
    linkage_ok = data["linkage_result"] == "success"
    build_ok = data["build_result"] == "success"
    wire_ok = wire_verdict(wire_data)
    block_ok = smoke_ok and linkage_ok and build_ok and (wire_ok is not False)

    out = [f"### {family} {minecraft} — {mark(block_ok)}", ""]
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
    return out, block_ok


def smoke_details(data):
    """Collapsible per-cell smoke table."""
    smoke, tuples, tests = data["smoke"], data["tuples"], data["tests"]
    out = ["<details><summary>Smoke summary (40 cells, per-cell evidence)</summary>", ""]
    out.append("| cell | family | minecraft | java | status | exit | command gate | "
               "universal sha (short) | fixture sha (short) |")
    out.append("|---|---|---|---|---|---|---|---|---|")
    for family, minecraft, _floor in tuples:
        row = smoke[cell_name(family, minecraft)]
        out.append(
            f"| {row['cell']} | {row['family']} | {row['minecraft']} | {row['java']} "
            f"| {row['status']} | {row['exit']} | {row.get('command_gate', '?')} "
            f"| `{str(row.get('universal_jar_sha256', ''))[:16]}…` "
            f"| `{str(row.get('fixture_sha256', ''))[:16]}…` |")
    out.append("")
    out.append(f"Test counts (whole run, build job): {json.dumps(tests, sort_keys=True)}")
    out.append("")
    out.append("</details>")
    out.append("")
    return out


def load_wire_report(data, wire_data):
    """The bot's full report (assertions + byte quotes) for one wire cell."""
    wire_dir = data["wire_dir"]
    candidates = glob.glob(os.path.join(
        wire_dir, "**", f"*{wire_data['cell']}*", "wire-results.json"), recursive=True)
    if not candidates:
        candidates = glob.glob(os.path.join(wire_dir, "**", "wire-results.json"),
                               recursive=True)
    report = None
    for candidate in candidates:
        loaded = load_json(candidate)
        if loaded.get("cell", wire_data["cell"]) in (wire_data["cell"],
                                                     wire_data.get("wire_cell")):
            report = loaded
            break
    if report is None and candidates:
        report = load_json(candidates[0])
    if report is None:
        fail(f"wire {wire_data['cell']}: wrapper present but wire-results.json missing")
    return report


def wire_details(data):
    """Collapsible per-cell wire assertion quotes."""
    out = ["<details><summary>Wire summary (24 cells, assertions + byte quotes + "
           "stated skips)</summary>", ""]
    for family, minecraft, _floor in data["tuples"]:
        wire_data = data["wire_by_tuple"].get((family, minecraft))
        if wire_data is None:
            continue
        out.append(f"#### wire {wire_data['cell']} — {wire_data['status']} "
                   f"({wire_data.get('assertions_passed')}/"
                   f"{wire_data.get('assertions_total')} "
                   f"assertions; era `{wire_data.get('wire_cell')}`)")
        out.append("")
        results_path = load_wire_report(data, wire_data)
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
    return out


def main():
    data = load_inputs()
    out = header_lines(data)
    failures = []
    for family, minecraft, java_floor in data["tuples"]:
        block_lines, block_ok = tuple_block(family, minecraft, java_floor, data)
        if not block_ok:
            failures.append(f"{family} {minecraft}")
        out.extend(block_lines)
    out.extend(smoke_details(data))
    out.extend(wire_details(data))

    if failures:
        fail("non-green evidence blocks: " + ", ".join(failures))
    print("\n".join(out))
    return 0


if __name__ == "__main__":
    sys.exit(main())
