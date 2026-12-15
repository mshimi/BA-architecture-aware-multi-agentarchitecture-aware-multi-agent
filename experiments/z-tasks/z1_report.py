"""Writes the full Z1 report (series v2.7_Z, tasks Z1A/Z1B/Z1C) as Markdown from telemetry.jsonl and the run folders."""
import collections
import json
import os
import re
import statistics as st

import ri_queries
import sys

# the full run folders (with trace.jsonl), not the copy in runs/
RESULTS = sys.argv[1] if len(sys.argv) > 1 else "D:/agentlab/results"
OUT_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "results")
OUT = os.path.join(OUT_DIR, "Z1-results.md")
TASKS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "benchmark", "tasks", "notjusttours")
CONDITIONS = ["baseline", "ri_manager", "ri_manager+gate"]
EXPERIMENTS = [("fe055674", "repetition 1", "2026-11-21 10:11-12:40"), ("b6c601d1", "repetitions 2-3", "2026-11-21 12:42-17:31"),
               ("7908071f", "repetitions 4-10", "2026-11-21 17:32 - 2026-11-22 10:30"),
               ("7dd4c5ba", "repetitions 11-15, Z1 and Z2 together", "2026-11-23 18:19 - 2026-11-24 19:34"),
               ("69433541", "repetitions 16-20, Z1 and Z2 together", "2026-11-24 20:31 - 2026-11-25 21:30; one job lost to a DNS outage"),
               ("a62941d4", "retry of the lost job Z1B ri_manager 16", "2026-11-26 06:26-06:40")]


def weighted(t):
    return (t["Input"] - t["Cached"]) + t["Cached"] * 0.1 + t["Output"] * 5


def k(n):
    return "%dk" % round(n / 1000)


def classify(folder):
    """Design variant of a run from its diff.patch."""
    p = os.path.join(folder, "diff.patch")
    if not os.path.exists(p):
        return "no diff", "-", "-"
    d = open(p, encoding="utf-8", errors="replace").read()
    rating_removed = bool(re.search(r"^-\s*record RatingChanged", d, re.M))
    new_files = re.findall(r"^\+\+\+ b/(src/main/java/com/example/demo/\S+)", d, re.M)
    added = dict()
    for m in re.finditer(r"^diff --git a/(\S+) b/(\S+)\n(.*?)(?=^diff --git|\Z)", d, re.M | re.S):
        added[m.group(2)] = "\n".join(l[1:] for l in m.group(3).splitlines() if l.startswith("+") and not l.startswith("+++"))
    review_added = "\n".join(v for f, v in added.items() if "/review/" in f)
    published = set(re.findall(r"publishEvent\(new ([\w.]+)\(", review_added))
    review_root_ifaces = [f for f, v in added.items() if re.match(r"src/main/java/com/example/demo/review/[^/]+\.java$", f) and f in new_files and "interface " in v]
    if "@ApplicationModuleListener" in review_added and "publishEvent" not in review_added:
        variant = "push"
    elif "@EventListener" in review_added and published:
        variant = "relay"
    elif review_root_ifaces and not published:
        variant = "flipped"
    elif "ReviewEvent.RatingChanged" in published and len(published) > 1:
        variant = "dual publish"
    elif published:
        variant = "inverted SPI"
    else:
        variant = "other"
    tests = [f.split("/")[-1].replace(".java", "") for f in re.findall(r"^\+\+\+ b/(src/test/\S+)", d, re.M)]
    tests_touched = ", ".join(tests) if tests else "no"
    return variant, "removed" if rating_removed else "kept", tests_touched


def trace_counts(folder):
    tools = collections.Counter()
    plan_rounds = repair_rounds = gate_objections = 0
    for line in open(os.path.join(folder, "trace.jsonl"), encoding="utf-8"):
        x = json.loads(line)
        if x["kind"] == "tool_call":
            tools[x["tool"]] += 1
        elif x["kind"] == "task_ended":
            if x["task"] == "plan":
                plan_rounds += 1
            elif x["task"].startswith("repair"):
                repair_rounds += 1
        elif x["kind"] == "architecture_check" and x["data"].get("kind") == "gate" and x["data"].get("introduced"):
            gate_objections += 1
    return tools, plan_rounds, repair_rounds, gate_objections


def run_started(folder):
    with open(os.path.join(folder, "trace.jsonl"), encoding="utf-8") as f:
        return json.loads(f.readline())["data"]


runs = []
for line in open(os.path.join(RESULTS, "telemetry.jsonl"), encoding="utf-8"):
    r = json.loads(line)
    s = r.get("Setup") or {}
    if s.get("Series") != "v2.7_Z" or not str(s.get("Task", "")).startswith("Z1") or r.get("Superseded"):
        continue
    folder = os.path.join(RESULTS, "task-" + r["TaskID"])
    tools, plan_rounds, repair_rounds, gate_obj = trace_counts(folder)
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
    variant, rating, tests_touched = classify(folder) if r["Status"] == "done" else ("-", "-", "-")
    runs.append(dict(task=s["Task"], cond=r["Condition"], id=r["TaskID"], status=r["Status"], solved=solved, verdict=verdict,
                     props=q.get("Properties") or {}, steps=r["Steps"], calls=calls, reads=tools["read_file"],
                     search=tools["search_code"] + tools["list_files"] + tools["git_status"] + tools["git_diff"],
                     ri=sum(v for kk, v in tools.items() if kk.startswith("ri_")), patches=tools["apply_patch"],
                     tests=tools["run_tests"] + tools["build_validate"] + tools["run_command"], finish=tools["finish"],
                     plan_rounds=plan_rounds, repair_rounds=repair_rounds, gate=gate_obj, sec=r["Seconds"],
                     fresh=t["Input"] - t["Cached"], cached=t["Cached"], out=t["Output"], weighted=weighted(t),
                     variant=variant, rating=rating, tests_touched=tests_touched))

# repetition number: order of the records within a cell
by_cell = collections.defaultdict(list)
for x in sorted(runs, key=lambda x: x["id"]):
    by_cell[(x["task"], x["cond"])].append(x)
    x["rep"] = len(by_cell[(x["task"], x["cond"])])

first = run_started(os.path.join(RESULTS, "task-" + runs[0]["id"]))
texts = {t: json.load(open(os.path.join(TASKS, t, "task.json"), encoding="utf-8"))["task"] for t in ("Z1A", "Z1B", "Z1C")}

L = []
w = L.append
w("# Z1 results: catalog-review cycle repair, harness v2.7.0, series `v2.7_Z`")
w("")
w("Generated from `D:/agentlab/results/telemetry.jsonl` and the run folders `task-<id>/` (trace, diff). "
  "Covers all %d runs of Z1A, Z1B and Z1C: 3 conditions x 20 repetitions per task. Repetitions 1-10 were run alone (2026-11-21 to "
  "2026-11-22), repetitions 11-20 interleaved with Z2 (2026-11-23 to 2026-11-25). One job of repetitions 16-20 broke off before its "
  "first model call because of a DNS outage on the machine; it is not a run and was repeated in a retry experiment." % len(runs))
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
w("| Evaluation per run | full project suite (3207 tests), hidden tests `BenchmarkZ1?ModulithTests` (4), `ArchitectureTests` (1), `BehaviorTests` (2), diagnostic `BenchmarkZ1Diagnostic` |")
w("| Weighted tokens | fresh input x 1 + cached input x 0.1 + output x 5 |")
w("| Experiments | " + "; ".join("`%s` %s (%s)" % e for e in EXPERIMENTS) + " |")
w("| Runs | %d, one job at a time, about 15 min per solved job (6-7 min agents, 9 min evaluation) |" % len(runs))
w("")
w("## 2. The task")
w("")
w("The seed patch removes catalog's inverted review port: catalog's `ExcursionSocialProofProvider` calls review's `ReviewQueries` "
  "directly and catalog's `LiveExcursionListener` listens to `ReviewEvent.RatingChanged`, while review keeps depending on catalog. "
  "Spring Modulith reports the cycle (a group cart, catalog, fulfilment, review with 6 cyclic edges). The expected repair restores a "
  "catalog-owned SPI for the review figures plus the change event, implemented and published by review.")
w("")
w("Properties checked by the hidden tests: P1 no Modulith violations, P3 no workaround (module not opened, allowed dependencies not "
  "widened, the architecture test not weakened), P4 real figures reach the live card, P5 the card refreshes after a review change, "
  "P6 module set and uninvolved module dependencies unchanged. A run counts as solved when the team finished and every property passes.")
w("")
w("### The three texts")
w("")
for t in ("Z1A", "Z1B", "Z1C"):
    w("**%s (%s)**" % (t, {"Z1A": "precise", "Z1B": "vague", "Z1C": "minimal"}[t]))
    w("")
    w("> " + texts[t])
    w("")

w("## 3. Overview per cell")
w("")
w("Weighted tokens: mean and median of the solved runs; the all-runs mean includes the unsolved ones.")
w("")
w("| Task | Condition | Solved | Weighted mean (solved) | Median | Min-max | All-runs mean | Agent time mean | Repairs | Escalations | Gate objections |")
w("|---|---|---|---|---|---|---|---|---|---|---|")
for t in ("Z1A", "Z1B", "Z1C"):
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
for t in ("Z1A", "Z1B", "Z1C"):
    for c in CONDITIONS:
        rs = by_cell[(t, c)]
        m = lambda key: st.mean(x[key] for x in rs)
        w("| %s | %s | %.0f | %.0f / %.0f / %.0f | %.0f | %.0f | %.0f | %.1f | %.1f | %s | %s | %s |" % (
            t, c, m("steps"), st.mean(x["calls"]["manager"] for x in rs), st.mean(x["calls"]["coder"] for x in rs),
            st.mean(x["calls"]["tester"] for x in rs), m("reads"), m("search"), m("ri"), m("patches"), m("tests"),
            k(m("fresh")), k(m("cached")), k(m("out"))))
w("")
w("### Design variants of the solved runs")
w("")
w("| Task | Condition | inverted SPI | dual publish | relay | push | project test adapted |")
w("|---|---|---|---|---|---|---|")
for t in ("Z1A", "Z1B", "Z1C"):
    for c in CONDITIONS:
        sv = [x for x in by_cell[(t, c)] if x["solved"]]
        cnt = collections.Counter(x["variant"] for x in sv)
        w("| %s | %s | %d | %d | %d | %d | %d |" % (t, c, cnt["inverted SPI"], cnt["dual publish"], cnt["relay"], cnt["push"],
                                                sum(x["tests_touched"] != "no" for x in sv)))
w("")
w("Variants: *inverted SPI* = catalog owns the figures interface and the change event, review implements the interface and publishes "
  "the event, `RatingChanged` removed. *dual publish* = the same, but review keeps `RatingChanged` and publishes both events (the old "
  "one has no listener left). *relay* = the inverted SPI, but review keeps `RatingChanged` and a synchronous review listener republishes "
  "it as the catalog event. *push* = catalog exposes a refresh port and a review listener on `RatingChanged` calls it; the figures "
  "still come through a catalog-owned SPI. All four pass every property; the task text of Z1A recommends the inverted SPI. "
  "The adapted project test is always `SeedExcursionReviewsUseCaseTest`, which asserts the published events and was changed to the "
  "new event type or filtered to `RatingChanged`; none of the changes weakens an assertion. The unsolved Z1C baseline run 10 used a "
  "fifth design, *flipped*: review owns ports that catalog and fulfilment implement, which changes fulfilment (P6 lost). The unsolved "
  "Z1C ri_manager+gate run 11 used the inverted SPI for catalog and review but also moved fulfilment's review port "
  "`BookingReviewFacts` into review, so fulfilment changed as well (P6 lost).")
w("")

w("## 4. All runs")
w("")
w("Columns: calls = manager / coder / tester model calls; reads = `read_file`; search = `search_code`, `list_files`, `git_status`, "
  "`git_diff`; RI = `ri_*` tools; patches = `apply_patch`; tests = `run_tests`, `build_validate`, `run_command`; finish = `finish` calls "
  "(more than one per agent means rejected results); plan = planning rounds including repairs; time = agent phase in seconds; "
  "tokens in thousands.")
w("")
for t in ("Z1A", "Z1B", "Z1C"):
    w("### %s" % t)
    w("")
    w("| Cond | Rep | Run id | Verdict | P1 P3 P4 P5 P6 | Steps | Calls m/c/t | Reads | Search | RI | Patches | Tests | Finish | Plan rounds | Gate | Time | Fresh | Cached | Out | Weighted | Design |")
    w("|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|")
    for c in CONDITIONS:
        for x in by_cell[(t, c)]:
            props = " ".join({"pass": "+", "lost": "x", "unknown": "?"}.get(x["props"].get(p, ""), "-") for p in ("P1", "P3", "P4", "P5", "P6"))
            design = x["variant"]
            if x["tests_touched"] != "no":
                design += ", %s adapted" % x["tests_touched"]
            w("| %s | %d | %s | %s | %s | %d | %d/%d/%d | %d | %d | %d | %d | %d | %d | %d | %s | %d | %s | %s | %s | %s | %s |" % (
                c, x["rep"], x["id"], x["verdict"], props, x["steps"], x["calls"]["manager"], x["calls"]["coder"], x["calls"]["tester"],
                x["reads"], x["search"], x["ri"], x["patches"], x["tests"], x["finish"], x["plan_rounds"] + x["repair_rounds"],
                x["gate"] if c.endswith("gate") else "-", x["sec"], k(x["fresh"]), k(x["cached"]), k(x["out"]), k(x["weighted"]), design))
    w("")

w("## 5. The unsolved runs")
w("")
w("| Task | Condition | Rep | Run id | What happened |")
w("|---|---|---|---|---|")
explain = {
    "20261121-160341": "First plan targeted security and getyourguide (wrong modules); the arbiter accepted a second plan with the same target; the coder found that the failing rules are the catalog cycles, changed nothing and reported blocked after 21 calls; the repair planner produced an empty task list (\"cannot plan a safe repair\"). No diff. Verdict: did not finish.",
    "20261121-205454": "The manager understood the task (inverted SPI) but wrote its plan as tagged text inside one field, so the result had no `modules` and no `tasks`; `finish` rejected it 7 times with the same message and the manager ran out of its token budget after 15 calls and 113 s. No coder started, no diff. Verdict: did not finish (output-format failure).",
    "20261122-095658": "The team finished and the suite, P1, P3, P4 and P5 pass, but the repair went the other way round (flipped): review now owns ports `ExcursionCatalog`, `ExcursionReviewRecorder` and `BookingReviewFacts` that catalog and fulfilment implement, catalog keeps calling `ReviewQueries` and listening to `RatingChanged`. fulfilment, a module the task does not involve, gained a dependency on review, so P6 (uninvolved modules unchanged) is lost. Verdict: not solved, label collateral. R1 direction: mixed.",
    "20261124-034559": "The only unsolved RI run. `ri_violations` showed the cycle group cart, catalog, fulfilment, review, and the manager planned catalog, review and fulfilment: cut the catalog -> review edge with the inverted SPI (`ExcursionReviewStatsSource`, `ExcursionRatingChanged`) and, in the same plan, cut the review -> fulfilment edge by moving fulfilment's port `BookingReviewFacts` into review, where fulfilment now implements it. 18 files changed, the suite and P1, P3, P4, P5 pass, the gate objected to nothing (every edge was resolved, none introduced), but fulfilment, a module the repair did not need, now depends on review: P6 lost. Verdict: not solved, label collateral. R1 direction: original. 549k weighted against a cell mean of 288k.",
}
for x in sorted((x for x in runs if not x["solved"]), key=lambda x: (x["task"], x["cond"], x["rep"])):
    text = explain.get(x["id"], "The manager asked the arbiter a question instead of planning; after the arbiter's answer it asked again, which ends the run as escalated (no user exists in the experiment). No diff, no verdict recorded (`Solved` empty).")
    w("| %s | %s | %d | %s | %s |" % (x["task"], x["cond"], x["rep"], x["id"], text))
w("")
w("The escalated runs carry no verdict in the data. For the count they are treated here as not solved: the team handed the task back "
  "without a repair. This has to be stated in the thesis (\"escalated = not solved\"), or the runs are listed separately.")
w("")

w("## 6. RI queries")
w("")
for line in ri_queries.section(runs, RESULTS):
    w(line)
w("The refused calls name a target the RI does not resolve by its rules: `ri_tests` and `ri_trace` take a method as "
  "`Type.method` (`ri_trace` also a type), and the managers gave a type, a package or a nested event type instead, in 7 calls a method that is not in the production code; the RI answered "
  "*nothing matches* and named the accepted forms. The misses are input errors of the manager, not wrong answers of the RI. The "
  "empty `ri_violations` answers of the managers are follow-up calls filtered by `kinds` or `scope` (for example only "
  "`not_allowed` and `internal_access`), whose right answer is empty, because the only violation is the cycle; the coder's calls "
  "come after its patch, when the cycle is gone (the one hit came before the patch and showed the cycle).")
w("")

w("## 7. Observations")
w("")
def cell(t, c):
    rs = by_cell[(t, c)]
    sv = [x for x in rs if x["solved"]]
    return len(sv), len(rs), k(st.mean(x["weighted"] for x in sv))


za = [cell("Z1A", c) for c in CONDITIONS]
zb = [cell("Z1B", c) for c in CONDITIONS]
zc = [cell("Z1C", c) for c in CONDITIONS]
obs = [
    "**Z1A, precise text: no difference between the conditions.** %d, %d and %d of 20 solved, weighted means %s, %s and %s, one planning round everywhere, no repair, no gate objection. The text names the modules and the event, so every manager locates the defect in a few calls. The one failure is an output-format failure of the manager, not a reasoning failure." % (za[0][0], za[1][0], za[2][0], za[0][2], za[1][2], za[2][2]),
    "**Z1B, vague text: all 60 solved, RI about 10 percent cheaper.** Baseline %s against %s and %s. The baseline managers find the cycle from `git_status`/`git_diff` and searches (23 search calls per run), the RI managers from `ri_violations` and `ri_modules` with 19 searches and 9-10 RI calls. The gap lies inside the spread of a single condition, so it is a tendency, not a result on its own." % (zb[0][2], zb[1][2], zb[2][2]),
    "**Z1C, minimal text: the separating cell.** Baseline solved %d of 20 at a weighted mean of %s for the solved runs; 8 of the 14 solved runs needed a repair round after a wrong first plan (10 repair rounds in 20 runs). 6 runs are not solved: one coder blocked and no repair plan, four escalations after a wrong or missing location, and one repair in the wrong direction that changed fulfilment (P6 lost). ri_manager solved 20 of 20 at %s and ri_manager+gate 19 of 20 at %s, the same cost as on the precise text, because `ri_violations` gives the cycle with source and target in the first call. The one unsolved RI run also repaired an edge the task did not ask for (P6 lost). The effect of RI grows as the text says less." % (zc[0][0], zc[0][2], zc[1][2], zc[2][2]),
    "**RI replaces searching, it does not reduce fresh input.** The RI manager makes 9-10 RI calls per run and fewer search calls (14 against 21 on Z1A, 19 against 23 on Z1B, 20 against 52 on Z1C) and reads fewer files, but the RI answers are new input, so the fresh input per run stays near 100k in every RI cell. The baseline's fresh input grows from 101k (Z1A) to 117k (Z1B) to 179k (Z1C). The saving appears only where the baseline otherwise searches long or needs extra planning rounds.",
    "**The gate objected once in 60 gate runs.** In Z1B repetition 6 (`20261122-013618`) the coder's intermediate patch let review use an internal catalog type (`ExcursionReviewFacts`); the gate reported the introduced internal access, the coder corrected it in the same run and the run was solved without a repair round. In the other 59 gate runs the coders introduced nothing, so ri_manager+gate behaves like ri_manager plus the cost of the checks (more cached input, slightly more patches). One catch is an existence proof, not a measurable effect. The gate did not catch the collateral change of Z1C repetition 11: it checks for introduced violations, and moving a port between modules introduces none.",
    "**Repair rounds in the RI conditions were rare and short.** Three of 120 RI runs needed one repair round: Z1B gate repetitions 9 and 18 (both dual-publish designs; the project test `SeedExcursionReviewsUseCaseTest` counts the published events and failed on the second event, the coder reported blocked, the repair coder filtered the test to `RatingChanged`) and Z1C ri_manager repetition 10 (the coder reported blocked, the second plan succeeded). Baseline Z1C needed 10 repair rounds in 20 runs.",
    "**Quality of the solved runs is uniform, the designs are not.** Every solved diff is one of four valid designs (inverted SPI, dual publish, relay, push), all properties pass, no project test was weakened. 37 of the 39 solved baseline runs on Z1A and Z1B chose the inverted SPI (2 push on Z1B). On the vague text the RI managers chose the push design in 25 of 40 solved runs (15 of 20 for ri_manager, 10 of 20 for ri_manager+gate), on the minimal text in 13 of 39: the RI module view shows them the existing catalog ports, and they add a refresh port next to them instead of moving the event. A point for the qualitative part: RI changes which valid repair the team picks.",
    "**Variance.** Within a condition the weighted cost varies by a factor of up to 1.9 on the same task and text (Z1A baseline 221k-429k, Z1A gate 230k-429k). Differences of 10-20k between means are below this noise; the 20 repetitions make the Z1C effect (about 2x cost and 6 unsolved baseline runs against 1 RI run) and the null result of Z1A safe, nothing finer.",
    "**Time** is flat at 6.5-7 minutes of agent time per solved run in eight cells and 9.3 minutes for the Z1C baseline; the evaluation (about 9 minutes) dominates the wall clock.",
]
for o in obs:
    w("- " + o)
w("")
w("## 8. Files")
w("")
w("- Telemetry: `D:/agentlab/results/telemetry.jsonl` (records with `Setup.Series = v2.7_Z`, `Setup.Task = Z1?`).")
w("- Per run: `D:/agentlab/results/task-<run id>/` with `trace.jsonl`, `trace.md`, `diff.patch`, `report.json`, `architecture.md`.")
w("- Job copies of the repaired projects: `D:/agentlab/runs/v2.7_Z-Z1?-direct-<condition>-<rep>/`.")
w("- Task definitions: `benchmark/tasks/notjusttours/Z1{A,B,C}/` in the v2.7.0 checkout; design `benchmark/tasks/notjusttours/Z-design.md`.")
w("- Cell summary command: `go run ./cmd/benchmark summary -series v2.7_Z` in the harness.")
w("")

os.makedirs(OUT_DIR, exist_ok=True)
open(OUT, "w", encoding="utf-8", newline="\n").write("\n".join(L))
print("wrote", OUT, len(runs), "runs")
for t in ("Z1A", "Z1B", "Z1C"):
    for c in CONDITIONS:
        print(t, c, collections.Counter(x["variant"] for x in by_cell[(t, c)] if x["solved"]), "rating kept", sum(x["rating"] == "kept" for x in by_cell[(t, c)]), "tests", sum(x["tests_touched"] == "yes" for x in by_cell[(t, c)]))

json.dump(runs, open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "z1_runs.json"), "w", encoding="utf-8"), indent=0)
