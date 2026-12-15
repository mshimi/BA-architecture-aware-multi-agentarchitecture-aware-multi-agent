package repositoryintelligence

import (
	"context"
	"errors"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/model"
)

// shopKnowledge is a small project with two modules, order and payment.
func shopKnowledge() fakeKnowledge {
	return fakeKnowledge{
		modules: []model.Module{fakeModule{name: "order"}, fakeModule{name: "payment"}},
		violations: []model.Violation{
			fakeViolation{kind: "cycle", source: "order", target: ""},
			fakeViolation{kind: "internal_access", source: "payment", target: "order"},
		},
		methods: []model.Method{
			{Type: "shop.order.OrderController", Name: "pay", Kind: "method", Parameters: "String id", ReturnType: "void",
				File: "src/main/java/shop/order/OrderController.java", StartLine: 10, EndLine: 12},
			{Type: "shop.order.OrderService", Name: "pay", Kind: "method", Parameters: "String id", ReturnType: "void",
				File: "src/main/java/shop/order/OrderService.java", StartLine: 20, EndLine: 25},
			{Type: "shop.order.OrderService", Name: "OrderService", Kind: "constructor",
				File: "src/main/java/shop/order/OrderService.java", StartLine: 15, EndLine: 17},
			{Type: "shop.payment.PaymentService", Name: "charge", Kind: "method", Parameters: "String id", ReturnType: "Receipt",
				File: "src/main/java/shop/payment/PaymentService.java", StartLine: 30, EndLine: 40},
		},
		endpoints: []model.Endpoint{
			{HTTPMethod: "POST", Path: "/api/orders/{id}/payment", Type: "shop.order.OrderController", Handler: "pay",
				Parameters: "@PathVariable String id", ReturnType: "void",
				File: "src/main/java/shop/order/OrderController.java", StartLine: 10, EndLine: 12},
			{HTTPMethod: "GET", Path: "/api/orders/{id}", Type: "shop.order.OrderController", Handler: "get",
				File: "src/main/java/shop/order/OrderController.java", StartLine: 14, EndLine: 16},
		},
		trace: model.Trace{
			Start: model.Step{Kind: "start", Type: "shop.order.OrderService", Name: "pay"},
			Callers: []model.Step{
				{Level: 1, Kind: "caller", Type: "shop.order.OrderController", Name: "pay", Endpoint: "POST /api/orders/{id}/payment"},
			},
			Callees: []model.Step{
				{Level: 1, Kind: "call", Type: "shop.payment.PaymentService", Name: "charge", File: "src/main/java/shop/payment/PaymentService.java"},
				{Level: 2, Kind: "library", Type: "shop.payment.PaymentRepository", Name: "save"},
				{Level: 2, Kind: "event", Type: "shop.payment.Paid", Name: "Paid"},
				{Level: 2, Kind: "listener", Type: "shop.order.OrderListener", Name: "on", File: "src/main/java/shop/order/OrderListener.java"},
				{Level: 3, Kind: "call", Type: "shop.order.OrderRepository", Name: "markPaid", File: "src/main/java/shop/order/OrderRepository.java"},
			},
		},
		tests: []model.TestLink{
			{Class: "shop.order.OrderServiceTest", Method: "pays", Level: 1, Via: "call",
				File: "src/test/java/shop/order/OrderServiceTest.java", StartLine: 5, EndLine: 9},
			{Class: "shop.order.OrderApiTest", Method: "paysOverHttp", Level: 2, Via: "endpoint", Endpoint: "POST /api/orders/{id}/payment",
				File: "src/test/java/shop/order/OrderApiTest.java", StartLine: 7, EndLine: 12},
			{Class: "shop.e2e.CheckoutTest", Method: "checksOut", Level: 4, Via: "endpoint", Endpoint: "POST /api/orders/{id}/payment",
				File: "src/test/java/shop/e2e/CheckoutTest.java", StartLine: 3, EndLine: 30},
		},
	}
}

// readyEngine is an engine that was initialized on the shop.
func readyEngine(t *testing.T, monolith bool) *engine {
	t.Helper()
	e := &engine{projectPath: "/shop", analyzers: []model.Analyzer{
		&fakeAnalyzer{name: "java", supports: true, monolith: monolith, knowledge: shopKnowledge()},
	}}
	if _, err := e.Initialize(context.Background()); err != nil {
		t.Fatal(err)
	}
	return e
}

func methodNames(items []Method) []string {
	var names []string
	for _, item := range items {
		names = append(names, item.Type+"."+item.Name)
	}
	return names
}

func sameStrings(got, want []string) bool {
	if len(got) != len(want) {
		return false
	}
	for i := range got {
		if got[i] != want[i] {
			return false
		}
	}
	return true
}

func TestQueryBeforeInitialize(t *testing.T) {
	e := &engine{}
	if _, err := e.Methods(context.Background(), Filter{}); !errors.Is(err, ErrNotInitialized) {
		t.Errorf("err = %v, want ErrNotInitialized", err)
	}
}

func TestEmptyFilterReturnsEverything(t *testing.T) {
	e := readyEngine(t, false)
	result, err := e.Methods(context.Background(), Filter{})
	if err != nil {
		t.Fatal(err)
	}
	if len(result.Items) != 4 || result.Total != 4 || result.Truncated {
		t.Errorf("result = %+v, want all 4 methods", result)
	}
	if result.Items[0] != (Method{Type: "shop.order.OrderController", Name: "pay", Kind: "method", Parameters: "String id",
		ReturnType: "void", File: "src/main/java/shop/order/OrderController.java", StartLine: 10, EndLine: 12}) {
		t.Errorf("first method = %+v, want every field", result.Items[0])
	}
}

func TestScope(t *testing.T) {
	e := readyEngine(t, false)
	cases := []struct {
		scope Scope
		want  []string
	}{
		{Scope{Module: "payment"}, []string{"shop.payment.PaymentService.charge"}},
		{Scope{Package: "shop.order"}, []string{"shop.order.OrderController.pay", "shop.order.OrderService.pay", "shop.order.OrderService.OrderService"}},
		{Scope{Type: "OrderService"}, []string{"shop.order.OrderService.pay", "shop.order.OrderService.OrderService"}},
		{Scope{File: "OrderController.java"}, []string{"shop.order.OrderController.pay"}},
		{Scope{File: `src\main\java\shop\payment`}, []string{"shop.payment.PaymentService.charge"}},
		{Scope{Module: "order", Type: "OrderController"}, []string{"shop.order.OrderController.pay"}},
		{Scope{Package: "shop.ord"}, nil}, // not a package of its own
	}
	for _, c := range cases {
		result, err := e.Methods(context.Background(), Filter{Scope: c.scope})
		if err != nil {
			t.Fatal(err)
		}
		if got := methodNames(result.Items); !sameStrings(got, c.want) {
			t.Errorf("scope %+v: %v, want %v", c.scope, got, c.want)
		}
	}
}

func TestUnknownModule(t *testing.T) {
	e := readyEngine(t, false)
	_, err := e.Methods(context.Background(), Filter{Scope: Scope{Module: "shipping"}})
	if !errors.Is(err, ErrUnknownModule) {
		t.Errorf("err = %v, want ErrUnknownModule", err)
	}
}

func TestKinds(t *testing.T) {
	e := readyEngine(t, false)
	methods, _ := e.Methods(context.Background(), Filter{Kinds: []string{"constructor"}})
	if got := methodNames(methods.Items); !sameStrings(got, []string{"shop.order.OrderService.OrderService"}) {
		t.Errorf("constructors = %v", got)
	}

	endpoints, _ := e.Endpoints(context.Background(), Filter{Kinds: []string{"GET"}})
	if len(endpoints.Items) != 1 || endpoints.Items[0].Path != "/api/orders/{id}" {
		t.Errorf("GET endpoints = %+v", endpoints.Items)
	}
}

func TestDetail(t *testing.T) {
	e := readyEngine(t, false)

	names, _ := e.Endpoints(context.Background(), Filter{Detail: DetailNames})
	if names.Items[0] != (Endpoint{HTTPMethod: "POST", Path: "/api/orders/{id}/payment", Type: "shop.order.OrderController", Handler: "pay"}) {
		t.Errorf("names = %+v", names.Items[0])
	}

	signatures, _ := e.Endpoints(context.Background(), Filter{Detail: DetailSignatures})
	if signatures.Items[0].Parameters != "@PathVariable String id" || signatures.Items[0].File != "" {
		t.Errorf("signatures = %+v, want parameters but no file", signatures.Items[0])
	}

	if _, err := e.Endpoints(context.Background(), Filter{Detail: "everything"}); !errors.Is(err, ErrInvalidFilter) {
		t.Errorf("err = %v, want ErrInvalidFilter", err)
	}
}

func TestLimitAndMaxTokens(t *testing.T) {
	e := readyEngine(t, false)

	limited, _ := e.Methods(context.Background(), Filter{Limit: 2})
	if len(limited.Items) != 2 || limited.Total != 4 || !limited.Truncated {
		t.Errorf("limit 2: %d items, total %d, truncated %v", len(limited.Items), limited.Total, limited.Truncated)
	}

	// One method with names only is about 12 tokens: 40 tokens hold some,
	// but not all four.
	small, _ := e.Methods(context.Background(), Filter{Detail: DetailNames, MaxTokens: 40})
	if len(small.Items) == 0 || len(small.Items) == 4 || small.Total != 4 || !small.Truncated {
		t.Errorf("40 tokens: %d items, total %d, truncated %v", len(small.Items), small.Total, small.Truncated)
	}
	if size := estimateTokens(small.Items); size > 40 {
		t.Errorf("answer is %d tokens, want at most 40", size)
	}

	enough, _ := e.Methods(context.Background(), Filter{MaxTokens: 10000})
	if len(enough.Items) != 4 || enough.Truncated {
		t.Errorf("10000 tokens should hold everything: %+v", enough)
	}
}

func TestTraceFilters(t *testing.T) {
	e := readyEngine(t, false)
	ctx := context.Background()

	all, err := e.Trace(ctx, "OrderService.pay", 1, 3, Filter{})
	if err != nil {
		t.Fatal(err)
	}
	if all.Total != 6 || len(all.Callers) != 1 || len(all.Callees) != 5 || all.Truncated {
		t.Errorf("trace = %+v", all)
	}

	// Without library methods and events: only project methods are left.
	kinds, _ := e.Trace(ctx, "OrderService.pay", 1, 3, Filter{Kinds: []string{"caller", "call", "listener"}})
	if len(kinds.Callees) != 3 {
		t.Errorf("callees = %+v, want 3 project methods", kinds.Callees)
	}

	// Only the order module: the payment steps are left out.
	scoped, _ := e.Trace(ctx, "OrderService.pay", 1, 3, Filter{Scope: Scope{Module: "order"}})
	if len(scoped.Callees) != 2 || scoped.Callees[0].Name != "on" {
		t.Errorf("order callees = %+v", scoped.Callees)
	}

	// A limit of 3 steps drops level 3, then the last two steps of level 2.
	limited, _ := e.Trace(ctx, "OrderService.pay", 1, 3, Filter{Limit: 3})
	if len(limited.Callers) != 1 || len(limited.Callees) != 2 || limited.Total != 6 || !limited.Truncated {
		t.Errorf("limited = %+v", limited)
	}
	if limited.Callees[1].Name != "save" {
		t.Errorf("kept callees = %+v, want charge and save", limited.Callees)
	}

	// A limit below the number of direct calls still keeps the first ones.
	one, _ := e.Trace(ctx, "OrderService.pay", 1, 3, Filter{Limit: 1})
	if len(one.Callers)+len(one.Callees) != 1 {
		t.Errorf("limit 1 = %+v", one)
	}
}

func TestTraceTargets(t *testing.T) {
	e := readyEngine(t, false)
	ctx := context.Background()

	byEndpoint, err := e.Trace(ctx, "POST /api/orders/{id}/payment", 0, 1, Filter{})
	if err != nil {
		t.Fatal(err)
	}
	if byEndpoint.Start.Type != "shop.order.OrderController" || byEndpoint.Start.Name != "pay" {
		t.Errorf("start = %+v, want the handler OrderController.pay", byEndpoint.Start)
	}

	if _, err := e.Trace(ctx, "pay", 0, 1, Filter{}); !errors.Is(err, ErrAmbiguous) {
		t.Errorf("err = %v, want ErrAmbiguous (OrderController.pay and OrderService.pay)", err)
	}
	if _, err := e.Trace(ctx, "OrderService.refund", 0, 1, Filter{}); !errors.Is(err, ErrNotFound) {
		t.Errorf("err = %v, want ErrNotFound", err)
	}
	if _, err := e.Trace(ctx, "OrderService.pay", -1, 1, Filter{}); !errors.Is(err, ErrInvalidFilter) {
		t.Errorf("err = %v, want ErrInvalidFilter", err)
	}
}

func TestTestsFilters(t *testing.T) {
	e := readyEngine(t, false)
	ctx := context.Background()

	near, err := e.Tests(ctx, "OrderService.pay", Filter{Depth: 2})
	if err != nil {
		t.Fatal(err)
	}
	if len(near.Items) != 2 || near.Total != 2 {
		t.Errorf("depth 2: %+v", near)
	}

	http, _ := e.Tests(ctx, "OrderService.pay", Filter{Kinds: []string{"endpoint"}, Detail: DetailNames})
	if len(http.Items) != 2 || http.Items[0] != (Test{Class: "shop.order.OrderApiTest", Method: "paysOverHttp", Level: 2}) {
		t.Errorf("http tests = %+v", http.Items)
	}

	scoped, _ := e.Tests(ctx, "OrderService.pay", Filter{Scope: Scope{Package: "shop.e2e"}})
	if len(scoped.Items) != 1 || scoped.Items[0].Method != "checksOut" {
		t.Errorf("e2e tests = %+v", scoped.Items)
	}
}

func TestModulesAndViolations(t *testing.T) {
	e := readyEngine(t, false)
	ctx := context.Background()

	modules, _ := e.Modules(ctx, Filter{Scope: Scope{Type: "shop.payment.PaymentService"}, Detail: DetailNames})
	if len(modules.Items) != 1 || modules.Items[0].Name != "payment" || modules.Items[0].BasePackage != "" {
		t.Errorf("module of PaymentService = %+v", modules.Items)
	}

	// order takes part in both: as the source of the cycle and as the
	// target of the internal access.
	order, _ := e.Violations(ctx, Filter{Scope: Scope{Module: "order"}})
	if len(order.Items) != 2 {
		t.Errorf("violations of order = %+v", order.Items)
	}
	cycles, _ := e.Violations(ctx, Filter{Kinds: []string{"cycle"}, Detail: DetailNames})
	if len(cycles.Items) != 1 || cycles.Items[0] != (Violation{Kind: "cycle", Source: "order"}) {
		t.Errorf("cycles = %+v", cycles.Items)
	}
}

func TestModulesOfAMonolith(t *testing.T) {
	e := readyEngine(t, true)
	if _, err := e.Modules(context.Background(), Filter{}); !errors.Is(err, ErrNotSupported) {
		t.Errorf("err = %v, want ErrNotSupported", err)
	}
	if _, err := e.Methods(context.Background(), Filter{}); err != nil {
		t.Errorf("a monolith still has methods: %v", err)
	}
}
