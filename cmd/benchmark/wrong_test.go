package main

import (
	"strings"
	"testing"

	"multi_agent/internal/benchmark"
	tt "multi_agent/internal/tools/testing"
)

// TestJudgeWrongSolutionByMethod: a task that names the catchers is judged
// by method and stage; the compiler never counts as a catch.
func TestJudgeWrongSolutionByMethod(t *testing.T) {
	task := benchmark.Task{WrongSolutionsCaughtBy: map[string][]string{
		"event-dropped":   {"BenchmarkZ1ABehaviorTests#p5_changesRefreshTheCard"},
		"half-fixed":      {"BenchmarkZ1AModulithTests#p1_noViolations", "BenchmarkZ1AModulithTests#p3_noWorkarounds"},
		"figures-dropped": {"BenchmarkZ1ABehaviorTests#p4_figuresReachTheCard"},
	}}
	behaviour := "com.example.demo.BenchmarkZ1ABehaviorTests"
	modulith := "com.example.demo.BenchmarkZ1AModulithTests"
	reached := []benchmark.ReportLine{
		{Kind: "stage", Class: "BenchmarkZ1ABehaviorTests", Method: "p5_changesRefreshTheCard", Stage: benchmark.StageOperation},
		{Kind: "stage", Class: "BenchmarkZ1ABehaviorTests", Method: "p4_figuresReachTheCard", Stage: benchmark.StageFixture},
	}

	// Caught: the named behaviour method failed after the operation stage.
	result := tt.Summary{Tests: 2, Failed: 1, Methods: []tt.MethodResult{{Class: behaviour, Method: "p5_changesRefreshTheCard", Status: "failed"}}}
	if by, problem := judgeWrongSolution(task, "event-dropped", result, reached); !strings.HasPrefix(by, "BenchmarkZ1ABehaviorTests#p5_changesRefreshTheCard (operation attempted)") || problem != "" {
		t.Errorf("caught: %q %q", by, problem)
	}
	// Not reached: the method died in the fixture.
	result = tt.Summary{Tests: 1, Failed: 1, Methods: []tt.MethodResult{{Class: behaviour, Method: "p4_figuresReachTheCard", Status: "failed"}}}
	if by, problem := judgeWrongSolution(task, "figures-dropped", result, reached); by != "" || !strings.Contains(problem, "mutation not reached") {
		t.Errorf("not reached: %q %q", by, problem)
	}
	// An error is not an assertion.
	result = tt.Summary{Tests: 1, Errors: 1, Methods: []tt.MethodResult{{Class: behaviour, Method: "p5_changesRefreshTheCard", Status: "error"}}}
	if by, problem := judgeWrongSolution(task, "event-dropped", result, reached); by != "" || !strings.Contains(problem, "not an assertion") {
		t.Errorf("error: %q %q", by, problem)
	}
	// One of two structural catchers is enough; the other is named as missed.
	result = tt.Summary{Tests: 2, Failed: 1, Methods: []tt.MethodResult{
		{Class: modulith, Method: "p1_noViolations", Status: "failed"}, {Class: modulith, Method: "p3_noWorkarounds", Status: "passed"}}}
	by, problem := judgeWrongSolution(task, "half-fixed", result, nil)
	if !strings.HasPrefix(by, "BenchmarkZ1AModulithTests#p1_noViolations") || !strings.Contains(by, "not by BenchmarkZ1AModulithTests#p3_noWorkarounds passed") || problem != "" {
		t.Errorf("one of two: %q %q", by, problem)
	}
	// The compiler is no catcher, and a run that did not happen none either.
	if by, problem := judgeWrongSolution(task, "half-fixed", tt.Summary{CompilerErrors: 2}, nil); by != "" || problem != "does not compile" {
		t.Errorf("compiler: %q %q", by, problem)
	}
	if by, problem := judgeWrongSolution(task, "half-fixed", tt.Summary{Problem: "maven did not finish"}, nil); by != "" || !strings.Contains(problem, "did not run") {
		t.Errorf("problem: %q %q", by, problem)
	}
	// A method that did not run.
	if by, problem := judgeWrongSolution(task, "event-dropped", tt.Summary{Tests: 1, Passed: 1}, nil); by != "" || !strings.Contains(problem, "did not run") {
		t.Errorf("missing: %q %q", by, problem)
	}
}

// TestJudgeWrongSolutionByClass: a task without named catchers keeps the
// old rule, the compiler included.
func TestJudgeWrongSolutionByClass(t *testing.T) {
	task := benchmark.Task{}
	if by, _ := judgeWrongSolution(task, "x", tt.Summary{CompilerErrors: 1}, nil); by != "the compiler" {
		t.Errorf("compiler: %q", by)
	}
	failed := tt.Summary{Tests: 2, Failed: 1, Classes: []tt.ClassResult{{Class: "com.shop.BenchmarkC2Tests", Tests: 2, Failed: 1}}}
	if by, _ := judgeWrongSolution(task, "x", failed, nil); by != "BenchmarkC2Tests" {
		t.Errorf("class: %q", by)
	}
	if by, problem := judgeWrongSolution(task, "x", tt.Summary{Tests: 2, Passed: 2}, nil); by != "" || problem != "not caught" {
		t.Errorf("passed: %q %q", by, problem)
	}
	if by, _ := judgeWrongSolution(task, "x", tt.Summary{ExitCode: 1}, nil); by != "the build (no test ran)" {
		t.Errorf("build: %q", by)
	}
}
