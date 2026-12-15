package repositoryintelligence_test

import (
	"context"
	"errors"
	"strings"
	"testing"

	ri "multi_agent/internal/repositoryintelligence"
	"multi_agent/internal/repositoryintelligence/internal/testsupport"
)

// Trace with a type as the target answers "who uses this type?": the
// production types first, then the tests, each sorted.
func TestTraceOfATypeListsItsUsers(t *testing.T) {
	ctx := context.Background()
	repo := ri.New(testsupport.WriteProject(t, testsupport.JavaShop))
	if _, err := repo.Initialize(ctx); err != nil {
		t.Fatal(err)
	}

	cases := map[string]string{
		// A field in the same package, an import, and a test in the same package.
		"OrderService": "uses com.shop.order.OrderController; uses com.shop.payment.PaymentService; test com.shop.order.OrderServiceTest",
		// A record that is only created and received, never called.
		"order.OrderPlaced": "uses com.shop.inventory.StockListener; uses com.shop.order.OrderService",
		// An internal type used from another module.
		"com.shop.order.internal.OrderStore": "uses com.shop.payment.PaymentService",
	}
	for target, want := range cases {
		result, err := repo.Trace(ctx, target, 0, 0, ri.Filter{})
		if err != nil {
			t.Fatalf("%s: %v", target, err)
		}
		var got []string
		for _, step := range result.Callers {
			got = append(got, step.Kind+" "+step.Type)
			if step.Level != 1 || step.File == "" || step.CallLine == 0 {
				t.Errorf("%s: a user needs level 1, a file and a line: %+v", target, step)
			}
		}
		if strings.Join(got, "; ") != want || result.Start.Kind != "type" || result.Total != len(got) {
			t.Errorf("%s:\n got  %s (start %+v, total %d)\n want %s", target, strings.Join(got, "; "), result.Start, result.Total, want)
		}
	}

	tests, err := repo.Trace(ctx, "OrderService", 0, 0, ri.Filter{Kinds: []string{"test"}})
	if err != nil || len(tests.Callers) != 1 || tests.Callers[0].Type != "com.shop.order.OrderServiceTest" {
		t.Errorf("only the tests: %+v, %v", tests, err)
	}
	if _, err := repo.Trace(ctx, "NoSuchType", 0, 0, ri.Filter{}); !errors.Is(err, ri.ErrNotFound) {
		t.Errorf("an unknown type: %v", err)
	}
	// A method still answers as before.
	method, err := repo.Trace(ctx, "OrderService.place", 1, 0, ri.Filter{})
	if err != nil || method.Start.Name != "place" {
		t.Errorf("a method target: %+v, %v", method.Start, err)
	}
}
