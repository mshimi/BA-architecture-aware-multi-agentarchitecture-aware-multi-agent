// Package testing runs the project's tests with its build tool and reports
// which failed and why.
package testing

import (
	"context"
	"encoding/json"
	"fmt"
	"strings"
	"time"

	"multi_agent/internal/tools"
	"multi_agent/internal/tools/build"
)

// Limits of a test run. Spring Boot tests take minutes.
const (
	defaultTimeout    = 10 * time.Minute
	maxTimeout        = 30 * time.Minute
	maxTests          = 50 // test selectors per call
	maxListedFailures = 20
)

// RunTests is run_tests: it runs the project's tests, all or some.
type RunTests struct {
	Workspace *tools.Workspace
}

func (RunTests) Name() string                 { return "run_tests" }
func (RunTests) Capability() tools.Capability { return tools.CapabilityExecute }

func (RunTests) Description() string {
	return "Runs the project's tests with its build tool (Maven, Gradle or go test) and reports how many passed, " +
		"failed and were skipped, with the message and the start of the stack trace of each failure. " +
		"Without tests it runs all of them, which can take minutes; name the tests that matter, e.g. the ones ri_tests finds. " +
		"When the code does not compile, it lists the compiler errors instead."
}

// Limit: run_tests bounds its own report (the counts, at most 20 failures
// of a few lines, the compiler errors, a short output tail), and the
// failures must never be cut, so the catalog does not cut it.
func (RunTests) Limit() tools.Limit {
	return tools.Limit{MaxBytes: 0}
}

func (RunTests) Schema() tools.Schema {
	return tools.Object(map[string]tools.Schema{
		"tests": tools.Array(fmt.Sprintf("The tests to run, at most %d: a test class (OrderServiceTest, or with its package com.shop.OrderServiceTest), "+
			"one method of it (OrderServiceTest#placesOrder), or for Go a test function (TestPlaceOrder). \"*\" is a wildcard. Empty runs all tests.", maxTests),
			tools.String("A test class, Class#method, or Go test function.")),
		"timeout_seconds": tools.Integer(fmt.Sprintf("Stop the tests after this many seconds; default %d, at most %d.",
			int(defaultTimeout.Seconds()), int(maxTimeout.Seconds())), 1),
	})
}

func (r RunTests) Call(ctx context.Context, args json.RawMessage) tools.Result {
	var input struct {
		Tests          []string `json:"tests"`
		TimeoutSeconds int      `json:"timeout_seconds"`
	}
	if message, ok := tools.DecodeArguments(args, &input); !ok {
		return tools.ErrorResult(message)
	}
	if len(input.Tests) > maxTests {
		return tools.ErrorResult(fmt.Sprintf("give at most %d tests per call", maxTests))
	}
	for _, test := range input.Tests {
		if !validSelector(test) {
			return tools.ErrorResult(fmt.Sprintf("%q is not a test name; give a class (OrderServiceTest), Class#method or a Go test function (TestPlaceOrder)", test))
		}
	}
	if info, ok := tools.CallFrom(ctx); ok {
		selectors, message := r.guarded(info, input.Tests)
		if message != "" {
			return tools.ErrorResult(message)
		}
		input.Tests = selectors
	}
	timeout := defaultTimeout
	if input.TimeoutSeconds > 0 {
		timeout = min(time.Duration(input.TimeoutSeconds)*time.Second, maxTimeout)
	}
	started := time.Now()
	summary := Run(ctx, r.Workspace, input.Tests, timeout)
	if summary.Problem != "" {
		return tools.ErrorResult(summary.Problem)
	}
	result := tools.Result{Content: summary.Text, Seconds: time.Since(started).Seconds()}
	for _, class := range summary.Classes {
		result.Classes = append(result.Classes, tools.TestClass{Class: class.Class, Tests: class.Tests, Failed: class.Failed})
	}
	return result
}

// guarded applies the guards the call asks for (see guard) and counts the
// run when the caller has a limit (countRun); it returns the tests to run
// or the refusal.
func (r RunTests) guarded(info tools.CallInfo, selectors []string) ([]string, string) {
	var testClasses map[string]bool
	if info.MaxTestRuns > 0 {
		if system, message := build.Detect(r.Workspace.Root()); message == "" && system.Name != "go" {
			testClasses = testClassNames(r.Workspace)
		}
	}
	selectors, message := guard(info, selectors, testClasses)
	if message != "" {
		return nil, message
	}
	if message := countRun(info, selectors); message != "" {
		return nil, message
	}
	return selectors, ""
}

// Summary is a test run in numbers.
type Summary struct {
	Tests          int // tests that ran
	Passed         int
	Failed         int
	Errors         int
	Skipped        int
	CompilerErrors int            // the code did not compile, so some or all tests did not run
	ExitCode       int            // of the build tool
	Classes        []ClassResult  // per test class, sorted by class
	Methods        []MethodResult // per test method, sorted by class and method
	Text           string         // the report run_tests shows the model
	Problem        string         // the build tool could not run or did not finish
}

// Run runs the given tests, or all with none given, as run_tests does; the
// evaluation after a task uses it too. The selectors must be valid (see
// validSelector).
func Run(ctx context.Context, workspace *tools.Workspace, selectors []string, timeout time.Duration) Summary {
	system, message := build.Detect(workspace.Root())
	if message != "" {
		return Summary{Problem: message}
	}

	// Only this run's reports count: the old ones are removed first (they are
	// build output), and reports older than the run are not read, with a
	// second's margin for file systems that store coarse times. The margin
	// alone is not enough: a run right after another would count the other
	// run's reports too.
	removeReports(workspace.Root(), reportFolders(system))
	started := time.Now().Add(-time.Second)
	result, message := system.Run(ctx, workspace, testArgs(system, selectors), timeout)
	if message != "" {
		return Summary{Problem: message}
	}

	output := result.Stdout + "\n" + result.Stderr
	var outcomes []testOutcome
	if system.Name == "go" {
		outcomes = goTestOutcomes(result.Stdout)
		output = goTestText(result.Stdout) + "\n" + result.Stderr
	} else {
		outcomes = junitOutcomes(workspace.Root(), reportFolders(system), started)
	}
	errors := build.CompilerErrors(output, workspace)
	summary := Summary{Tests: len(outcomes), CompilerErrors: len(errors), ExitCode: result.ExitCode,
		Classes: classesOf(outcomes), Methods: methodsOf(outcomes), Text: report(system, outcomes, result.ExitCode, errors, output)}
	for _, outcome := range outcomes {
		switch outcome.status {
		case "passed":
			summary.Passed++
		case "failed":
			summary.Failed++
		case "error":
			summary.Errors++
		case "skipped":
			summary.Skipped++
		}
	}
	return summary
}

// report sums up a test run: the counts, then each failure.
func report(system build.System, outcomes []testOutcome, exitCode int, errors []build.CompilerError, output string) string {
	counts := map[string]int{}
	var failures []testOutcome
	for _, outcome := range outcomes {
		counts[outcome.status]++
		if outcome.status == "failed" || outcome.status == "error" {
			failures = append(failures, outcome)
		}
	}

	var text strings.Builder
	switch {
	case len(outcomes) == 0 && len(errors) > 0:
		fmt.Fprintf(&text, "the tests did not run (%s): the code does not compile\n", system.Name)
		build.WriteCompilerErrors(&text, errors)
		return text.String()
	case len(outcomes) == 0 && exitCode == 0:
		fmt.Fprintf(&text, "no tests ran (%s); check the test names, ri_tests finds the tests of a method\n", system.Name)
		return text.String()
	case len(outcomes) == 0:
		fmt.Fprintf(&text, "the tests did not run (%s): the build failed\n", system.Name)
		build.WriteOutputTail(&text, output)
		return text.String()
	}

	fmt.Fprintf(&text, "%d tests (%s): %d passed, %d failed, %d errors, %d skipped\n",
		len(outcomes), system.Name, counts["passed"], counts["failed"], counts["error"], counts["skipped"])
	for i, failure := range failures {
		if i == maxListedFailures {
			fmt.Fprintf(&text, "\n... and %d more failures; run them by name to see why\n", len(failures)-maxListedFailures)
			break
		}
		fmt.Fprintf(&text, "\n%s %s\n", strings.ToUpper(failure.status), failure.name)
		if failure.message != "" {
			text.WriteString("\t" + strings.ReplaceAll(failure.message, "\n", "\n\t") + "\n")
		}
	}
	if len(errors) > 0 {
		text.WriteString("\nsome code did not compile, its tests did not run:\n")
		build.WriteCompilerErrors(&text, errors)
	} else if exitCode != 0 && len(failures) == 0 {
		text.WriteString("\nthe build failed although no test failed:\n")
		build.WriteOutputTail(&text, output)
	}
	return text.String()
}
