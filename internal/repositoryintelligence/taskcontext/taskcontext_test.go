package taskcontext

import (
	"context"
	"reflect"
	"strings"
	"testing"

	ri "multi_agent/internal/repositoryintelligence"
	"multi_agent/internal/repositoryintelligence/internal/testsupport"
)

// shop is a small analyzed project: order uses payment, shipping uses
// order, and payment and order form a cycle.
type shop struct{}

func method(typeName, name, params, returns string, start int) ri.Method {
	return ri.Method{Type: typeName, Name: name, Kind: "method", Parameters: params, ReturnType: returns,
		File: "src/" + strings.ReplaceAll(typeName, ".", "/") + ".java", StartLine: start, EndLine: start + 5}
}

var shopMethods = []ri.Method{
	{Type: "shop.order.OrderService", Name: "OrderService", Kind: "constructor", Parameters: "PaymentApi payments,\n        OrderRepository orders", File: "src/shop/order/OrderService.java", StartLine: 10, EndLine: 12},
	method("shop.order.OrderService", "place", "Order order", "Order", 14),
	method("shop.order.OrderService", "cancelOrder", "UUID id", "void", 30),
	method("shop.order.OrderController", "post", "OrderInput input", "ResponseEntity<Order>", 20),
	method("shop.payment.PaymentService", "pay", "Order order", "Receipt", 8),
	method("shop.payment.PaymentApi", "charge", "Money amount", "Receipt", 5),
	method("shop.shipping.ShippingService", "ship", "Order order", "void", 9),
}

var shopModules = []ri.Module{
	{Name: "order", BasePackage: "shop.order", Dependencies: []string{"payment"}, DependencyKinds: map[string][]string{"payment": {"uses_component"}}},
	{Name: "payment", BasePackage: "shop.payment", Dependencies: []string{"order"}, ExposedTypes: []string{"shop.payment.PaymentApi"}},
	{Name: "shipping", BasePackage: "shop.shipping", Dependencies: []string{"order"}},
	{Name: "catalog", BasePackage: "shop.catalog"},
}

func (shop) Initialize(ctx context.Context) (ri.InitResult, error)  { return ri.InitResult{}, nil }
func (shop) Synchronize(ctx context.Context) (ri.SyncResult, error) { return ri.SyncResult{}, nil }
func (shop) FilesChanged()                                          {}
func (shop) Status(ctx context.Context) (ri.Status, error) {
	return ri.Status{State: ri.StateReady, SnapshotID: "snap-1"}, nil
}

func (shop) Modules(ctx context.Context, filter ri.Filter) (ri.Result[ri.Module], error) {
	if filter.Scope.Type == "" {
		return ri.Result[ri.Module]{Items: shopModules, Total: len(shopModules)}, nil
	}
	for _, module := range shopModules {
		if strings.HasPrefix(filter.Scope.Type, module.BasePackage+".") {
			return ri.Result[ri.Module]{Items: []ri.Module{{Name: module.Name}}, Total: 1}, nil
		}
	}
	return ri.Result[ri.Module]{}, nil
}

func (shop) Violations(ctx context.Context, filter ri.Filter) (ri.Result[ri.Violation], error) {
	items := []ri.Violation{
		{Kind: "cycle", Source: "order", Target: "payment", Message: "order → payment → order"},
		{Kind: "internal_access", Source: "catalog", Target: "shipping", Message: "not ours"},
	}
	return ri.Result[ri.Violation]{Items: items, Total: len(items)}, nil
}

func (shop) Methods(ctx context.Context, filter ri.Filter) (ri.Result[ri.Method], error) {
	return ri.Result[ri.Method]{Items: shopMethods, Total: len(shopMethods)}, nil
}

func (shop) Endpoints(ctx context.Context, filter ri.Filter) (ri.Result[ri.Endpoint], error) {
	items := []ri.Endpoint{{HTTPMethod: "POST", Path: "/api/orders", Type: "shop.order.OrderController", Handler: "post"}}
	return ri.Result[ri.Endpoint]{Items: items, Total: 1}, nil
}

func (shop) Trace(ctx context.Context, target string, callers, callees int, filter ri.Filter) (ri.TraceResult, error) {
	return ri.TraceResult{}, nil
}

// Tests: OrderServiceTest calls place and cancelOrder; OrderIT reaches
// place two levels away and directly through the endpoint.
func (shop) Tests(ctx context.Context, target string, filter ri.Filter) (ri.Result[ri.Test], error) {
	var items []ri.Test
	switch target {
	case "shop.order.OrderService.place":
		items = []ri.Test{
			{Class: "shop.order.OrderServiceTest", Method: "places", Level: 1, Via: "call", File: "src/test/OrderServiceTest.java", StartLine: 12},
			{Class: "shop.OrderIT", Method: "placesThroughApi", Level: 2, Via: "endpoint", Endpoint: "POST /api/orders", File: "src/test/OrderIT.java", StartLine: 30},
		}
	case "shop.order.OrderService.cancelOrder":
		items = []ri.Test{{Class: "shop.order.OrderServiceTest", Method: "cancels", Level: 1, Via: "call", File: "src/test/OrderServiceTest.java", StartLine: 40}}
	case "POST /api/orders":
		items = []ri.Test{{Class: "shop.OrderIT", Method: "placesThroughApi", Level: 1, Via: "endpoint", Endpoint: "POST /api/orders", File: "src/test/OrderIT.java", StartLine: 30}}
	default:
		return ri.Result[ri.Test]{}, ri.ErrNotFound
	}
	return ri.Result[ri.Test]{Items: items, Total: len(items)}, nil
}

func names(types []Type) string {
	var list []string
	for _, item := range types {
		list = append(list, simpleName(item.Name))
	}
	return strings.Join(list, ",")
}

func build(t *testing.T, task string, budget Budget) TaskContext {
	t.Helper()
	built, err := Build(context.Background(), shop{}, Request{Task: task, Role: "coder"}, budget)
	if err != nil {
		t.Fatal(err)
	}
	return built
}

func TestCandidatesAndRanking(t *testing.T) {
	built := build(t, "Payments should be refunded: add a refund to the payment flow, then OrderService.place and cancelOrder must call it.", Budget{})
	// Named (OrderService; cancelOrder is its method too, so it stays named),
	// then by the keyword "payment", in the order of the names.
	if got := names(built.Types); got != "OrderService,PaymentApi,PaymentService" {
		t.Fatalf("types: %s", got)
	}
	order := built.Types[0]
	if order.Why != "named in the task" || order.Module != "order" || order.File != "src/shop/order/OrderService.java" {
		t.Errorf("OrderService: %+v", order)
	}
	// The methods the task names come first.
	if order.Methods[0].Name != "place" || order.Methods[1].Name != "cancelOrder" || order.Methods[2].Kind != "constructor" {
		t.Errorf("method order: %+v", order.Methods)
	}
	if built.Types[2].Why != `its name contains "Payments" from the task` {
		t.Errorf("keyword reason: %s", built.Types[2].Why)
	}
	if built.SnapshotID != "snap-1" || built.Mode != ri.ModeArchitecture || built.Role != "coder" {
		t.Errorf("header: %+v", built)
	}
}

func TestEndpointAndTests(t *testing.T) {
	built := build(t, "POST /api/orders should accept a coupon.", Budget{})
	// The handler; the words of the path are not keywords.
	if names(built.Types) != "OrderController" || built.Types[0].Why != "handles POST /api/orders named in the task" {
		t.Fatalf("types: %+v", built.Types)
	}
	if len(built.Tests) != 1 || built.Tests[0].Method != "placesThroughApi" || built.Tests[0].Level != 1 {
		t.Errorf("tests through the endpoint: %+v", built.Tests)
	}
}

func TestTestsNearestFirst(t *testing.T) {
	// No method named: the tests of every method of the named type.
	built := build(t, "Clean up OrderService.", Budget{})
	var got []string
	for _, test := range built.Tests {
		got = append(got, test.Method)
	}
	if strings.Join(got, ",") != "cancels,places,placesThroughApi" {
		t.Errorf("tests: %v", got)
	}
}

func TestModulesAroundTheTask(t *testing.T) {
	built := build(t, "Clean up OrderService.", Budget{})
	if len(built.Modules) != 3 {
		t.Fatalf("modules: %+v", built.Modules)
	}
	order, payment, shipping := built.Modules[0], built.Modules[1], built.Modules[2]
	if order.Why != "holds OrderService" || order.neighbor || strings.Join(order.Uses, ",") != "payment (uses_component)" ||
		strings.Join(order.UsedBy, ",") != "payment,shipping" {
		t.Errorf("order: %+v", order)
	}
	if payment.Why != "used by order" || !payment.neighbor || payment.Exposes[0] != "shop.payment.PaymentApi" {
		t.Errorf("payment: %+v", payment)
	}
	if shipping.Why != "uses order" {
		t.Errorf("shipping: %+v", shipping)
	}
	// Only the violations of the task's own modules.
	if len(built.Violations) != 1 || built.Violations[0].Kind != "cycle" {
		t.Errorf("violations: %+v", built.Violations)
	}
	// A module named in the task is one of its own.
	named := build(t, "What does the catalog module do?", Budget{})
	if len(named.Modules) != 1 || named.Modules[0].Name != "catalog" || named.Modules[0].Why != "named in the task" {
		t.Errorf("named module: %+v", named.Modules)
	}
}

func TestMethodWordsBelongToTheNamedTypes(t *testing.T) {
	// The C2 coder's goal in the pilot named the controller's createOrder;
	// OrderService.createOrder (and every other type with that method) came
	// in by the method name alone. Here: cancelOrder of a named type.
	named := build(t, "Change OrderController so that it calls cancelOrder of OrderService.", Budget{})
	if got := names(named.Types); got != "OrderController,OrderService" {
		t.Errorf("only the named types: %s", got)
	}
	// A method name the named types do not have (here the new name, which
	// OrderService has) pulls nothing.
	renamed := build(t, "Rename pay of PaymentService to cancelOrder.", Budget{})
	if got := names(renamed.Types); got != "PaymentService" {
		t.Errorf("a new name pulls nothing: %s", got)
	}
	// Without a named type, the method name finds its types, as before.
	unnamed := build(t, "Make cancelOrder idempotent.", Budget{})
	if got := names(unnamed.Types); got != "OrderService" || unnamed.Types[0].Why != "has the method cancelOrder named in the task" {
		t.Errorf("by the method alone: %s", got)
	}
}

func TestPlaceWordsFindNoTypes(t *testing.T) {
	// The D2 task names modules and a package; their words are no keywords.
	built := build(t, "The payment module exposes PaymentApi. Move it into the new package `shop.payment.api.internal` "+
		"and restrict the order module to it.", Budget{})
	if got := names(built.Types); got != "PaymentApi" {
		t.Errorf("only the named type, no PaymentService by the module word: %s", got)
	}
	// The same word in plain prose still is one.
	prose := build(t, "Payments should be refunded through the payment flow.", Budget{})
	if got := names(prose.Types); got != "PaymentApi,PaymentService" {
		t.Errorf("a plain word stays a keyword: %s", got)
	}
	places := placeWords("Move `com.sivalabs.bookstore.catalog.api` into the catalog module; the orders module's rules. OrderService.place stays.")
	for _, want := range []string{"com", "sivalabs", "bookstore", "api", "catalog", "orders"} {
		if !places[want] {
			t.Errorf("%s is a place word: %v", want, places)
		}
	}
	if places["place"] || places["orderservice.place"] || places["stays"] {
		t.Errorf("a type's method is no place: %v", places)
	}
}

func TestRender(t *testing.T) {
	text := build(t, "Clean up OrderService.", Budget{}).Render()
	for _, want := range []string{
		"(snapshot snap-1)",
		"- shop.order.OrderService: named in the task\n  module order, src/shop/order/OrderService.java\n",
		"  constructor(PaymentApi payments, OrderRepository orders): lines 10-12\n", // no line break in the signature
		"  place(Order order) Order: lines 14-19\n",
		"\nModules as they are now:\n",
		"- order (shop.order): holds OrderService\n  uses: payment (uses_component); used by: payment, shipping\n  other modules can use now: none\n",
		"- payment (shop.payment): used by order\n  other modules can use now: PaymentApi\n",
		"- cycle: order → payment: order → payment → order\n",
		"- shop.order.OrderServiceTest#cancels: reaches OrderService.cancelOrder directly; src/test/OrderServiceTest.java:40\n",
		"- shop.OrderIT#placesThroughApi: reaches OrderService.place, 2 calls away, through POST /api/orders; src/test/OrderIT.java:30\n",
	} {
		if !strings.Contains(text, want) {
			t.Errorf("the text misses %q:\n%s", want, text)
		}
	}
	if strings.Contains(text, "did not fit") {
		t.Error("nothing was left out")
	}
}

func TestBudget(t *testing.T) {
	full := build(t, "Payments: OrderService.place must call the payment.", Budget{})
	limited := build(t, "Payments: OrderService.place must call the payment.", Budget{MaxTypes: 1, MaxModules: 1, MaxTests: 1})
	if names(limited.Types) != "OrderService" || len(limited.Modules) != 1 || len(limited.Tests) != 1 {
		t.Errorf("limits: %s, %d modules, %d tests", names(limited.Types), len(limited.Modules), len(limited.Tests))
	}
	if limited.Dropped != (len(full.Types)-1)+(len(full.Modules)-1)+(len(full.Tests)-1) {
		t.Errorf("dropped %d", limited.Dropped)
	}

	// A token budget leaves out the lowest-ranked first: the keyword types,
	// then the violations and tests; the named type stays.
	small := build(t, "Payments: OrderService.place must call the payment.", Budget{MaxTokens: 220})
	if small.Tokens > 220 && names(small.Types) != "OrderService" {
		t.Errorf("tokens %d with %s", small.Tokens, names(small.Types))
	}
	if names(small.Types) != "OrderService" || len(small.Violations) != 0 || small.Dropped == 0 {
		t.Errorf("token budget: %s, %d violations, %d dropped:\n%s", names(small.Types), len(small.Violations), small.Dropped, small.Render())
	}
	if !strings.Contains(small.Render(), "more items did not fit; the repository tools find them") {
		t.Error("the text must say that items were left out")
	}
}

func TestDeterministic(t *testing.T) {
	task := "Payments: OrderService.place and POST /api/orders; the shipping module."
	first, second := build(t, task, DefaultBudget), build(t, task, DefaultBudget)
	if !reflect.DeepEqual(first, second) || first.Render() != second.Render() {
		t.Error("the same task must give the same context")
	}
}

func TestKeywords(t *testing.T) {
	var got []string
	for _, keyword := range keywords("Move the Payments out of the order service, using events; keep the address in src/main/java/shop/application/Address.java.") {
		got = append(got, keyword.lower)
	}
	if strings.Join(got, ",") != "payment,order,address" { // not "application" from the path
		t.Errorf("keywords: %v", got)
	}
	if !isCamelCase("placeHold") || isCamelCase("place") || isCamelCase("PlaceHold") {
		t.Error("isCamelCase")
	}
}

// TestSample builds a context on the open source sample, when it is there.
func TestSample(t *testing.T) {
	root := testsupport.SamplePath(t, "spring-modulith-with-ddd")
	repo := ri.New(root)
	if _, err := repo.Initialize(context.Background()); err != nil {
		t.Fatal(err)
	}
	built, err := Build(context.Background(), repo, Request{Task: "Patrons should be able to cancel a hold in CirculationDesk.", Role: "coder"}, DefaultBudget)
	if err != nil {
		t.Fatal(err)
	}
	if built.Types[0].Name != "example.borrow.application.CirculationDesk" || built.Types[0].Module != "borrow" {
		t.Errorf("first type: %+v", built.Types[0])
	}
	if len(built.Modules) == 0 || built.Modules[0].Name != "borrow" || len(built.Tests) == 0 || built.Tokens > DefaultBudget.MaxTokens {
		t.Errorf("modules %+v, %d tests, %d tokens", built.Modules, len(built.Tests), built.Tokens)
	}
}
