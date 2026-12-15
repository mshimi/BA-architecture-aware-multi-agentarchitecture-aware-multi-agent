"""The RI-queries section of the Z reports: every ri_* call of the RI runs, its answer and the reasons of refused calls."""
import collections
import json
import os
import re

ORDER = ["ri_modules", "ri_violations", "ri_trace", "ri_tests", "ri_methods", "ri_endpoints"]
RI_CONDITIONS = ["ri_manager", "ri_manager+gate"]


def ri_calls(folder):
    """(tool, role, outcome, reason) of every RI call in a run; outcome is hit, empty or error."""
    calls = []
    for line in open(os.path.join(folder, "trace.jsonl"), encoding="utf-8"):
        x = json.loads(line)
        if x["kind"] == "tool_call" and x["tool"].startswith("ri_"):
            calls.append(answer(x))
    return calls


def answer(call):
    role = "manager" if call["task"] == "plan" or call["task"].startswith("repair") else "coder"
    result = call.get("result") or ""
    if call.get("error") or not result.startswith("{"):
        return call["tool"], role, "error", error_kind(call.get("arguments") or {}, call.get("error") or result)
    if re.match(r'\{"Items":(null|\[\])', result):
        return call["tool"], role, "empty", ""
    return call["tool"], role, "hit", ""


def error_kind(arguments, text):
    """Short name of the reason an RI call was refused."""
    if "nothing matches" in text:
        target = str(arguments.get("target", ""))
        if re.match(r"(GET|POST|PUT|PATCH|DELETE) ", target):
            return "endpoint not found (wrong verb or path)"
        parts = target.split(".")
        last = parts[-1]
        if len(parts) > 1 and last[:1].islower() and parts[-2][:1].isupper():
            return "method not found (no such method or not a production method)"
        if last[:1].isupper():
            return "type given, not Type.method"
        return "package or module given, not Type.method"
    if "several methods match" in text:
        return "ambiguous target (several methods match)"
    if "arguments are not valid" in text:
        return "invalid arguments"
    if "unknown module" in text:
        return "unknown module"
    return text[:60]


def section(runs, results):
    """Markdown lines of the section (without its heading) for the runs (dicts with id and cond)."""
    calls = {x["id"]: ri_calls(os.path.join(results, "task-" + x["id"])) for x in runs if x["cond"] in RI_CONDITIONS}
    n_runs = len(calls)
    L = []
    w = L.append
    w("Every call of an `ri_*` tool in the two RI conditions (%d runs), from `trace.jsonl`. *hit* = a non-empty answer; *empty* = a "
      "valid answer without items; *error* = the RI refused the call (*nothing matches*, invalid arguments). Manager = planning and "
      "repair rounds; coder = the coder's own `ri_violations` calls in ri_manager+gate. The automatic gate checks after a patch are "
      "not calls and are not counted here." % n_runs)
    w("")
    w("| Tool | Role | Calls | Runs with the call | Hit | Empty | Error | Hit rate |")
    w("|---|---|---|---|---|---|---|---|")
    rows = collections.defaultdict(collections.Counter)
    used = collections.defaultdict(set)
    for run_id, cs in calls.items():
        for tool, role, outcome, _ in cs:
            rows[(tool, role)][outcome] += 1
            used[(tool, role)].add(run_id)
    for tool, role in sorted(rows, key=lambda tr: (ORDER.index(tr[0]) if tr[0] in ORDER else 99, tr[1] != "manager")):
        n = rows[(tool, role)]
        total = sum(n.values())
        w("| `%s` | %s | %d | %d | %d | %d | %d | %.0f %% |" % (
            tool, role, total, len(used[(tool, role)]), n["hit"], n["empty"], n["error"], 100.0 * n["hit"] / total))
    w("")
    w("Per condition:")
    w("")
    w("| Condition | RI calls | Per run | Hit rate, all calls | Hit rate without `ri_violations` |")
    w("|---|---|---|---|---|")
    for c in RI_CONDITIONS:
        ids = [x["id"] for x in runs if x["cond"] == c]
        cs = [z for i in ids for z in calls[i]]
        other = [z for z in cs if z[0] != "ri_violations"]
        hits = sum(z[2] == "hit" for z in cs)
        other_hits = sum(z[2] == "hit" for z in other)
        w("| %s | %d | %.1f | %d/%d (%.0f %%) | %d/%d (%.0f %%) |" % (
            c, len(cs), len(cs) / float(len(ids)), hits, len(cs), 100.0 * hits / len(cs),
            other_hits, len(other), 100.0 * other_hits / len(other) if other else 0))
    w("")
    errors = collections.Counter((z[0], z[3]) for cs in calls.values() for z in cs if z[2] == "error")
    if errors:
        w("Reasons of the refused calls:")
        w("")
        w("| Tool | Reason | Calls |")
        w("|---|---|---|")
        for (tool, reason), n in errors.most_common():
            w("| `%s` | %s | %d |" % (tool, reason, n))
        w("")
    return L
