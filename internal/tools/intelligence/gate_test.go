package intelligence

import (
	"context"
	"slices"
	"strings"
	"testing"

	ri "multi_agent/internal/repositoryintelligence"
	"multi_agent/internal/tools/toolstest"
)

func TestDiff(t *testing.T) {
	d := diff([]string{"x", "gone"}, []string{"x", "y"})
	if d.Remaining != 1 || d.Resolved != 1 || !slices.Equal(d.Introduced, []string{"y"}) {
		t.Errorf("got %+v", d)
	}
	if d := diff([]string{"x"}, nil); d.Remaining != 0 || d.Resolved != 1 || d.Introduced != nil {
		t.Errorf("nothing now: %+v", d)
	}
}

// TestGateFindsInternalAccess analyses a small Spring Modulith project in
// which payment uses a type of order's internal package.
func TestGateFindsInternalAccess(t *testing.T) {
	workspace := toolstest.Workspace(t, map[string]string{
		"pom.xml": `<project><parent><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-parent</artifactId>` +
			`<version>4.0.6</version></parent><dependencies><dependency><groupId>org.springframework.modulith</groupId>` +
			`<artifactId>spring-modulith-starter-core</artifactId></dependency></dependencies></project>`,
		"src/main/java/com/shop/ShopApplication.java": "package com.shop;\n" +
			"import org.springframework.boot.autoconfigure.SpringBootApplication;\n" +
			"@SpringBootApplication\npublic class ShopApplication {}\n",
		"src/main/java/com/shop/order/OrderService.java": "package com.shop.order;\n" +
			"import org.springframework.stereotype.Service;\n" +
			"@Service\npublic class OrderService {}\n",
		"src/main/java/com/shop/order/internal/OrderStore.java": "package com.shop.order.internal;\n" +
			"public class OrderStore { public void save() {} }\n",
		"src/main/java/com/shop/payment/PaymentService.java": "package com.shop.payment;\n" +
			"import com.shop.order.internal.OrderStore;\n" +
			"import org.springframework.stereotype.Service;\n" +
			"@Service\npublic class PaymentService {\n" +
			"    private final OrderStore store;\n" +
			"    public PaymentService(OrderStore store) { this.store = store; }\n" +
			"    public void pay() { store.save(); }\n}\n",
	})
	repo := ri.New(workspace.Root())
	if _, err := repo.Initialize(context.Background()); err != nil {
		t.Fatal(err)
	}
	gate := Gate{Repo: repo}
	violations, err := gate.Violations(context.Background())
	if err != nil {
		t.Fatal(err)
	}
	if len(violations) != 1 || !strings.HasPrefix(violations[0], "internal_access: payment → order") {
		t.Errorf("violations: %q", violations)
	}
	result, err := gate.Check(context.Background())
	if err != nil {
		t.Fatal(err)
	}
	if !slices.Equal(result.Rules.Introduced, []string{"internal_access: payment → order"}) || len(result.Edges.Introduced) != 0 {
		t.Errorf("against an empty start: %+v", result)
	}
}

// TestGateWritesOneLinePerViolation pins the count: one line for every
// violation the Repository Intelligence reports, a cycle without a target
// included, as the evaluator's lines were before the format change. The
// line counts of old and new records stay comparable; only the text of a
// cycle's line changed ("cycle: customer → : …" became "cycle: customer: …").
func TestGateWritesOneLinePerViolation(t *testing.T) {
	repo := &fakeRepository{violations: []ri.Violation{
		{Kind: "cycle", Source: "customer", Message: "cycle between modules customer, security"},
		{Kind: "internal_access", Source: "payment", Target: "order", Message: "PaymentService uses order.internal.OrderStore"},
	}}
	lines, err := Gate{Repo: repo}.Violations(context.Background())
	if err != nil {
		t.Fatal(err)
	}
	want := []string{
		"cycle: customer: cycle between modules customer, security",
		"internal_access: payment → order: PaymentService uses order.internal.OrderStore",
	}
	if !slices.Equal(lines, want) {
		t.Errorf("got %q", lines)
	}
	repo.violations = nil
	if lines, _ := (Gate{Repo: repo}).Violations(context.Background()); len(lines) != 0 {
		t.Errorf("no violation, no line: %q", lines)
	}
}

// TestGateCheckCountsEdgesNotDependencies: the run started with the square
// A↔B, A↔C (four cyclic edges); the team removed A → B. B → A is still a
// dependency, but no longer cyclic, so two edges are resolved and none
// introduced, whatever the cycle message now says.
func TestGateCheckCountsEdgesNotDependencies(t *testing.T) {
	repo := &fakeRepository{
		modules:    []ri.Module{{Name: "A", Dependencies: []string{"C"}}, {Name: "B", Dependencies: []string{"A"}}, {Name: "C", Dependencies: []string{"A"}}},
		violations: []ri.Violation{{Kind: "cycle", Source: "A", Message: "cycle between modules A, C, e.g. A -> C -> A"}},
	}
	before := Snapshot{
		Edges:  []string{"A → B", "A → C", "B → A", "C → A"},
		Groups: []string{"cycle between modules A, B, C, e.g. A -> B -> A"},
	}
	result, err := Gate{Repo: repo, Before: before}.Check(context.Background())
	if err != nil {
		t.Fatal(err)
	}
	if result.Edges.Remaining != 2 || result.Edges.Resolved != 2 || len(result.Edges.Introduced) != 0 {
		t.Errorf("edges: %+v", result.Edges)
	}
	if !slices.Equal(result.Groups, []string{"cycle between modules A, C, e.g. A -> C -> A"}) {
		t.Errorf("groups now: %v", result.Groups)
	}
	if !slices.Equal(result.Violations, []string{"cycle: A: cycle between modules A, C, e.g. A -> C -> A"}) {
		t.Errorf("lines: %v", result.Violations)
	}
}

// TestGateCheckRulesByIdentity: an internal access that was there at the
// start stays "remaining" when its message changes (another count, another
// example type); only a new source → target pair is introduced.
func TestGateCheckRulesByIdentity(t *testing.T) {
	repo := &fakeRepository{violations: []ri.Violation{
		{Kind: "internal_access", Source: "payment", Target: "order", Message: "module payment uses 2 internal type(s) of module order, e.g. order.internal.Other"},
		{Kind: "internal_access", Source: "billing", Target: "order", Message: "module billing uses 1 internal type(s) of module order, e.g. order.internal.OrderStore"},
	}}
	before := Snapshot{Rules: []string{"internal_access: payment → order", "not_allowed: catalog → orders"}}
	result, err := Gate{Repo: repo, Before: before}.Check(context.Background())
	if err != nil {
		t.Fatal(err)
	}
	if result.Rules.Remaining != 1 || result.Rules.Resolved != 1 || !slices.Equal(result.Rules.Introduced, []string{"internal_access: billing → order"}) {
		t.Errorf("rules: %+v", result.Rules)
	}
	if len(result.Edges.Introduced) != 0 || result.Edges.Remaining != 0 {
		t.Errorf("no cycle, no edge: %+v", result.Edges)
	}
}
