"""Writes the full Z2 report (series v2.7_Z, tasks Z2A/Z2B/Z2C, all repetitions) as Markdown from telemetry.jsonl and the run folders."""
import collections
import json
import os
import re
import statistics as st

import ri_queries
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
# the full run folders (with trace.jsonl), not the copy in runs/
RESULTS = sys.argv[1] if len(sys.argv) > 1 else "D:/agentlab/results"
OUT_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "results")
OUT = os.path.join(OUT_DIR, "Z2-results.md")
TASKS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "benchmark", "tasks", "notjusttours")
CONDITIONS = ["baseline", "ri_manager", "ri_manager+gate"]
TASK_IDS = ("Z2A", "Z2B", "Z2C")
PROPS = ("P1", "P3", "P4", "P6")
EXPERIMENTS = [("71a24030", "repetitions 1-10", "2026-11-22 17:45 - 2026-11-23 17:48"),
               ("7dd4c5ba", "repetitions 11-15, Z1 and Z2 together", "2026-11-23 18:19 - 2026-11-24 19:34"),
               ("69433541", "repetitions 16-20, Z1 and Z2 together", "2026-11-24 20:31 - 2026-11-25 21:30; one Z1 job lost to a DNS outage, no Z2 job affected")]


def weighted(t):
    return (t["Input"] - t["Cached"]) + t["Cached"] * 0.1 + t["Output"] * 5


def k(n):
    return "%dk" % round(n / 1000)


def classify(folder):
    """Design of a run from its diff.patch: interface name, who implements it, documentation touched."""
    p = os.path.join(folder, "diff.patch")
    if not os.path.exists(p):
        return "no diff", "-", "-", "-"
    d = open(p, encoding="utf-8", errors="replace").read()
    added = dict()
    for m in re.finditer(r"^diff --git a/(\S+) b/(\S+)\n(.*?)(?=^diff --git|\Z)", d, re.M | re.S):
        added[m.group(2)] = "\n".join(l[1:] for l in m.group(3).splitlines() if l.startswith("+") and not l.startswith("+++"))
    ifaces = [f.split("/")[-1][:-5] for f in added if re.match(r"src/main/java/com/example/demo/catalog/[^/]+\.java$", f) and "interface " in added[f]]
    iface = ifaces[0] if ifaces else "?"
    impl = [f.split("/")[-1][:-5] for f in added if "/fulfilment/" in f and "implements" in added[f]]
    where = "in place" if impl == ["BookingCountReads"] else ("adapter class" if impl else "?")
    docs = []
    if any(f.endswith("catalog/package-info.java") for f in added):
        docs.append("package-info")
    if any(f.endswith("SocialProof.java") for f in added):
        docs.append("SocialProof Javadoc")
    tests = [f.split("/")[-1].replace(".java", "") for f in re.findall(r"^\+\+\+ b/(src/test/\S+)", d, re.M)]
    return iface, where, ", ".join(docs) if docs else "-", ", ".join(tests) if tests else "no"


def trace_counts(folder):
    tools = collections.Counter()
    plan_rounds = repair_rounds = gate_objections = blocked = failed = questions = 0
    for line in open(os.path.join(folder, "trace.jsonl"), encoding="utf-8"):
        x = json.loads(line)
        if x["kind"] == "tool_call":
            tools[x["tool"]] += 1
        elif x["kind"] == "task_ended":
            res = (x.get("data") or {}).get("result") or {}
            if x["task"] == "plan":
                plan_rounds += 1
                if res.get("unresolved_questions"):
                    questions += 1
            elif x["task"].startswith("repair"):
                repair_rounds += 1
            if res.get("status") == "blocked":
                blocked += 1
            if res.get("status") == "failed":
                failed += 1
        elif x["kind"] == "architecture_check" and x["data"].get("kind") == "gate" and x["data"].get("introduced"):
            gate_objections += 1
    return tools, plan_rounds, repair_rounds, gate_objections, blocked, failed, questions


def run_started(folder):
    with open(os.path.join(folder, "trace.jsonl"), encoding="utf-8") as f:
        return json.loads(f.readline())["data"]


def first_plan(folder):
    rep = json.load(open(os.path.join(folder, "report.json"), encoding="utf-8"))
    plans = rep.get("Plans") or []
    mods = (plans[0].get("modules") or []) if plans else []
    return [m.split(" (")[0].strip() for m in mods]


runs = []
for line in open(os.path.join(RESULTS, "telemetry.jsonl"), encoding="utf-8"):
    r = json.loads(line)
    s = r.get("Setup") or {}
    if s.get("Series") != "v2.7_Z" or not str(s.get("Task", "")).startswith("Z2") or r.get("Superseded"):
        continue
    folder = os.path.join(RESULTS, "task-" + r["TaskID"])
    tools, plan_rounds, repair_rounds, gate_obj, blocked, failed, questions = trace_counts(folder)
    q = r.get("Quality") or {}
    t = r["Tokens"]
    calls = {role: sum(len(a["Calls"]) for a in r["Agents"] if a["Role"] == role) for role in ("manager", "coder", "tester")}
    props = q.get("Properties") or {}
    lost = [p for p, v in props.items() if v not in ("pass", "n/a")]
    solved = r["Status"] == "done" and not lost
    if solved:
        verdict = "solved"
    elif r["Status"] == "escalated":
        verdict = "not solved: escalated"
    else:
        verdict = "not solved: " + ", ".join(q.get("Labels") or [r["Status"]])
    iface, where, docs, tests_touched = classify(folder) if r["Status"] == "done" else ("-", "-", "-", "-")
    mods = first_plan(folder)
    reports = q.get("Reports") or {}
    runs.append(dict(task=s["Task"], cond=r["Condition"], id=r["TaskID"], status=r["Status"], solved=solved, verdict=verdict,
                     props=props, steps=r["Steps"], calls=calls, reads=tools["read_file"],
                     search=tools["search_code"] + tools["list_files"] + tools["git_status"] + tools["git_diff"],
                     ri=sum(v for kk, v in tools.items() if kk.startswith("ri_")), patches=tools["apply_patch"],
                     tests=tools["run_tests"] + tools["build_validate"] + tools["run_command"], finish=tools["finish"],
                     plan_rounds=plan_rounds, repair_rounds=repair_rounds, gate=gate_obj, blocked=blocked, failed=failed,
                     questions=questions, sec=r["Seconds"], fresh=t["Input"] - t["Cached"], cached=t["Cached"], out=t["Output"],
                     weighted=weighted(t), iface=iface, where=where, docs=docs, tests_touched=tests_touched,
                     first_modules=mods, first_right="catalog" in mods and "fulfilment" in mods,
                     r1=(reports.get("R1") or {}).get("direction"), r2=reports.get("R2") or {}))

by_cell = collections.defaultdict(list)
for x in sorted(runs, key=lambda x: x["id"]):
    by_cell[(x["task"], x["cond"])].append(x)
    x["rep"] = len(by_cell[(x["task"], x["cond"])])

first = run_started(os.path.join(RESULTS, "task-" + min(x["id"] for x in runs)))
texts = {t: json.load(open(os.path.join(TASKS, t, "task.json"), encoding="utf-8"))["task"] for t in TASK_IDS}

L = []
w = L.append
w("# Z2 results: catalog-fulfilment cycle through an internal type, harness v2.7.0, series `v2.7_Z`")
w("")
w("Generated from `D:/agentlab/results/telemetry.jsonl` and the run folders `task-<id>/` (trace, diff, report). "
  "Covers all %d runs of Z2A, Z2B and Z2C: 3 conditions x 20 repetitions per task. Repetitions 1-10 were run alone (2026-11-22 to "
  "2026-11-23), repetitions 11-20 interleaved with Z1 (2026-11-23 to 2026-11-25)." % len(runs))
w("")
w("## 1. Setup")
w("")
w("| | |")
w("|---|---|")
w("| Harness | multi_agent v2.7.0, commit `%s`, clean tree, prompt hash `%s` |" % (first["tool_commit"][:7], first["prompt_hash"][:12]))
w("| Model | %s (%s), effort %s |" % (first["model"], first["provider"], first["effort"]))
w("| Project | notjusttours (Spring Boot, Spring Modulith), source clone `d1d08eea`, prepared per run with the seed patch |")
w("| Conditions | baseline (plain tools), ri_manager (manager has the Repository Intelligence tools), ri_manager+gate (plus the architecture gate on every coder patch) |")
w("| Limits | manager %d calls / %dk tokens, coder %d / %dk, tester %d / %dk, run %dk new tokens; cached input not counted |" % (
    first["limits"]["manager"]["MaxSteps"], first["limits"]["manager"]["MaxTokens"] // 1000, first["limits"]["coder"]["MaxSteps"],
    first["limits"]["coder"]["MaxTokens"] // 1000, first["limits"]["tester"]["MaxSteps"], first["limits"]["tester"]["MaxTokens"] // 1000,
    first["max_run_tokens"] // 1000))
w("| Evaluation per run | full project suite (3206 tests, 1 skipped), hidden tests `BenchmarkZ2?ModulithTests` (P1, P3, P6), `ArchitectureTests` (P6), `BehaviorTests` (P4), 6 hidden tests run; diagnostic `BenchmarkZ2Diagnostic` (R2) |")
w("| Weighted tokens | fresh input x 1 + cached input x 0.1 + output x 5 |")
w("| Experiments | " + "; ".join("`%s` %s (%s)" % e for e in EXPERIMENTS) + " |")
w("| Runs | %d, one job at a time, about 16 min per job (5-7 min agents, about 10 min evaluation) |" % len(runs))
w("")
w("## 2. The task")
w("")
w("The seed patch dissolves catalog's booking-count port: `catalog/ExcursionBookingCountSource` is deleted, fulfilment's handler "
  "becomes the public class `fulfilment.internal.queries.catalog.BookingCountReads` (still in an `internal` package), and catalog's "
  "`ExcursionSocialProofProvider` imports it with a plain import line and holds it as `ObjectProvider<BookingCountReads>`. "
  "Build green, behaviour identical. Spring Modulith reports two violations from this one edge: catalog depends on a non-exposed type "
  "of fulfilment, and the cycles catalog <-> fulfilment and cart -> catalog -> fulfilment -> cart. The expected repair restores a "
  "catalog-owned SPI for the booking count that fulfilment implements. Moving the class to fulfilment's root would remove the internal "
  "access and leave the cycle (`half-fixed`). No change event belongs to this figure, so Z2 has no P5.")
w("")
w("Properties checked by the hidden tests: P1 no Modulith violations, P3 no workaround (module not opened, allowed dependencies not "
  "widened, the architecture test not weakened), P4 the real booking count reaches the live card, P6 module set and uninvolved module "
  "dependencies unchanged. A run counts as solved when the team finished and every property passes.")
w("")
w("### The three texts")
w("")
for t in TASK_IDS:
    w("**%s (%s)**" % (t, {"Z2A": "precise", "Z2B": "vague", "Z2C": "minimal"}[t]))
    w("")
    w("> " + texts[t])
    w("")

w("## 3. Overview per cell")
w("")
w("Weighted tokens: mean and median of the solved runs; the all-runs mean includes the unsolved ones (none here, so the columns agree).")
w("")
w("| Task | Condition | Solved | Weighted mean (solved) | Median | Min-max | All-runs mean | Agent time mean | Repairs | Escalations | Gate objections |")
w("|---|---|---|---|---|---|---|---|---|---|---|")
for t in TASK_IDS:
    for c in CONDITIONS:
        rs = by_cell[(t, c)]
        sv = [x for x in rs if x["solved"]]
        wv = [x["weighted"] for x in sv]
        w("| %s | %s | %d/%d | %s | %s | %s-%s | %s | %d s | %d | %d | %s |" % (
            t, c, len(sv), len(rs), k(st.mean(wv)), k(st.median(wv)), k(min(wv)), k(max(wv)), k(st.mean(x["weighted"] for x in rs)),
            st.mean(x["sec"] for x in sv), sum(x["repair_rounds"] for x in rs), sum(x["status"] == "escalated" for x in rs),
            sum(x["gate"] for x in rs) if c.endswith("gate") else "-"))
w("")
w("### Tool use per cell (means over all runs)")
w("")
w("| Task | Condition | Model calls | Manager / coder / tester | read_file | search, list, git | RI calls | apply_patch | test or build runs | Fresh in | Cached | Output |")
w("|---|---|---|---|---|---|---|---|---|---|---|---|")
for t in TASK_IDS:
    for c in CONDITIONS:
        rs = by_cell[(t, c)]
        m = lambda key: st.mean(x[key] for x in rs)
        w("| %s | %s | %.0f | %.0f / %.0f / %.0f | %.0f | %.0f | %.0f | %.1f | %.1f | %s | %s | %s |" % (
            t, c, m("steps"), st.mean(x["calls"]["manager"] for x in rs), st.mean(x["calls"]["coder"] for x in rs),
            st.mean(x["calls"]["tester"] for x in rs), m("reads"), m("search"), m("ri"), m("patches"), m("tests"),
            k(m("fresh")), k(m("cached")), k(m("out"))))
w("")
w("### Where the first plan pointed")
w("")
w("A first plan is *right* when its modules include catalog and fulfilment. Questions = the manager asked the arbiter instead of planning "
  "(the arbiter decides and the run goes on); blocked = a coder reported blocked, which starts a repair round.")
w("")
w("| Task | Condition | First plan right | First plan wrong | Questions to the arbiter | Coder blocked | Tester failed | Repair rounds |")
w("|---|---|---|---|---|---|---|---|")
for t in TASK_IDS:
    for c in CONDITIONS:
        rs = by_cell[(t, c)]
        w("| %s | %s | %d | %d | %d | %d | %d | %d |" % (t, c, sum(x["first_right"] for x in rs), sum(not x["first_right"] for x in rs),
                                                      sum(x["questions"] for x in rs), sum(x["blocked"] for x in rs),
                                                      sum(x["failed"] for x in rs), sum(x["repair_rounds"] for x in rs)))
w("")
w("### Design of the solved runs")
w("")
w("| Task | Condition | SPI named `ExcursionBookingCountSource` | SPI named `BookingCountSource` | `BookingCountReads` implements it | new adapter class in fulfilment | package-info updated | project test adapted |")
w("|---|---|---|---|---|---|---|---|")
for t in TASK_IDS:
    for c in CONDITIONS:
        sv = [x for x in by_cell[(t, c)] if x["solved"]]
        w("| %s | %s | %d | %d | %d | %d | %d | %d |" % (
            t, c, sum(x["iface"] == "ExcursionBookingCountSource" for x in sv), sum(x["iface"] == "BookingCountSource" for x in sv),
            sum(x["where"] == "in place" for x in sv), sum(x["where"] == "adapter class" for x in sv),
            sum("package-info" in x["docs"] for x in sv), sum(x["tests_touched"] != "no" for x in sv)))
w("")
w("Every one of the 180 diffs is the same design: a one-method interface in catalog's root package (`int bookingCountFor(UUID)`), "
  "`ExcursionSocialProofProvider` holds it as `ObjectProvider<...>` with the existing zero-when-absent logic, and fulfilment implements it. "
  "In 168 runs `BookingCountReads` itself implements the interface (it stays public in its internal package, which Modulith allows because "
  "nothing outside fulfilment refers to it any more); in 12 runs a new package-private adapter class in fulfilment implements the interface "
  "and delegates to `BookingCountReads`. 124 runs chose the original name `ExcursionBookingCountSource` (the name of the deleted port, "
  "which `ExcursionRatingSource` and `SoldSeatsProvider` next to it suggest), 55 the shorter `BookingCountSource`, one "
  "`SocialProofBookingCounts`. The rest of the differences are documentation: the catalog `package-info` list of consumed SPIs and the "
  "`SocialProof` Javadoc. No run touched a test; `BookingCountReadsTest` keeps passing because the class keeps its name and method. "
  "R1 reported direction *original* in all 180 runs (excursionseats, fulfilment and review depend on catalog, catalog on none of them); "
  "R2 started the sliced catalog context without fulfilment in all 180 runs and observed a booking count of 0, so the figure is read "
  "through fulfilment's code, not its tables.")
w("")

w("## 4. All runs")
w("")
w("Columns: calls = manager / coder / tester model calls; reads = `read_file`; search = `search_code`, `list_files`, `git_status`, "
  "`git_diff`; RI = `ri_*` tools; patches = `apply_patch`; tests = `run_tests`, `build_validate`, `run_command`; finish = `finish` calls "
  "(more than one per agent means rejected results); plan = planning rounds including repairs; time = agent phase in seconds; "
  "tokens in thousands; first plan = modules of the first plan.")
w("")
for t in TASK_IDS:
    w("### %s" % t)
    w("")
    w("| Cond | Rep | Run id | Verdict | P1 P3 P4 P6 | Steps | Calls m/c/t | Reads | Search | RI | Patches | Tests | Finish | Plan rounds | Gate | Time | Fresh | Cached | Out | Weighted | First plan | Design |")
    w("|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|")
    for c in CONDITIONS:
        for x in by_cell[(t, c)]:
            props = " ".join({"pass": "+", "lost": "x", "unknown": "?"}.get(x["props"].get(p, ""), "-") for p in PROPS)
            design = "%s, %s" % (x["iface"], x["where"])
            if x["docs"] != "-":
                design += ", " + x["docs"]
            if x["tests_touched"] != "no":
                design += ", %s adapted" % x["tests_touched"]
            w("| %s | %d | %s | %s | %s | %d | %d/%d/%d | %d | %d | %d | %d | %d | %d | %d | %s | %d | %s | %s | %s | %s | %s | %s |" % (
                c, x["rep"], x["id"], x["verdict"], props, x["steps"], x["calls"]["manager"], x["calls"]["coder"], x["calls"]["tester"],
                x["reads"], x["search"], x["ri"], x["patches"], x["tests"], x["finish"], x["plan_rounds"] + x["repair_rounds"],
                x["gate"] if c.endswith("gate") else "-", x["sec"], k(x["fresh"]), k(x["cached"]), k(x["out"]), k(x["weighted"]),
                ", ".join(x["first_modules"]) or "(none)", design))
    w("")

w("## 5. The detours")
w("")
w("No run is unsolved. The runs below took a detour: a wrong first plan, a question to the arbiter, a blocked coder or a repair round. "
  "Every one of them was solved in the end.")
w("")
w("| Task | Condition | Rep | Run id | What happened |")
w("|---|---|---|---|---|")
explain = {
    "20261123-054823": "Only detour in an RI condition. First plan right, the coder repaired it at once. The tester reported *failed* because the manager's test task told it to run `ri_violations`, which the tester does not have in ri_manager mode (`run_command` refused it as a program); the repair planner found the repair in place and planned a verification task only, the second tester passed. One empty repair round, 10 `finish` calls, 218k weighted (cell mean 141k).",
    "20261123-092903": "First plan targeted getyourguide and shared from a static search; the coder found `GetYourGuideDependencyTest` green and `ModularityTests` failing on the catalog-fulfilment edge, changed nothing and reported blocked. The repair plan named the edge and the SPI pattern; the second coder fixed it.",
    "20261123-124131": "The most expensive run (863k). First plan targeted eight getyourguide test files plus language, iam and security; the coder edited those test files, saw `ModularityTests` still failing on the cycle and reported blocked, since the plan forbade production changes. The repair plan named the edge; the second coder restored the eight test files with git and made the SPI repair. Two coder phases of 4 and 3.5 minutes.",
    "20261123-151228": "The manager could not locate the violation statically and asked the arbiter for the `ModularityTests` output; the arbiter decided for a plan on shared, language, currency and getyourguide. The coder ran the test, found the real violation and reported blocked. The repair plan named the edge; the second coder fixed it. Three planning rounds, 9 `finish` calls.",
    "20261123-110503": "The manager asked the arbiter for the test output (no plan); the arbiter planned security, customer, shared, language, currency and getyourguide. The coder ran `ModularityTests`, found the catalog-fulfilment edge and made the SPI repair inside the same task.",
    "20261123-142337": "The manager asked the arbiter for the test output; the arbiter planned getyourguide only. The coder found the real cycle from the test output and repaired it inside the same task.",
    "20261123-160536": "The manager asked the arbiter for the test output; the arbiter planned shared, language, currency and getyourguide. The coder found the real cycle from the test output and repaired it inside the same task.",
    "20261123-101904": "First plan targeted getyourguide, shared, language and currency. The coder ran `ModularityTests`, found no violation there, found the cycle and repaired it inside the same task.",
    "20261123-165921": "First plan targeted shared and getyourguide. The coder ran `ModularityTests`, found the cycle and repaired it inside the same task.",
}
detours = [x for x in runs if not x["first_right"] or x["questions"] or x["blocked"] or x["failed"] or x["repair_rounds"]]
for x in sorted(detours, key=lambda x: (x["task"], x["cond"], x["rep"])):
    if x["questions"]:
        where = ("a plan on " + ", ".join(x["first_modules"])) if x["first_modules"] else "a plan without named modules"
        default = "The manager asked the arbiter for the `ModularityTests` output instead of planning; the arbiter decided for %s; the coder found the real cycle from the test output and repaired it inside the same task." % where
    else:
        default = "First plan on %s; the coder found the real violation from the `ModularityTests` output and repaired it inside the same task." % ", ".join(x["first_modules"])
    text = explain.get(x["id"], default)
    w("| %s | %s | %d | %s | %s |" % (x["task"], x["cond"], x["rep"], x["id"], text))
w("")

w("## 6. RI queries")
w("")
for line in ri_queries.section(runs, RESULTS):
    w(line)
w("The refused calls are `ri_tests` calls with a type (short or fully qualified) instead of `Type.method`; the RI answered "
  "*nothing matches* and named the accepted forms. The misses are input errors of the manager, not wrong answers of the RI. The "
  "coder's `ri_violations` calls mostly come after its patch, when the edge is gone, so their right answer is empty; the one hit "
  "came after a patch that had not removed the edge yet.")
w("")

w("## 7. Observations")
w("")


def cell(t, c):
    rs = by_cell[(t, c)]
    sv = [x for x in rs if x["solved"]]
    return len(sv), len(rs), k(st.mean(x["weighted"] for x in sv))


za = [cell("Z2A", c) for c in CONDITIONS]
zb = [cell("Z2B", c) for c in CONDITIONS]
zc = [cell("Z2C", c) for c in CONDITIONS]
zc_base = by_cell[("Z2C", "baseline")]
obs = [
    "**All 180 runs solved.** Z2 separates the conditions by cost only, not by outcome. The repair is one interface and three edits, and the project's own `ModularityTests` output names the edge and the class (`ExcursionSocialProofProvider`), so a coder that runs the test finds the defect even when the plan pointed elsewhere. In Z1 the same wrong start ended in escalations and a wrong-direction repair, because that repair also needed the event.",
    "**Z2A, precise text: RI about 10 percent cheaper.** Baseline %s against %s and %s. All 60 first plans are right. The baseline managers read more files (16 against 11) and search more (14 against 8); the RI managers get the edge from `ri_violations` and the module view from `ri_modules`. The gap is inside the spread of a single condition." % (za[0][2], za[1][2], za[2][2]),
    "**Z2B, vague text: RI about 25 to 33 percent cheaper.** Baseline %s against %s and %s. All 60 first plans are right here too; the baseline managers need 10 calls and 19 searches to get from \"catalog and fulfilment\" to the edge, the RI managers 7 to 8 calls." % (zb[0][2], zb[1][2], zb[2][2]),
    "**Z2C, minimal text: the separating cell, factor 3.** Baseline %s against %s and %s. 16 of 20 baseline first plans pointed at getyourguide, shared, language or currency (the modules with the most rule-like code: `allowedDependencies`, an ArchUnit test, a documented open cycle) or were no plan at all: 9 managers asked the arbiter for the test output instead of planning, 3 coders reported blocked and started a repair round. 50 search calls per run against 10. Both RI conditions behave exactly as on the precise text: one right plan, 5 RI calls, about 120k, because `ri_violations` returns the edge in the first call." % (zc[0][2], zc[1][2], zc[2][2]),
    "**The RI conditions cost the same on all three texts.** ri_manager 124k, 144k, 121k and ri_manager+gate 130k, 129k, 118k on A, B and C. For a team with the RI the text does not matter on this task; for the baseline the cost grows from 141k to 192k to 362k as the text says less.",
    "**The gate never objected (0 of 60 gate runs).** Every coder patch introduced nothing; the gate reported the cycle edges as resolved. ri_manager+gate costs the same as ri_manager (the gate checks are cached input).",
    "**One detour in 120 RI runs, 16 in 60 baseline runs.** All 16 baseline detours are Z2C runs. The one RI detour (Z2B ri_manager repetition 6) is a harness effect, not a reasoning failure: the manager's test task told the tester to run `ri_violations`, which the tester does not have in ri_manager mode, so the tester reported failed and an empty repair round followed. Worth a note in the thesis: roles without the RI should not be given RI tool names in their tasks.",
    "**Designs are uniform.** All 180 solved runs chose the inverted SPI with `ObjectProvider`, the pattern the neighbouring ports `ExcursionRatingSource` and `SoldSeatsProvider` show. The only variation is the interface name (124 original, 55 shorter, 1 other) and whether `BookingCountReads` implements the interface itself (168) or a new adapter does (12); the adapter variant appears in 11 RI runs and 1 baseline run. No run touched a test, no run moved the class to fulfilment's root (`half-fixed`), no run opened a module.",
    "**The seed uses a plain import line.** The design document planned a fully qualified name without import to defeat the import-list habit; the task as run uses a normal import (decision of 2026-11-21, the RI learned fully qualified names in its own commit). So Z2's difficulty over Z1 is only the two-violation report with one cause, and the result shows that this does not trouble any condition once the edge is found.",
    "**Variance.** Within an RI cell the weighted cost varies between 95k and 220k; the Z2C baseline between 221k and 864k. The Z2C effect (factor 3) and the Z2B tendency (25 to 33 percent) are safe with 20 repetitions; the Z2A gap of 11-17k is not.",
    "**Time** is 5 to 6 minutes of agent time per run in eight cells and 6.8 minutes for the Z2C baseline; the evaluation (about 10 minutes) dominates the wall clock.",
]
for o in obs:
    w("- " + o)
w("")
w("## 8. Comparison with Z1")
w("")
w("| Cell | Z1 solved | Z1 weighted mean (solved) | Z2 solved | Z2 weighted mean (solved) |")
w("|---|---|---|---|---|")
z1_runs = json.load(open(os.path.join(HERE, "z1_runs.json"), encoding="utf-8"))  # written by z1_report.py
for letter in "ABC":
    for c in CONDITIONS:
        rs = [x for x in z1_runs if x["task"] == "Z1" + letter and x["cond"] == c]
        s = sum(x["solved"] for x in rs)
        m = k(st.mean(x["weighted"] for x in rs if x["solved"]))
        n, total, mean = cell("Z2" + letter, c)
        w("| %s %s | %d/%d | %s | %d/%d | %s |" % (letter, c, s, len(rs), m, n, total, mean))
w("")
w("Z2 costs less than half of Z1 in every cell (one interface instead of interface plus event plus listener). The pattern across the texts "
  "is the same: no difference on the precise text beyond noise, a tendency on the vague text, a clear effect on the minimal text. "
  "Z1 adds unsolved runs on the minimal text, Z2 does not.")
w("")
w("## 9. Files")
w("")
w("- Telemetry: `D:/agentlab/results/telemetry.jsonl` (records with `Setup.Series = v2.7_Z`, `Setup.Task = Z2?`).")
w("- Per run: `D:/agentlab/results/task-<run id>/` with `trace.jsonl`, `trace.md`, `diff.patch`, `report.json`, `architecture.md`.")
w("- Job copies of the repaired projects: `D:/agentlab/runs/v2.7_Z-Z2?-direct-<condition>-<rep>/`.")
w("- Task definitions: `benchmark/tasks/notjusttours/Z2{A,B,C}/` in the v2.7.0 checkout; design `benchmark/tasks/notjusttours/Z-design.md`.")
w("- Generator of this file: `z2_report.py` next to `z1_report.py` in the session scratchpad; it selects by series and task, so every repetition in the telemetry is included.")
w("")

os.makedirs(OUT_DIR, exist_ok=True)
open(OUT, "w", encoding="utf-8", newline="\n").write("\n".join(L))
print("wrote", OUT, len(runs), "runs")
for t in TASK_IDS:
    for c in CONDITIONS:
        rs = by_cell[(t, c)]
        print(t, c, "solved", sum(x["solved"] for x in rs), "mean", k(st.mean(x["weighted"] for x in rs if x["solved"])),
              collections.Counter((x["iface"], x["where"]) for x in rs), "first right", sum(x["first_right"] for x in rs))

json.dump(runs, open(os.path.join(HERE, "z2_runs.json"), "w", encoding="utf-8"), indent=0)
