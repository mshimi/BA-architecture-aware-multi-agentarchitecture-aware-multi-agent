package testing

import (
	"context"
	"encoding/json"
	"slices"
	"strings"
	"testing"

	"multi_agent/internal/tools"
	"multi_agent/internal/tools/toolstest"
)

// maxRuns is the limit the tests give a caller with guard G10.
const maxRuns = 5

// planned is a call that may run only the plan's tests (G2).
var planned = tools.CallInfo{OnlyPlannedTests: true, ArchitectureTests: []string{"ModularityTests"},
	ExpectedTests: []string{"com.example.demo.customer.LocaleSyncEndpointTest", "com.example.demo.customer.RegistrationTest"}}

func TestPlannedGuard(t *testing.T) {
	tests := []struct {
		name      string
		info      tools.CallInfo
		selectors []string
		run       []string
		refusal   string
	}{
		{"a package, as in the 2026-10-09 run", planned, []string{"com.example.demo.security.*"}, nil,
			"no wildcards or packages; the plan's tests are: com.example.demo.customer.LocaleSyncEndpointTest, com.example.demo.customer.RegistrationTest, and ModularityTests"},
		{"planned class and the architecture test", planned, []string{"com.example.demo.customer.RegistrationTest", "ModularityTests"},
			[]string{"com.example.demo.customer.RegistrationTest", "ModularityTests"}, ""},
		{"simple name of a planned class", planned, []string{"LocaleSyncEndpointTest#returns204"},
			[]string{"com.example.demo.customer.LocaleSyncEndpointTest#returns204"}, ""},
		{"a class not in the plan", planned, []string{"com.example.demo.security.SessionTest"}, nil,
			"this test is not in the plan: com.example.demo.security.SessionTest"},
		{"the whole suite", planned, nil, nil, "name the test classes of the plan"},
		{"an ambiguous simple name", tools.CallInfo{OnlyPlannedTests: true, ExpectedTests: []string{"a.x.FooTest", "a.y.FooTest"}}, []string{"FooTest"}, nil,
			"FooTest is not one class in the plan: a.x.FooTest, a.y.FooTest; give the full name"},
	}
	for _, test := range tests {
		run, refusal := guard(test.info, test.selectors, nil)
		if !slices.Equal(run, test.run) || !strings.HasPrefix(refusal, test.refusal) || (test.refusal == "") != (refusal == "") {
			t.Errorf("%s: run %v, refusal %q", test.name, run, refusal)
		}
	}
}

func TestNamedGuard(t *testing.T) {
	limited := tools.CallInfo{MaxTestRuns: maxRuns}
	classes := map[string]bool{"OrderServiceTest": true, "ModularityTests": true}
	tests := []struct {
		selectors []string
		refusal   string
	}{
		{[]string{"com.shop.*"}, "no wildcards or packages"},
		{[]string{"com.shop.OrderServiceTest#places"}, ""}, // not planned, but it exists: allowed
		{[]string{"OrderServiceTest", "CartTest"}, "there is no test class CartTest under src/test"},
		{nil, "name the test classes that reach your change"},
	}
	for _, test := range tests {
		_, refusal := guard(limited, test.selectors, classes)
		if !strings.HasPrefix(refusal, test.refusal) || (test.refusal == "") != (refusal == "") {
			t.Errorf("%v: refusal %q", test.selectors, refusal)
		}
	}
	if _, refusal := guard(limited, []string{"TestPlace"}, nil); refusal != "" {
		t.Errorf("Go projects are not looked up: %q", refusal)
	}
}

func TestRunLimit(t *testing.T) {
	limited := tools.CallInfo{MaxTestRuns: maxRuns, ArchitectureTests: []string{"ModularityTests"}, Counter: tools.NewCounter()}
	for i := 1; i <= maxRuns; i++ {
		if refusal := countRun(limited, []string{"OrderServiceTest"}); refusal != "" {
			t.Fatalf("run %d refused: %s", i, refusal)
		}
	}
	if refusal := countRun(limited, []string{"OrderServiceTest"}); refusal != "limit reached: you ran the tests 5 times in this task; hand in your result" {
		t.Errorf("the 6th run: %q", refusal)
	}
}

func TestArchitectureRunsAreNotCounted(t *testing.T) {
	limited := tools.CallInfo{MaxTestRuns: maxRuns, ArchitectureTests: []string{"ModularityTests"}, Counter: tools.NewCounter()}
	countRun(limited, []string{"ModularityTests"})
	countRun(limited, []string{"com.example.demo.ModularityTests"})
	if limited.Counter.Count("run_tests") != 0 {
		t.Errorf("architecture runs counted: %d", limited.Counter.Count("run_tests"))
	}
	countRun(limited, []string{"ModularityTests", "OrderServiceTest"})
	if limited.Counter.Count("run_tests") != 1 {
		t.Errorf("a mixed run counts: %d", limited.Counter.Count("run_tests"))
	}
}

func TestCounterIsPerAttempt(t *testing.T) {
	first := tools.CallInfo{MaxTestRuns: maxRuns, Counter: tools.NewCounter()}
	for i := 0; i < maxRuns+1; i++ {
		countRun(first, []string{"OrderServiceTest"})
	}
	// The agent loop gives each attempt its own counter.
	second := tools.CallInfo{MaxTestRuns: maxRuns, Counter: tools.NewCounter()}
	if refusal := countRun(second, []string{"OrderServiceTest"}); refusal != "" {
		t.Errorf("a new attempt starts at zero: %q", refusal)
	}
}

func TestGuardInTheTool(t *testing.T) {
	workspace := toolstest.Workspace(t, map[string]string{
		"pom.xml": "<project/>",
		"src/test/java/com/shop/OrderServiceTest.java": "class OrderServiceTest {}",
	})
	catalog := tools.NewCatalog(RunTests{workspace})
	limited := tools.WithCall(context.Background(), tools.CallInfo{MaxTestRuns: maxRuns, Counter: tools.NewCounter()})
	result := catalog.Call(limited, "run_tests", json.RawMessage(`{"tests":["CartTest"]}`))
	if !result.IsError || result.Content != "there is no test class CartTest under src/test" {
		t.Errorf("got %+v", result)
	}
	plannedOnly := tools.WithCall(context.Background(), planned)
	if result := catalog.Call(plannedOnly, "run_tests", json.RawMessage(`{}`)); !result.IsError || !strings.HasPrefix(result.Content, "name the test classes of the plan") {
		t.Errorf("planned only: %+v", result)
	}
}

func TestNoGuardWithoutCallInfo(t *testing.T) {
	if _, ok := tools.CallFrom(context.Background()); ok {
		t.Fatal("no call info in a plain context")
	}
	if run, refusal := guard(tools.CallInfo{TaskID: "plan", Role: "planner"}, nil, nil); refusal != "" || run != nil {
		t.Errorf("a call that asks for no guard is not checked: %v %q", run, refusal)
	}
}
