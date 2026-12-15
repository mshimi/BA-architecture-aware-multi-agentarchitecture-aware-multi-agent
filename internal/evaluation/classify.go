package evaluation

import (
	"strings"

	"multi_agent/internal/benchmark"
	"multi_agent/internal/tools/testing"
)

// classify gives every test method its verdict, by the ownership rules of
// the Z design (§5): a passed method passes; an exception is unknown (a
// database outage throws through the same code the team changed); a
// failed assertion is lost, unless the method is on the flaky list
// (unknown), its failure is an await timeout (settled by a second run), or
// it is a hidden behaviour method that never reached the operation stage
// (unknown: the fixture, not the team). hidden says whether the methods are
// the hidden tests, for which the stages apply.
func classify(methods []testing.MethodResult, stages []benchmark.ReportLine, flaky []string, hidden bool, basePackage string) []MethodVerdict {
	var verdicts []MethodVerdict
	for _, method := range methods {
		verdict := MethodVerdict{Class: method.Class, Method: method.Method, Status: method.Status, Message: method.Message}
		if hidden {
			verdict.Property = benchmark.PropertyOf(method.Method)
			verdict.Stage = benchmark.LastStage(stages, simpleName(method.Class), method.Method)
		}
		if method.Status != "passed" {
			verdict.Infrastructure = benchmark.InfrastructureSignature(method.Text)
			verdict.CandidateFrames = benchmark.CandidateFrames(method.Text, basePackage)
		}
		verdict.Verdict = verdictOf(method, verdict.Stage, flaky, hidden)
		verdicts = append(verdicts, verdict)
	}
	return verdicts
}

// verdictOf is the rule itself, see classify.
func verdictOf(method testing.MethodResult, stage string, flaky []string, hidden bool) string {
	switch method.Status {
	case "passed":
		return VerdictPass
	case "error", "skipped":
		return VerdictUnknown
	}
	if isFlaky(flaky, method) {
		return VerdictUnknown
	}
	if benchmark.IsAwaitTimeout(method.Text) {
		return VerdictTimeout
	}
	if hidden && benchmark.IsBehaviourClass(method.Class) && benchmark.StageRank(stage) < benchmark.StageRank(benchmark.StageOperation) {
		return VerdictUnknown
	}
	return VerdictLost
}

// isFlaky says whether the method is on the task's flaky list
// ("Class#method", simple class name).
func isFlaky(flaky []string, method testing.MethodResult) bool {
	name := simpleName(method.Class) + "#" + method.Method
	for _, entry := range flaky {
		if entry == name || entry == method.Class+"#"+method.Method {
			return true
		}
	}
	return false
}

// simpleName is a class name without its package.
func simpleName(class string) string {
	return class[strings.LastIndex(class, ".")+1:]
}

// basePackageOf is the longest package prefix all the classes share, e.g.
// "com.example.demo": where the project's own code lives.
func basePackageOf(methods []testing.MethodResult) string {
	prefix := ""
	for _, method := range methods {
		pkg := method.Class[:max(strings.LastIndex(method.Class, "."), 0)]
		if prefix == "" {
			prefix = pkg
			continue
		}
		for !strings.HasPrefix(pkg+".", prefix+".") && prefix != "" {
			prefix = prefix[:max(strings.LastIndex(prefix, "."), 0)]
		}
	}
	return prefix
}
