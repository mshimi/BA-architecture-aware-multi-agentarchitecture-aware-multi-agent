package repositoryintelligence

import (
	"context"
	"errors"
	"os"
	"strings"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/testsupport"
)

// TestInitializeSampleProject runs the whole engine on the real sample
// project: choose the analyzer, analyze, keep the knowledge.
func TestInitializeSampleProject(t *testing.T) {
	sample := testsupport.SamplePath(t, "notjusttours")

	ri := New(sample)
	result, err := ri.Initialize(context.Background())
	if err != nil {
		t.Fatal(err)
	}
	t.Logf("analyzer=%s modules=%d violations=%d duration=%s",
		result.Analyzer, result.Modules, result.Violations, result.Duration)

	if result.Analyzer != "java-spring-modulith" || result.Modules != 31 || result.Violations != 0 {
		t.Errorf("result = %+v", result)
	}

	status, _ := ri.Status(context.Background())
	if status.State != StateReady {
		t.Errorf("state = %q, want ready", status.State)
	}
}

// TestInitializeChoosesTheRightAnalyzer runs the engine on real projects:
// a project with modules is a modulith, meridian-erp (Spring Modulith as a
// dependency, but no modules) is a monolith.
func TestInitializeChoosesTheRightAnalyzer(t *testing.T) {
	cases := []struct {
		path     string
		analyzer string
		modules  int
		warnings int
	}{
		{testsupport.SamplePath(t, "notjusttours"), "java-spring-modulith", 31, 0},
		{`D:\programmierung\java\modulith-samples\spring-modular-monolith`, "java-spring-modulith", 7, 0},
		{`D:\programmierung\java\modulith-samples\meridian-erp`, "java-spring-boot", 0, 1},
		// Go: modules are folders with their own internal/ folder.
		{`D:\programmierung\go-samples\go-monolith-example`, "go-modules", 2, 0},
		{`D:\programmierung\go-samples\go-backend-architecture`, "go", 0, 0},
		{`D:\programmierung\go-samples\golang-gin-realworld-example-app`, "go", 0, 0},
		// a go.work workspace: every Go module but the root is a module
		{`D:\programmierung\go-samples\wild-workouts-go-ddd-example`, "go-modules", 5, 0},
		{`D:\programmierung\go-samples\wtf`, "go", 0, 0},
		{`D:\programmierung\go-samples\go-rest-api`, "go", 0, 0},
	}

	for _, c := range cases {
		if _, err := os.Stat(c.path); err != nil {
			t.Logf("skipping %s: not available", c.path)
			continue
		}
		result, err := New(c.path).Initialize(context.Background())
		if err != nil {
			t.Errorf("%s: %v", c.path, err)
			continue
		}
		if result.Analyzer != c.analyzer || result.Modules != c.modules || len(result.Warnings) != c.warnings {
			t.Errorf("%s: analyzer=%s modules=%d warnings=%q", c.path, result.Analyzer, result.Modules, result.Warnings)
		}
	}
}

// TestQuerySampleProject asks the real sample project through the Query
// API, with and without filters.
func TestQuerySampleProject(t *testing.T) {
	sample := testsupport.SamplePath(t, "notjusttours")
	ctx := context.Background()
	ri := New(sample)
	if _, err := ri.Initialize(ctx); err != nil {
		t.Fatal(err)
	}

	// Checked by hand: exactly these four tests call the use case.
	tests, err := ri.Tests(ctx, "InitiatePaymentUseCase.execute", Filter{Detail: DetailNames})
	if err != nil {
		t.Fatal(err)
	}
	if tests.Total != 4 {
		t.Errorf("tests = %+v, want 4", tests.Items)
	}
	for _, test := range tests.Items {
		if test.Class != "com.example.demo.cart.internal.cart.application.SeatReservationFlowIntegrationTest" || test.Level != 1 {
			t.Errorf("unexpected test %+v", test)
		}
	}

	// The endpoint is a valid target: its handler calls the use case.
	trace, err := ri.Trace(ctx, "POST /api/orders/{id}/payment", 0, 1, Filter{Detail: DetailNames})
	if err != nil {
		t.Fatal(err)
	}
	if trace.Start.Name != "pay" || len(trace.Callees) == 0 {
		t.Errorf("trace = %+v", trace)
	}

	// A token budget keeps the answer small.
	full, _ := ri.Trace(ctx, "POST /api/orders/{id}/payment", 2, 4, Filter{})
	small, _ := ri.Trace(ctx, "POST /api/orders/{id}/payment", 2, 4, Filter{Detail: DetailNames, MaxTokens: 500})
	if estimateTokens(small) > 500 || !small.Truncated {
		t.Errorf("small trace has %d tokens, truncated %v", estimateTokens(small), small.Truncated)
	}
	t.Logf("trace of POST /api/orders/{id}/payment: %d steps, %d tokens; with names and 500 tokens: %d steps, %d tokens",
		full.Total, estimateTokens(full), len(small.Callers)+len(small.Callees), estimateTokens(small))

	// Scope: the methods of one module.
	all, _ := ri.Methods(ctx, Filter{})
	payment, _ := ri.Methods(ctx, Filter{Scope: Scope{Module: "payment"}, Detail: DetailNames})
	if payment.Total == 0 || payment.Total >= all.Total {
		t.Errorf("payment methods = %d of %d", payment.Total, all.Total)
	}
	t.Logf("methods: all %d (%d tokens), module payment with names %d (%d tokens)",
		all.Total, estimateTokens(all.Items), payment.Total, estimateTokens(payment.Items))
}

// TestQueryGoSamples asks the Go samples through the Query API. The
// expected tests were checked by hand in the test sources.
func TestQueryGoSamples(t *testing.T) {
	realworld := testsupport.SamplePath(t, "golang-gin-realworld-example-app")
	monolith := testsupport.SamplePath(t, "go-monolith-example")
	ctx := context.Background()

	// realworld: the login endpoint, tested only by the request table of
	// TestWithoutAuth (users/unit_test.go), which mounts the handlers
	// without the /api prefix.
	ri := New(realworld)
	if _, err := ri.Initialize(ctx); err != nil {
		t.Fatal(err)
	}
	tests, err := ri.Tests(ctx, "POST /api/users/login", Filter{Detail: DetailSignatures})
	if err != nil {
		t.Fatal(err)
	}
	if tests.Total != 1 || tests.Items[0].Method != "TestWithoutAuth" || tests.Items[0].Via != "endpoint" {
		t.Errorf("tests of login = %+v", tests.Items)
	}
	trace, err := ri.Trace(ctx, "POST /api/users/login", 0, 2, Filter{Kinds: []string{"call"}, Detail: DetailNames})
	if err != nil {
		t.Fatal(err)
	}
	if trace.Start.Name != "UsersLogin" || len(trace.Callees) == 0 {
		t.Errorf("trace of login = %+v", trace)
	}
	endpoints, _ := ri.Endpoints(ctx, Filter{Scope: Scope{Package: "github.com/gothinkster/golang-gin-realworld-example-app/users"}, Kinds: []string{"DELETE"}})
	if endpoints.Total != 1 || endpoints.Items[0].Path != "/api/profiles/:username/follow" {
		t.Errorf("DELETE endpoints of users = %+v", endpoints.Items)
	}
	if _, err := ri.Modules(ctx, Filter{}); !errors.Is(err, ErrNotSupported) {
		t.Errorf("a Go project without internal/ folders has no modules: %v", err)
	}

	// powerman: App.Register is called by three unit tests and reached by
	// the integration test TestSmoke through the gRPC method CreateAccount.
	ri = New(monolith)
	if _, err := ri.Initialize(ctx); err != nil {
		t.Fatal(err)
	}
	registerTests, err := ri.Tests(ctx, "app.App.Register", Filter{Scope: Scope{Module: "ms/auth"}})
	if err != nil {
		t.Fatal(err)
	}
	var names []string
	for _, test := range registerTests.Items {
		names = append(names, test.Method)
	}
	if strings.Join(names, ",") != "TestLoginByEmail,TestLoginByUserID,TestRegister,TestSmoke" {
		t.Errorf("tests of App.Register = %v", names)
	}
	modules, _ := ri.Modules(ctx, Filter{Detail: DetailSignatures})
	if modules.Total != 2 || modules.Items[0].Name != "ms/auth" || len(modules.Items[0].Dependencies) != 0 {
		t.Errorf("modules = %+v", modules.Items)
	}
}
