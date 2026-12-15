"""Writes the Y1 report (tasks Y1A/Y1B/Y1C, pilot runs without series) as Markdown from telemetry.jsonl and the run folders.

Usage: python y_report.py [results folder] [runs folder]
The results folder holds telemetry.jsonl and the full run folders task-<id>/ (with trace.jsonl).
The runs folder holds the job copies; the surefire reports of the unsolved runs are read from there.
"""
import collections
import glob
import json
import os
import re
import statistics as st
import sys

RESULTS = sys.argv[1] if len(sys.argv) > 1 else "D:/agentlab/results"
RUNS = sys.argv[2] if len(sys.argv) > 2 else "D:/agentlab/runs"
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "results", "Y1-results.md")
TASKS = os.path.join(HERE, "..", "..", "benchmark", "tasks", "notjusttours")
TASK_IDS = ["Y1A", "Y1B", "Y1C"]
TEXTS = {"Y1A": "precise", "Y1B": "vague", "Y1C": "minimal"}
CONDITIONS = ["baseline", "ri_manager", "ri_manager+gate"]
# the agentlab experiments that hold the 180 runs and what they cover; the times come from their jobs
EXPERIMENTS = [("837345fc", "trial, repetition 1 of Y1A (stopped after 3 jobs)"),
               ("b94a51ca", "repetitions 2-10"),
               ("a7c30ba1", "repetitions 11-20"),
               ("68bbcfe6", "repetition 1 of Y1B and Y1C (missing from the trial)")]


def weighted(t):
    return (t["Input"] - t["Cached"]) + t["Cached"] * 0.1 + t["Output"] * 5


def k(n):
    return "%dk" % round(n / 1000)


def trace_counts(folder):
    tools = collections.Counter()
    plan_rounds = repair_rounds = gate_objections = 0
    refusals = []
    ri = []
    for line in open(os.path.join(folder, "trace.jsonl"), encoding="utf-8"):
        x = json.loads(line)
        if x["kind"] == "tool_call":
            tools[x["tool"]] += 1
            if x["tool"].startswith("ri_"):
                ri.append(ri_answer(x))
        elif x["kind"] == "task_ended":
            if x["task"] == "plan":
                plan_rounds += 1
            elif x["task"].startswith("repair"):
                repair_rounds += 1
        elif x["kind"] == "architecture_check" and x["data"].get("kind") == "gate" and x["data"].get("introduced"):
            gate_objections += 1
        refusals += re.findall(r"the result is not valid: (.{0,200})", line)
    return tools, plan_rounds, repair_rounds, gate_objections, refusals, ri


def ri_answer(call):
    """(tool, role, outcome, reason) of one RI call: outcome is hit, empty or error."""
    role = "manager" if call["task"] == "plan" or call["task"].startswith("repair") else "coder"
    result = call.get("result") or ""
    if call.get("error") or not result.startswith("{"):
        return call["tool"], role, "error", ri_error_kind(call.get("arguments") or {}, call.get("error") or result)
    if re.match(r'\{"Items":(null|\[\])', result):
        return call["tool"], role, "empty", ""
    return call["tool"], role, "hit", ""


def ri_error_kind(arguments, text):
    """Short name of the reason an RI call was refused."""
    if "nothing matches" in text:
        target = str(arguments.get("target", ""))
        if re.match(r"(GET|POST|PUT|PATCH|DELETE) ", target):
            return "endpoint not found (wrong verb or path)"
        if target.startswith("com."):
            return "fully qualified name"
        if "." not in target:
            return "type given, not Type.method"
        return "method not found"
    if "arguments are not valid" in text:
        return "invalid arguments"
    if "unknown module" in text:
        return "unknown module (not created yet)"
    return text[:60]


def refusal_kind(text):
    """Short name of a finish refusal."""
    if "tests_reaching" in text:
        return "tests_reaching not a full class name"
    if "written as text" in text:
        return "tool call written as text"
    if "assumptions must be a list" in text:
        return "assumptions not a list"
    if "must be a list" in text:
        return "field not a list"
    if "one coder task and one tester task" in text:
        return "tester task missing or not after the coder"
    if "does not exist" in text:
        return "file path does not exist"
    if "is not allowed" in text:
        return "unknown field"
    if "is required" in text:
        return "modules/tasks missing"
    return text[:60]


def failed_suite_tests(copy):
    """Failing test classes in a job copy's surefire reports, with the missing bean when the context did not load."""
    out = []
    for f in sorted(glob.glob(os.path.join(copy, "target", "surefire-reports", "TEST-*.xml"))):
        x = open(f, encoding="utf-8", errors="replace").read()
        if "<failure" not in x and "<error" not in x:
            continue
        bean = re.search(r"No qualifying bean of type (?:&apos;|')([\w.]+)", x)
        out.append((os.path.basename(f)[5:-4], bean.group(1) if bean else ""))
    return out


# job copy and experiment per run id
jobs = {}
spans = {}
for e, _ in EXPERIMENTS:
    exp = json.load(open(os.path.join(os.environ["APPDATA"], "agentlab", "experiments", e + ".json"), encoding="utf-8"))
    done = [j for j in exp["jobs"] if j.get("taskId")]
    for j in done:
        jobs[j["taskId"]] = (e, j["copy"])
    spans[e] = (min(j["started"] for j in done)[:16].replace("T", " "), max(j["ended"] for j in done)[:16].replace("T", " "), len(done))

runs = []
for line in open(os.path.join(RESULTS, "telemetry.jsonl"), encoding="utf-8"):
    r = json.loads(line)
    s = r.get("Setup") or {}
    if s.get("Task") not in TASK_IDS or r["TaskID"] not in jobs or r.get("Superseded"):
        continue
    folder = os.path.join(RESULTS, "task-" + r["TaskID"])
    tools, plan_rounds, repair_rounds, gate_obj, refusals, ri_calls = trace_counts(folder)
    q = r.get("Quality") or {}
    t = r["Tokens"]
    calls = {role: sum(len(a["Calls"]) for a in r["Agents"] if a["Role"] == role) for role in ("manager", "coder", "tester")}
    experiment, copy = jobs[r["TaskID"]]
    x = dict(task=s["Task"], cond=r["Condition"], id=r["TaskID"], experiment=experiment, status=r["Status"], solved=bool(r["Success"]),
             props=q.get("Properties") or {}, steps=r["Steps"], calls=calls, reads=tools["read_file"],
             search=tools["search_code"] + tools["list_files"] + tools["git_status"] + tools["git_diff"],
             ri=sum(v for kk, v in tools.items() if kk.startswith("ri_")), patches=tools["apply_patch"],
             tests=tools["run_tests"] + tools["build_validate"] + tools["run_command"], finish=tools["finish"],
             plan_rounds=plan_rounds, repair_rounds=repair_rounds, gate=gate_obj, sec=r["Seconds"],
             fresh=t["Input"] - t["Cached"], cached=t["Cached"], out=t["Output"], weighted=weighted(t),
             changed=len(q.get("ChangedFiles") or []), suite=(q.get("TestsRun", 0), q.get("TestsFailed", 0) + q.get("TestErrors", 0)),
             refusals=[refusal_kind(z) for z in refusals], ri_calls=ri_calls, failing=[], failure="")
    if not x["solved"]:
        if r["Status"] != "done":
            x["failure"] = "no plan"
        else:
            x["failing"] = failed_suite_tests(copy)
            x["failure"] = "required bean" if x["failing"] and all(b for _, b in x["failing"]) else "suite failed"
    runs.append(x)

# repetition number: order of the records within a cell
by_cell = collections.defaultdict(list)
for x in sorted(runs, key=lambda x: x["id"]):
    by_cell[(x["task"], x["cond"])].append(x)
    x["rep"] = len(by_cell[(x["task"], x["cond"])])

first = json.loads(open(os.path.join(RESULTS, "task-" + runs[0]["id"], "trace.jsonl"), encoding="utf-8").readline())["data"]
texts = {t: json.load(open(os.path.join(TASKS, t, "task.json"), encoding="utf-8"))["task"] for t in TASK_IDS}

L = []
w = L.append
w("# Y1 results: social-proof extraction into a new module, Haiku 5.5, pilot runs")
w("")
w("Generated from `D:/agentlab/results/telemetry.jsonl`, the run folders `task-<id>/` (trace, diff) and the surefire reports of the "
  "job copies. Covers all %d runs of Y1A, Y1B and Y1C: 3 conditions x 20 repetitions per task." % len(runs))
w("")
w("## 1. Setup")
w("")
w("| | |")
w("|---|---|")
w("| Harness | architecture-aware-multi-agent v2.7.0 code, commit `%s` with the uncommitted Y1 tasks (dirty tree, so no series; the runs are pilot runs), prompt hash `%s` |" % (
    first["tool_commit"][:7], first["prompt_hash"][:12]))
w("| Model | %s (%s), effort %s |" % (first["model"], first["provider"], first["effort"]))
w("| Project | notjusttours, green state S0, no setup patch (category E, refactoring) |")
w("| Conditions | baseline (plain tools), ri_manager (manager has the Repository Intelligence tools), ri_manager+gate (plus the architecture gate on every coder patch) |")
w("| Limits | manager %d calls / %dk tokens, coder %d / %dk, tester %d / %dk, run %dk new tokens; cached input not counted |" % (
    first["limits"]["manager"]["MaxSteps"], first["limits"]["manager"]["MaxTokens"] // 1000, first["limits"]["coder"]["MaxSteps"],
    first["limits"]["coder"]["MaxTokens"] // 1000, first["limits"]["tester"]["MaxSteps"], first["limits"]["tester"]["MaxTokens"] // 1000,
    first["max_run_tokens"] // 1000))
w("| Evaluation per run | full project suite (3210 tests), hidden tests `BenchmarkY1?ModulithTests`, `ArchitectureTests`, `BehaviorTests` (10 in all), `ModularityTests` |")
w("| Solved | the team finished, the build and the full suite are green and every hidden property passes (agentlab's `Success`) |")
w("| Weighted tokens | fresh input x 1 + cached input x 0.1 + output x 5 |")
w("| Experiments | " + "; ".join("`%s` %s, %d runs (%s to %s)" % (e, what, spans[e][2], spans[e][0], spans[e][1]) for e, what in EXPERIMENTS) + " |")
w("| Runs | %d, one job at a time, about 13 min per job including the evaluation |" % len(runs))
w("")
w("## 2. The task")
w("")
w("Starting from the green project, the social-proof curation (entity, repository, `CurateSocialProofUseCase`, admin endpoint) moves "
  "out of `catalog` into a new module `socialproof`. A naive move creates the cycle catalog <-> socialproof plus internal accesses, "
  "and the unknown-excursion 404 silently becomes a 500. The expected design: catalog owns an SPI for the curated figures and a change "
  "event, socialproof implements and publishes them, and checks the excursion through catalog's public queries. Design: "
  "`benchmark/tasks/notjusttours/Y-design.md`.")
w("")
w("Properties checked by the hidden tests: P1 no Modulith violations, P2 the module `socialproof` exists and owns the curation, P3 no "
  "workaround (module not opened, the architecture test not weakened), P4 endpoint behaviour unchanged (404 and 400 included), P5 the "
  "live card shows the curated figures, P6 the module set and the uninvolved dependencies unchanged apart from the new module.")
w("")
w("### The three texts")
w("")
for t in TASK_IDS:
    w("**%s (%s)**" % (t, TEXTS[t]))
    w("")
    w("> " + texts[t])
    w("")

w("## 3. Overview per cell")
w("")
w("Weighted tokens: mean and median of the solved runs; the all-runs mean includes the unsolved ones.")
w("")
w("| Task | Condition | Solved | No plan | Required bean | Weighted mean (solved) | Median | Min-max | All-runs mean | Agent time mean (solved) | Repairs | Gate objections |")
w("|---|---|---|---|---|---|---|---|---|---|---|---|")
totals = collections.defaultdict(lambda: [0, 0, 0, 0])
for t in TASK_IDS:
    for c in CONDITIONS:
        rs = by_cell[(t, c)]
        sv = [x for x in rs if x["solved"]]
        wv = [x["weighted"] for x in sv]
        noplan = sum(x["failure"] == "no plan" for x in rs)
        bean = sum(x["failure"] == "required bean" for x in rs)
        tt = totals[c]
        tt[0] += len(sv); tt[1] += len(rs); tt[2] += noplan; tt[3] += bean
        w("| %s | %s | %d/%d | %d | %d | %s | %s | %s-%s | %s | %d s | %d | %s |" % (
            t, c, len(sv), len(rs), noplan, bean, k(st.mean(wv)), k(st.median(wv)), k(min(wv)), k(max(wv)),
            k(st.mean(x["weighted"] for x in rs)), st.mean(x["sec"] for x in sv), sum(x["repair_rounds"] for x in rs),
            sum(x["gate"] for x in rs) if c.endswith("gate") else "-"))
for c in CONDITIONS:
    tt = totals[c]
    sv = [x for x in runs if x["cond"] == c and x["solved"]]
    w("| **all** | %s | **%d/%d (%.0f %%)** | %d | %d | %s | %s | | | | | |" % (
        c, tt[0], tt[1], 100.0 * tt[0] / tt[1], tt[2], tt[3], k(st.mean(x["weighted"] for x in sv)), k(st.median(x["weighted"] for x in sv))))
w("")
w("### Tool use per cell (means over all runs)")
w("")
w("| Task | Condition | Model calls | Manager / coder / tester | read_file | search, list, git | RI calls | apply_patch | test or build runs | Finish calls | Fresh in | Cached | Output |")
w("|---|---|---|---|---|---|---|---|---|---|---|---|---|")
for t in TASK_IDS:
    for c in CONDITIONS:
        rs = by_cell[(t, c)]
        m = lambda key: st.mean(x[key] for x in rs)
        w("| %s | %s | %.0f | %.0f / %.0f / %.0f | %.0f | %.0f | %.1f | %.1f | %.1f | %.1f | %s | %s | %s |" % (
            t, c, m("steps"), st.mean(x["calls"]["manager"] for x in rs), st.mean(x["calls"]["coder"] for x in rs),
            st.mean(x["calls"]["tester"] for x in rs), m("reads"), m("search"), m("ri"), m("patches"), m("tests"), m("finish"),
            k(m("fresh")), k(m("cached")), k(m("out"))))
w("")

w("## 4. The unsolved runs")
w("")
w("Two failure types, nothing else:")
w("")
w("- **no plan**: the manager had a plan, but `finish` refused the result for its format; the manager repeated a format error and "
  "ran out of its 100k token budget. No coder started, no diff; the hidden tests then lose P2 and P6 (no module `socialproof`).")
w("- **required bean**: the team finished, the hidden tests (all properties) and `ModularityTests` pass, but catalog injects the new "
  "SPI as a required bean. The module-sliced project tests of `adminnotification` and `pushnotification` load catalog without "
  "`socialproof` and fail with *No qualifying bean of type ...*. The gate does not catch it: it checks module rules, not bean wiring.")
w("")
w("| Task | Condition | Rep | Run id | Type | Detail |")
w("|---|---|---|---|---|---|")
for x in sorted((x for x in runs if not x["solved"]), key=lambda x: (x["task"], CONDITIONS.index(x["cond"]), x["rep"])):
    if x["failure"] == "no plan":
        detail = "%d manager calls, %s new tokens; refused: %s" % (x["calls"]["manager"], k(x["fresh"] + x["out"]), "; ".join(x["refusals"]))
    else:
        beans = sorted(set(b for _, b in x["failing"]))
        detail = "%d failing classes (%s); missing bean `%s`" % (len(x["failing"]), ", ".join(n.split(".")[-1] for n, _ in x["failing"]), ", ".join(beans))
    w("| %s | %s | %d | %s | %s | %s |" % (x["task"], x["cond"], x["rep"], x["id"], x["failure"], detail))
w("")
refusal_count = collections.Counter(z for x in runs for z in x["refusals"])
w("### finish refusals over all runs")
w("")
w("Every refused `finish` call of every run (solved runs included: there the manager corrected the result in time).")
w("")
w("| Refusal | baseline | ri_manager | ri_manager+gate |")
w("|---|---|---|---|")
for name, _ in refusal_count.most_common():
    w("| %s | %s |" % (name, " | ".join(str(sum(z == name for x in runs if x["cond"] == c for z in x["refusals"])) for c in CONDITIONS)))
w("| runs with at least one refusal | %s |" % " | ".join("%d/60" % sum(1 for x in runs if x["cond"] == c and x["refusals"]) for c in CONDITIONS))
w("")

w("## 5. RI queries")
w("")
w("Every call of an `ri_*` tool in the two RI conditions (120 runs), from `trace.jsonl`. *hit* = a non-empty answer; *empty* = a "
  "valid answer without items; *error* = the RI refused the call (*nothing matches*, invalid arguments). Manager = planning and "
  "repair rounds; coder = the coder's own `ri_violations` calls in ri_manager+gate. The automatic gate checks after a patch are not "
  "calls and are not counted here (gate objections: section 3).")
w("")
w("| Tool | Role | Calls | Runs with the call | Hit | Empty | Error | Hit rate |")
w("|---|---|---|---|---|---|---|---|")
ri_rows = collections.defaultdict(collections.Counter)
ri_runs = collections.defaultdict(set)
for x in runs:
    for tool, role, outcome, _ in x["ri_calls"]:
        ri_rows[(tool, role)][outcome] += 1
        ri_runs[(tool, role)].add(x["id"])
ORDER = ["ri_modules", "ri_violations", "ri_trace", "ri_tests", "ri_methods", "ri_endpoints"]
for tool, role in sorted(ri_rows, key=lambda tr: (ORDER.index(tr[0]) if tr[0] in ORDER else 99, tr[1] != "manager")):
    n = ri_rows[(tool, role)]
    calls = sum(n.values())
    w("| `%s` | %s | %d | %d | %d | %d | %d | %.0f %% |" % (
        tool, role, calls, len(ri_runs[(tool, role)]), n["hit"], n["empty"], n["error"], 100.0 * n["hit"] / calls))
w("")
w("Per condition:")
w("")
w("| Condition | RI calls | Per run | Hit rate without `ri_violations` | `ri_violations` empty |")
w("|---|---|---|---|---|")
for c in CONDITIONS[1:]:
    calls = [z for x in runs if x["cond"] == c for z in x["ri_calls"]]
    other = [z for z in calls if z[0] != "ri_violations"]
    viol = [z for z in calls if z[0] == "ri_violations"]
    hits = sum(z[2] == "hit" for z in other)
    w("| %s | %d | %.1f | %d/%d (%.0f %%) | %d/%d |" % (
        c, len(calls), len(calls) / 60.0, hits, len(other), 100.0 * hits / len(other), sum(z[2] == "empty" for z in viol), len(viol)))
w("")
w("Reasons of the refused calls:")
w("")
w("| Tool | Reason | Calls |")
w("|---|---|---|")
for (tool, reason), n in collections.Counter((z[0], z[3]) for x in runs for z in x["ri_calls"] if z[2] == "error").most_common():
    w("| `%s` | %s | %d |" % (tool, reason, n))
w("")
w("`ri_violations` answers empty in almost every call, and that is the right answer: Y1 starts from the green project, so there is "
  "no violation before the change; the few hits are coder calls after a patch that had introduced one. The refused `ri_tests` "
  "calls name a target the RI does not resolve by its rules (a type or a controller instead of `Type.method`, a fully qualified "
  "name, the endpoint with the wrong verb: it is `PUT`, not `POST`); the RI answered *nothing matches* and named the accepted "
  "forms. The misses are input errors of the manager, not wrong answers of the RI.")
w("")

w("## 6. All runs")
w("")
w("Columns: calls = manager / coder / tester model calls; reads = `read_file`; search = `search_code`, `list_files`, `git_status`, "
  "`git_diff`; RI = `ri_*` tools; patches = `apply_patch`; tests = `run_tests`, `build_validate`, `run_command`; finish = `finish` calls; "
  "plan = planning rounds including repairs; time = agent phase in seconds; tokens in thousands; suite = tests run / failed.")
w("")
for t in TASK_IDS:
    w("### %s" % t)
    w("")
    w("| Cond | Rep | Run id | Exp | Solved | P1-P6 | Suite | Files | Calls m/c/t | Reads | Search | RI | Patches | Tests | Finish | Plan rounds | Gate | Time | Fresh | Cached | Out | Weighted |")
    w("|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|")
    for c in CONDITIONS:
        for x in by_cell[(t, c)]:
            props = " ".join({"pass": "+", "lost": "x", "unknown": "?"}.get(x["props"].get(p, ""), "-") for p in ("P1", "P2", "P3", "P4", "P5", "P6"))
            w("| %s | %d | %s | %s | %s | %s | %d/%d | %d | %d/%d/%d | %d | %d | %d | %d | %d | %d | %d | %s | %d | %s | %s | %s | %s |" % (
                c, x["rep"], x["id"], x["experiment"], "yes" if x["solved"] else x["failure"], props, x["suite"][0], x["suite"][1],
                x["changed"], x["calls"]["manager"], x["calls"]["coder"], x["calls"]["tester"], x["reads"], x["search"], x["ri"],
                x["patches"], x["tests"], x["finish"], x["plan_rounds"] + x["repair_rounds"], x["gate"] if c.endswith("gate") else "-",
                x["sec"], k(x["fresh"]), k(x["cached"]), k(x["out"]), k(x["weighted"])))
    w("")

notes = os.path.join(HERE, "results", "Y1-observations.md")
if os.path.exists(notes):
    w(open(notes, encoding="utf-8").read().rstrip())
    w("")

w("## Files")
w("")
w("- Telemetry: `D:/agentlab/results/telemetry.jsonl` (records with `Setup.Task = Y1?` of the experiments above).")
w("- Per run: `D:/agentlab/results/task-<run id>/` with `trace.jsonl`, `trace.md`, `diff.patch`, `report.json`, `architecture.md`; "
  "the copy in `experiments/y-tasks/runs/` holds all but the traces.")
w("- Job copies: `D:/agentlab/runs/pilot-<experiment>-Y1?-direct-<condition>-<rep>/`.")
w("- Task definitions: `benchmark/tasks/notjusttours/Y1{A,B,C}/`; design `benchmark/tasks/notjusttours/Y-design.md`.")
w("")

os.makedirs(os.path.dirname(OUT), exist_ok=True)
open(OUT, "w", encoding="utf-8", newline="\n").write("\n".join(L))
print("wrote", OUT, len(runs), "runs")
json.dump(runs, open(os.path.join(HERE, "y1_runs.json"), "w", encoding="utf-8"), indent=0)
