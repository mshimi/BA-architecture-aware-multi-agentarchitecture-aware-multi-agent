package evaluation

import (
	"testing"

	"multi_agent/internal/benchmark"
	tt "multi_agent/internal/tools/testing"
)

const behaviour = "com.example.demo.BenchmarkZ1ABehaviorTests"

func stage(method, stage string) benchmark.ReportLine {
	return benchmark.ReportLine{Kind: "stage", Class: "BenchmarkZ1ABehaviorTests", Method: method, Stage: stage}
}

// TestClassifyFollowsTheOwnershipTable walks the rows of the design's
// ownership table (§5) and the flaky and timeout rules.
func TestClassifyFollowsTheOwnershipTable(t *testing.T) {
	stages := []benchmark.ReportLine{
		stage("p4_figuresReachTheCard", benchmark.StageFixture),
		stage("p4_figuresReachTheCard", benchmark.StageOperation),
		stage("p5_changesRefreshTheCard", benchmark.StageFixture),
		stage("p5_changesRefreshTheCard", benchmark.StageOperation),
		stage("p5_changesRefreshTheCard", benchmark.StageProperty),
		stage("p6_onlyTheRepairChanged", benchmark.StageFixture),
	}
	cases := []struct {
		name   string
		method tt.MethodResult
		want   string
	}{
		{"passed", tt.MethodResult{Class: behaviour, Method: "p4_figuresReachTheCard", Status: "passed"}, VerdictPass},
		{"assertion after the operation", tt.MethodResult{Class: behaviour, Method: "p4_figuresReachTheCard", Status: "failed", Text: "AssertionFailedError: expected 3 but was 0"}, VerdictLost},
		{"assertion after the property stage", tt.MethodResult{Class: behaviour, Method: "p5_changesRefreshTheCard", Status: "failed", Text: "expected 0 but was 3"}, VerdictLost},
		{"the operation threw", tt.MethodResult{Class: behaviour, Method: "p4_figuresReachTheCard", Status: "error", Text: "IllegalStateException: boom\n\tat com.example.demo.catalog.X.y(X.java:1)"}, VerdictUnknown},
		{"fixture not past", tt.MethodResult{Class: behaviour, Method: "p6_onlyTheRepairChanged", Status: "failed", Text: "expected 200 but was 404"}, VerdictUnknown},
		{"no stage at all", tt.MethodResult{Class: behaviour, Method: "p3_noWorkarounds", Status: "failed", Text: "x"}, VerdictUnknown},
		{"await timeout", tt.MethodResult{Class: behaviour, Method: "p5_changesRefreshTheCard", Status: "failed", Text: "org.awaitility.core.ConditionTimeoutException: not fulfilled within 20 seconds"}, VerdictTimeout},
		{"structural assertion", tt.MethodResult{Class: "com.example.demo.BenchmarkZ1AModulithTests", Method: "p1_noViolations", Status: "failed", Text: "violations: [cycle]"}, VerdictLost},
		{"flaky", tt.MethodResult{Class: "com.example.demo.BenchmarkZ1AModulithTests", Method: "p1_noViolations", Status: "failed", Text: "x"}, VerdictUnknown},
		{"skipped", tt.MethodResult{Class: behaviour, Method: "p4_figuresReachTheCard", Status: "skipped"}, VerdictUnknown},
	}
	for _, c := range cases {
		flaky := []string(nil)
		if c.name == "flaky" {
			flaky = []string{"BenchmarkZ1AModulithTests#p1_noViolations"}
		}
		got := classify([]tt.MethodResult{c.method}, stages, flaky, true, "com.example.demo")
		if len(got) != 1 || got[0].Verdict != c.want {
			t.Errorf("%s: %+v, want %s", c.name, got, c.want)
		}
	}

	// The evidence rides along: the property, the stage, the infrastructure
	// signature and the project's frames.
	docker := tt.MethodResult{Class: behaviour, Method: "p4_figuresReachTheCard", Status: "error",
		Text: "BeanCreationException: x\n\tat com.example.demo.catalog.Repo.load(Repo.java:3)\nCaused by: ContainerLaunchException: no docker"}
	verdict := classify([]tt.MethodResult{docker}, stages, nil, true, "com.example.demo")[0]
	if verdict.Property != "P4" || verdict.Stage != benchmark.StageOperation || verdict.Infrastructure != "ContainerLaunchException" || len(verdict.CandidateFrames) != 1 {
		t.Errorf("evidence: %+v", verdict)
	}

	// The project's own suite: no stages, no property; a failed assertion
	// is lost, an error unknown.
	suite := classify([]tt.MethodResult{
		{Class: "com.example.demo.review.ReviewTest", Method: "counts", Status: "failed", Text: "expected 1"},
		{Class: "com.example.demo.review.ReviewTest", Method: "loads", Status: "error", Text: "boom"},
	}, nil, nil, false, "com.example.demo")
	if suite[0].Verdict != VerdictLost || suite[0].Property != "" || suite[1].Verdict != VerdictUnknown {
		t.Errorf("suite: %+v", suite)
	}
}

func TestBasePackageOf(t *testing.T) {
	methods := []tt.MethodResult{{Class: "com.example.demo.review.ReviewTest"}, {Class: "com.example.demo.BenchmarkZ1ATests"}, {Class: "com.example.demo.catalog.internal.X"}}
	if got := basePackageOf(methods); got != "com.example.demo" {
		t.Errorf("got %q", got)
	}
	if got := basePackageOf(nil); got != "" {
		t.Errorf("none: %q", got)
	}
}
