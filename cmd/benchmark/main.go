// benchmark prepares and checks the refactoring tasks of the experiment.
//
//	benchmark list    -tasks benchmark/tasks/spring-modular-monolith
//	benchmark prepare -tasks ... -task A1 -source <clone of the project> -dest <new folder>
//	benchmark record  -tasks ... -task C2 -source <clone> -work <folder>
//	benchmark verify  -tasks ... -source <clone> -work <folder> [-task A1,B2] [-out results.md]
//	benchmark flaky   -tasks ... -task Z1A -source <clone> -work <folder>
//	benchmark re-evaluate -tasks ... -runs <results folder> -run <run id> -source <clone> -work <folder>
//	benchmark summary -tasks ... -runs <results folder> -series <name> [-pilots] [-mixed] [-out results.md]
//	benchmark regression -source-smm <clone> -source-nt <clone> -work <folder> -model <model> -effort <effort>
//
// prepare makes the project folder a team works on: the project at the pinned
// commit with the task's setup. It prints the task text; hand it to agentic-se
// with -hidden <task folder>/hidden, so the hidden tests are added for the
// evaluation only.
//
// record runs a task's guard tests on the original project with
// BENCHMARK_RECORD=1: the original program writes the golden files the guard
// tests compare with later, and they are saved with the hidden tests. Nobody
// writes the expected values by hand.
//
// verify proves every task, so that a result can be judged by machines only:
//   - before the change its goal tests fail (and for tasks with a setup, the
//     project's ModularityTests too);
//   - before the change its guard tests pass, in each of three runs, so they
//     are deterministic (for a setup that breaks the build, on the project
//     without the setup);
//   - with the reference solution the whole test suite and the hidden tests
//     pass;
//   - every wrong solution of the task is caught: a hidden test, the
//     ModularityTests or the ArchitectureTests fail, or it does not compile;
//     a task that names the catchers (wrong_solutions_caught_by) is judged by
//     method, and its wrong solutions must compile (wrong.go);
//   - every alternative repair passes the suite and the hidden tests
//     (alternatives.go), and the diagnostic observes what the task expects
//     on its cases (diagnostic.go).
//
// summary prints, per problem, how many runs of each task text and
// condition of a series were solved, why the others were not, the medians
// of cost and time, and what the hidden tests reported (summary.go).
//
// re-evaluate evaluates a finished run's change again on a freshly prepared
// copy, for a run whose evaluation the infrastructure spoiled: a new record
// with the old run's tokens and time, the old one marked superseded
// (reevaluate.go).
//
// flaky runs the suite with the hidden tests three times on the original
// program and prints the methods that failed in any run, for the "flaky"
// list of task.json (flaky.go).
//
// regression is the smoke test of a harness version (regression.go): C2,
// D2 and M2 in every mode, with billed model calls. A version is tagged
// only after its report in benchmark/regression/<version>.md exists.
package main

import (
	"context"
	"flag"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"time"

	"multi_agent/internal/benchmark"
	"multi_agent/internal/tools"
	"multi_agent/internal/tools/testing"
	"multi_agent/internal/version"
)

// stabilityRuns is how often the guard tests run on the original project:
// they must pass every time.
const stabilityRuns = 3

// architectureChecks are the project's own architecture tests. They run with
// the hidden tests on every wrong solution.
var architectureChecks = []string{"ModularityTests", "ArchitectureTests"}

func main() {
	if len(os.Args) < 2 {
		usage()
	}
	command := os.Args[1]
	flags := flag.NewFlagSet(command, flag.ExitOnError)
	tasksFolder := flags.String("tasks", "benchmark/tasks/notjusttours", "the task set")
	taskIDs := flags.String("task", "", "the task, or for verify a list like A1,B2 (empty: all)")
	source := flags.String("source", "", "the project: a snapshot folder or a clone with the pinned commit (default: the repository of project.json when it is a local folder, e.g. test-projects/notjusttours)")
	dest := flags.String("dest", "", "prepare: the new project folder")
	work := flags.String("work", "", "record, verify, flaky, re-evaluate: a folder for the copies of the project")
	runs := flags.String("runs", "", "re-evaluate: the results folder with telemetry.jsonl and the task-<id> folders")
	runID := flags.String("run", "", "re-evaluate: the id of the run to evaluate again")
	pilots := flags.Bool("pilots", false, "summary: count the pilot records (series <name>_pilot) too")
	mixed := flags.Bool("mixed", false, "summary: sum up records of different programs or settings (not one series)")
	out := flags.String("out", "", "verify: also write the results as Markdown into this file")
	sourceSMM := flags.String("source-smm", "", "regression: a clone of spring-modular-monolith")
	sourceNT := flags.String("source-nt", "", "regression: a clone of notjusttours")
	model := flags.String("model", "claude-haiku-5-5", "regression: the model")
	effort := flags.String("effort", "medium", "regression: the effort of every role")
	modes := flags.String("modes", "baseline,ri_manager,ri_manager+gate,repository_intelligence",
		"regression: the conditions, comma-separated; ri_manager+gate runs ri_manager with -gate; repository_intelligence is the control condition")
	series := flags.String("series", "", "regression: passed on to agentic-se (needs a tagged, clean program)")
	reportFile := flags.String("report", "", "regression: the report file; default <work>/regression-<version>.md, outside the repository, "+
		"so that a frozen worktree stays clean (copy it to benchmark/regression/ on the branch afterwards)")
	flags.Parse(os.Args[2:])

	if command == "regression" {
		if *sourceSMM == "" || *sourceNT == "" || *work == "" {
			fail(fmt.Errorf("give -source-smm, -source-nt and -work"))
		}
		options := regressionOptions{
			Sources: map[string]string{"spring-modular-monolith": *sourceSMM, "notjusttours": *sourceNT},
			Work:    *work, Model: *model, Effort: *effort, Modes: strings.Split(*modes, ","), Series: *series,
		}
		report := *reportFile
		if report == "" {
			report = filepath.Join(*work, "regression-"+version.Harness+".md")
		}
		if err := os.MkdirAll(filepath.Dir(report), 0o755); err != nil {
			fail(err)
		}
		passed := regression(context.Background(), options, report)
		fmt.Println("report:", report)
		if !passed {
			os.Exit(1)
		}
		return
	}

	project, tasks, err := benchmark.Load(*tasksFolder)
	if err != nil {
		fail(err)
	}
	if *source == "" {
		*source = localRepository(project)
	}
	ctx := context.Background()
	switch command {
	case "list":
		fmt.Printf("%s @ %s: %d tasks\n", project.Name, project.Commit[:7], len(tasks))
		for _, task := range tasks {
			setup := ""
			if task.SetupPatch != "" {
				setup = " (with setup)"
			}
			fmt.Printf("%s  %-24s %s%s\n", task.ID, task.CategoryName, task.Title, setup)
		}
	case "summary":
		if *runs == "" || *series == "" {
			fail(fmt.Errorf("give -runs and -series"))
		}
		if err := summaryOfSeries(*runs, *series, *pilots, *mixed, *out); err != nil {
			fail(err)
		}
	case "re-evaluate":
		if *runs == "" || *runID == "" || *source == "" || *work == "" {
			fail(fmt.Errorf("give -runs, -run, -source and -work"))
		}
		if err := reEvaluate(ctx, project, tasks, *runs, *runID, *source, *work); err != nil {
			fail(err)
		}
	case "flaky":
		task, err := benchmark.Find(tasks, *taskIDs)
		if err != nil {
			fail(err)
		}
		if *source == "" || *work == "" {
			fail(fmt.Errorf("give -source and -work"))
		}
		if err := flaky(ctx, project, task, *source, filepath.Join(*work, task.ID+"-flaky")); err != nil {
			fail(err)
		}
	case "prepare":
		task, err := benchmark.Find(tasks, *taskIDs)
		if err != nil {
			fail(err)
		}
		if *source == "" || *dest == "" {
			fail(fmt.Errorf("give -source and -dest"))
		}
		if err := benchmark.Prepare(ctx, project, task, *source, *dest); err != nil {
			fail(err)
		}
		fmt.Printf("prepared %s in %s\nhidden tests: %s\n\ntask: %s\n", task.ID, *dest, filepath.Join(task.Folder, task.HiddenTests), task.Task)
		if task.TaskTicket != "" {
			fmt.Printf("\ntask_ticket: %s\n", task.TaskTicket)
		}
	case "record":
		task, err := benchmark.Find(tasks, *taskIDs)
		if err != nil {
			fail(err)
		}
		if *source == "" || *work == "" {
			fail(fmt.Errorf("give -source and -work"))
		}
		if err := record(ctx, project, task, *source, filepath.Join(*work, task.ID+"-record")); err != nil {
			fail(err)
		}
	case "verify":
		if *source == "" || *work == "" {
			fail(fmt.Errorf("give -source and -work"))
		}
		selected := tasks
		if *taskIDs != "" {
			selected = nil
			for _, id := range strings.Split(*taskIDs, ",") {
				task, err := benchmark.Find(tasks, strings.TrimSpace(id))
				if err != nil {
					fail(err)
				}
				selected = append(selected, task)
			}
		}
		text := "| Task | Before: goal tests | Before: guard tests | Before: ModularityTests | After: all tests | After: hidden tests | Wrong solutions | Alternatives | Diagnostic | Verified |\n" +
			"|---|---|---|---|---|---|---|---|---|---|\n"
		allVerified := true
		for _, task := range selected {
			row, verified := verify(ctx, project, task, *source, filepath.Join(*work, task.ID))
			allVerified = allVerified && verified
			fmt.Print(row)
			text += row
			if *out != "" {
				os.WriteFile(*out, []byte(text), 0o644)
			}
		}
		if !allVerified {
			os.Exit(1)
		}
	default:
		usage()
	}
}

// record lets the original program write the golden files of a task's guard
// tests, and saves them with the hidden tests.
func record(ctx context.Context, project benchmark.Project, task benchmark.Task, source, dest string) error {
	if len(task.GuardTests) == 0 {
		return fmt.Errorf("%s has no guard tests", task.ID)
	}
	if err := prepareOriginal(ctx, project, task, source, dest); err != nil {
		return err
	}
	workspace, err := tools.NewWorkspace(dest)
	if err != nil {
		return err
	}
	if _, err := benchmark.CopyHiddenTests(task, dest); err != nil {
		return err
	}
	os.Setenv(benchmark.RecordVariable, "1") // the test runs inherit it
	result := testing.Run(ctx, workspace, task.GuardTests, 15*time.Minute)
	os.Unsetenv(benchmark.RecordVariable)
	if !passed(result) {
		return fmt.Errorf("the guard tests did not pass while recording: %s\n%s", summary(result), result.Text)
	}
	files, err := benchmark.SaveGolden(task, dest)
	if err != nil {
		return err
	}
	fmt.Printf("recorded %s on the original project: %s\nsaved in %s\n", task.ID, strings.Join(files, ", "),
		filepath.Join(task.Folder, task.HiddenTests, "src", "test", "resources", "benchmark", task.ID))
	return nil
}

// verify checks one task and returns its row of the results table.
func verify(ctx context.Context, project benchmark.Project, task benchmark.Task, source, dest string) (string, bool) {
	start := time.Now()
	row := func(cells ...string) string {
		for len(cells) < 9 {
			cells = append(cells, "")
		}
		return "| " + task.ID + " | " + strings.Join(cells, " | ") + " |\n"
	}
	if err := benchmark.Prepare(ctx, project, task, source, dest); err != nil {
		return row("prepare failed: "+oneLine(err.Error()), "", "", "", "", "", "no"), false
	}
	workspace, err := tools.NewWorkspace(dest)
	if err != nil {
		return row(err.Error(), "", "", "", "", "", "no"), false
	}
	hidden, err := benchmark.CopyHiddenTests(task, dest)
	if err != nil {
		return row(err.Error(), "", "", "", "", "", "no"), false
	}

	// Before: the goal tests must fail, and with a setup the project's own
	// architecture check too.
	before := testing.Run(ctx, workspace, benchmark.GoalTests(task, hidden), 10*time.Minute)
	goalsFailBefore := before.Failed+before.Errors > 0 || before.CompilerErrors > 0
	modularity := "–"
	modularityFailsBefore := true
	if task.SetupPatch != "" {
		check := testing.Run(ctx, workspace, []string{"ModularityTests"}, 10*time.Minute)
		modularityFailsBefore = check.Failed+check.Errors > 0 || check.CompilerErrors > 0
		modularity = fmt.Sprintf("%d of %d fail", check.Failed+check.Errors, check.Tests)
		if check.CompilerErrors > 0 {
			modularity = "does not compile"
		}
	}

	// Before: the guard tests must pass, every time. A setup that breaks
	// the build leaves nothing to run them on, so they run on the project
	// without the setup, where they were recorded.
	guards := "–"
	guardsStable := true
	if len(task.GuardTests) > 0 {
		original := workspace
		if task.SetupBreaksBuild {
			base := dest + "-base"
			if err := prepareOriginal(ctx, project, task, source, base); err != nil {
				return row(summary(before), "prepare without the setup failed: "+oneLine(err.Error()), modularity, "", "", "", "no"), false
			}
			if _, err := benchmark.CopyHiddenTests(task, base); err != nil {
				return row(summary(before), err.Error(), modularity, "", "", "", "no"), false
			}
			if original, err = tools.NewWorkspace(base); err != nil {
				return row(summary(before), err.Error(), modularity, "", "", "", "no"), false
			}
		}
		passes := 0
		for i := 0; i < stabilityRuns; i++ {
			if passed(testing.Run(ctx, original, task.GuardTests, 15*time.Minute)) {
				passes++
			}
		}
		guardsStable = passes == stabilityRuns
		guards = fmt.Sprintf("%d of %d runs pass", passes, stabilityRuns)
	}

	// After: the reference solution passes everything.
	if err := benchmark.ApplySolution(ctx, task, dest); err != nil {
		return row(summary(before), guards, modularity, "solution does not apply: "+oneLine(err.Error()), "", "", "no"), false
	}
	all := testing.Run(ctx, workspace, nil, 30*time.Minute)
	after := testing.Run(ctx, workspace, hidden, 15*time.Minute)
	passesAfter := passed(all) && passed(after)

	// Every wrong solution is caught, every alternative repair passes, and
	// the diagnostic observes what the task expects on its cases.
	wrong, wrongCaught := checkWrongSolutions(ctx, project, task, source, dest)
	alternatives, alternativesPass := checkAlternatives(ctx, project, task, source, dest)
	diagnostic, diagnosticFits := checkDiagnostic(ctx, project, task, source, dest)

	verified := goalsFailBefore && guardsStable && modularityFailsBefore && passesAfter && wrongCaught && alternativesPass && diagnosticFits
	result := "yes"
	if !verified {
		result = "**no**"
	}
	return row(summary(before), guards, modularity, summary(all), summary(after), wrong, alternatives, diagnostic,
		fmt.Sprintf("%s (%.0f s)", result, time.Since(start).Seconds())), verified
}

// prepareOriginal makes the project the guard tests run on before the
// change: the prepared task, or the project without the setup when the
// setup breaks the build.
func prepareOriginal(ctx context.Context, project benchmark.Project, task benchmark.Task, source, dest string) error {
	if task.SetupBreaksBuild || task.GoldenOnOriginal {
		return benchmark.PrepareBase(ctx, project, source, dest)
	}
	return benchmark.Prepare(ctx, project, task, source, dest)
}

// passed is true when tests ran and none failed.
func passed(s testing.Summary) bool {
	return s.Problem == "" && s.Tests > 0 && s.Failed+s.Errors == 0 && s.CompilerErrors == 0
}

func summary(s testing.Summary) string {
	switch {
	case s.Problem != "":
		return oneLine(s.Problem)
	case s.CompilerErrors > 0:
		return fmt.Sprintf("%d compiler errors", s.CompilerErrors)
	}
	return fmt.Sprintf("%d run, %d fail", s.Tests, s.Failed+s.Errors)
}

func oneLine(text string) string {
	text = strings.Join(strings.Fields(text), " ")
	if len(text) > 120 {
		return text[:120] + "..."
	}
	return text
}

func usage() {
	fmt.Fprintln(os.Stderr, "usage: benchmark list|prepare|record|verify|flaky|re-evaluate|summary -tasks <task set> ..., or benchmark regression -source-smm <clone> -source-nt <clone> -work <folder>")
	os.Exit(2)
}

func fail(err error) {
	fmt.Fprintln(os.Stderr, "benchmark:", err)
	os.Exit(1)
}
