package trace

import (
	"strings"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/parser"
	"multi_agent/internal/repositoryintelligence/internal/java/sources"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/detect"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/endpoints"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
	"multi_agent/internal/repositoryintelligence/internal/testsupport"
)

// step is the short form of a trace step used in the tests.
type step struct {
	level int
	kind  string
	name  string // simple type name + "." + method
}

func shortSteps(steps []Step) []step {
	var result []step
	for _, s := range steps {
		simple := s.Type[strings.LastIndex(s.Type, ".")+1:]
		result = append(result, step{s.Level, s.Kind, simple + "." + s.Name})
	}
	return result
}

func checkSteps(t *testing.T, got []Step, want []step) {
	t.Helper()
	short := shortSteps(got)
	if len(short) != len(want) {
		for _, s := range short {
			t.Logf("got %+v", s)
		}
		t.Fatalf("got %d steps, want %d", len(short), len(want))
	}
	for i := range want {
		if short[i] != want[i] {
			t.Errorf("step %d = %+v, want %+v", i, short[i], want[i])
		}
	}
}

// newTracer parses the sources and prepares a tracer for them.
func newTracer(sources map[string]string) *Tracer {
	files := parseFiles(sources)
	return New(files, endpoints.Find(files))
}

func parseFiles(sources map[string]string) []syntax.File {
	var files []syntax.File
	for path, source := range sources {
		files = append(files, parser.Parse(path, source))
	}
	return files
}

// orderFlow has every kind of step: a call, an interface call with its
// implementation, a library method, a record accessor, an event with two
// listeners, and a call loop.
var orderFlow = map[string]string{
	"web/OrderController.java": `package com.shop.web;
import com.shop.order.*;
@RestController
class OrderController {
    private final OrderPort orders;
    @PostMapping("/orders")
    Long create(CreateOrder command) {
        return orders.place(command);
    }
}`,
	"order/CreateOrder.java": "package com.shop.order; public record CreateOrder(String sku) {}",
	"order/OrderPort.java":   "package com.shop.order; public interface OrderPort { Long place(CreateOrder command); }",
	"order/OrderService.java": `package com.shop.order;
class OrderService implements OrderPort {
    private final OrderRepository repository;
    private final ApplicationEventPublisher events;
    public Long place(CreateOrder command) {
        String sku = command.sku();
        repository.save(sku);
        events.publishEvent(new OrderPlaced(sku));
        return audit();
    }
    Long audit() { return place(null); }
}`,
	"order/OrderRepository.java": "package com.shop.order; interface OrderRepository extends JpaRepository<String, Long> {}",
	"order/OrderPlaced.java":     "package com.shop.order; public record OrderPlaced(String sku) {}",
	"stock/StockListener.java": `package com.shop.stock;
import com.shop.order.OrderPlaced;
class StockListener {
    @ApplicationModuleListener
    void on(OrderPlaced event) { reserve(); }
    void reserve() { }
}`,
	"mail/MailListener.java": `package com.shop.mail;
import com.shop.order.OrderPlaced;
class MailListener {
    @EventListener
    void send(OrderPlaced event) { }
}`,
}

func TestTraceCallees(t *testing.T) {
	tracer := newTracer(orderFlow)
	trace := tracer.Trace("com.shop.web.OrderController", "create", Options{Callees: 5})

	if trace.Start.Kind != StepStart || trace.Start.Endpoint != "POST /orders" {
		t.Errorf("start = %+v", trace.Start)
	}
	checkSteps(t, trace.Callees, []step{
		{1, StepCall, "OrderPort.place"},
		// The implementation resolves the same call: same level.
		{1, StepImplementation, "OrderService.place"},
		{2, StepGenerated, "CreateOrder.sku"},
		{2, StepLibrary, "OrderRepository.save"},
		{2, StepEvent, "OrderPlaced.OrderPlaced"},
		{2, StepListener, "MailListener.send"},
		{2, StepListener, "StockListener.on"},
		{3, StepCall, "StockListener.reserve"},
		{2, StepCall, "OrderService.audit"},
		// audit() calls place() again: shown, but not expanded a second time.
		{3, StepCall, "OrderService.place"},
	})
	if len(trace.Callers) != 0 {
		t.Errorf("no callers were asked for: %+v", trace.Callers)
	}
}

func TestTraceCalleeLevelLimit(t *testing.T) {
	tracer := newTracer(orderFlow)
	trace := tracer.Trace("com.shop.web.OrderController", "create", Options{Callees: 1})

	checkSteps(t, trace.Callees, []step{
		{1, StepCall, "OrderPort.place"},
		{1, StepImplementation, "OrderService.place"},
	})
}

func TestTraceCallers(t *testing.T) {
	tracer := newTracer(orderFlow)
	trace := tracer.Trace("com.shop.stock.StockListener", "reserve", Options{Callers: 3})

	checkSteps(t, trace.Callers, []step{
		{1, StepCaller, "StockListener.on"},
		// on() is a listener: whoever publishes its event leads to it.
		{2, StepPublisher, "OrderService.place"},
		{3, StepCaller, "OrderService.audit"},
		// The controller calls place() through the OrderPort interface.
		{3, StepCaller, "OrderController.create"},
	})

	publisher := trace.Callers[1]
	if publisher.Through != "com.shop.order.OrderPlaced" || publisher.CallLine != 8 {
		t.Errorf("publisher = %+v, want OrderPlaced published on line 8", publisher)
	}
	controller := trace.Callers[3]
	if controller.Through != "com.shop.order.OrderPort" || controller.Endpoint != "POST /orders" {
		t.Errorf("controller = %+v, want a call through OrderPort from POST /orders", controller)
	}
}

func TestTraceBothDirectionsIndependently(t *testing.T) {
	tracer := newTracer(orderFlow)
	trace := tracer.Trace("com.shop.order.OrderService", "place", Options{Callers: 1, Callees: 0})

	if len(trace.Callees) != 0 {
		t.Errorf("callees were not asked for: %+v", trace.Callees)
	}
	checkSteps(t, trace.Callers, []step{
		{1, StepCaller, "OrderService.audit"},
		{1, StepCaller, "OrderController.create"},
	})
}

func TestTraceEventToListenerOfSupertype(t *testing.T) {
	tracer := newTracer(map[string]string{
		"web/CartController.java": `package com.shop.web;
import com.shop.cart.*;
@RestController
class CartController {
    @PostMapping("/cart")
    void add() {
        CartItem item = new CartItem();
        item.added();
    }
}`,
		"cart/CartItem.java": `package com.shop.cart;
public class CartItem extends AbstractAggregateRoot<CartItem> {
    public void added() { registerEvent(new CartEvent.ItemAdded(1)); }
}`,
		"cart/CartEvent.java": `package com.shop.cart;
public sealed interface CartEvent {
    record ItemAdded(long id) implements CartEvent { }
}`,
		"log/Logger.java": `package com.shop.log;
import com.shop.cart.CartEvent;
class Logger {
    @EventListener
    void onCart(CartEvent event) { }
}`,
	})

	down := tracer.Trace("com.shop.web.CartController", "add", Options{Callees: 5})
	checkSteps(t, down.Callees, []step{
		// item is a local variable: "CartItem item = new CartItem();"
		{1, StepCall, "CartItem.added"},
		{2, StepLibrary, "CartItem.registerEvent"},
		{2, StepEvent, "ItemAdded.CartEvent.ItemAdded"},
		// The listener takes the parent type CartEvent.
		{2, StepListener, "Logger.onCart"},
	})

	// And back up: the listener leads to the endpoint.
	up := tracer.Trace("com.shop.log.Logger", "onCart", Options{Callers: 5})
	checkSteps(t, up.Callers, []step{
		{1, StepPublisher, "CartItem.added"},
		{2, StepCaller, "CartController.add"},
	})
	if up.Callers[1].Endpoint != "POST /cart" {
		t.Errorf("the top caller should be the endpoint: %+v", up.Callers[1])
	}
}

func TestFindMethods(t *testing.T) {
	tracer := newTracer(orderFlow)

	got := tracer.FindMethods("OrderService.place")
	if len(got) != 1 || got[0].Type != "com.shop.order.OrderService" {
		t.Errorf("OrderService.place = %+v", got)
	}
	if got := tracer.FindMethods("com.shop.order.OrderPort.place"); len(got) != 1 {
		t.Errorf("full name = %+v", got)
	}
	if got := tracer.FindMethods("OrderService.missing"); len(got) != 0 {
		t.Errorf("missing method = %+v", got)
	}
}

func TestTraceStepLocations(t *testing.T) {
	tracer := newTracer(orderFlow)
	trace := tracer.Trace("com.shop.web.OrderController", "create", Options{Callees: 5})

	if trace.Start.File != "web/OrderController.java" || trace.Start.StartLine != 6 || trace.Start.EndLine != 9 {
		t.Errorf("start = %+v", trace.Start)
	}
	if trace.Callees[0].CallLine != 8 {
		t.Errorf("OrderPort.place is called on line 8, got %d", trace.Callees[0].CallLine)
	}
	if library := trace.Callees[3]; library.File != "" {
		t.Errorf("a library method has no project file: %+v", library)
	}
}

// The POST /orders trace of the bookstore sample, checked by hand against
// the source (sivaprasadreddy/spring-modular-monolith @ 2933f5f).
func TestTraceSampleBookstore(t *testing.T) {
	path := testsupport.SamplePath(t, "spring-modular-monolith")
	app, err := detect.Detect(path)
	if err != nil {
		t.Fatal(err)
	}
	files, _ := sources.Read(app.Java)
	tracer := New(files, endpoints.Find(files))

	var trace Trace
	for _, e := range endpoints.Find(files) {
		if e.HTTPMethod == "POST" && e.Path == "/orders" {
			trace = tracer.TraceEndpoint(e, Options{Callees: 10})
		}
	}

	// The key steps, in this order: validate the product in the catalog
	// module, create and save the order, publish the event, handle it in
	// inventory and notifications.
	wantInOrder := []string{
		"ProductServiceClient.validate",
		"ProductApi.getByCode",
		"ProductService.getByCode",
		"OrderService.createOrder",
		"OrderRepository.save",
		"OrderCreatedEvent.OrderCreatedEvent",
		"OrderEventInventoryHandler.handle",
		"InventoryService.decreaseStockLevel",
		"OrderEventNotificationHandler.handle",
	}
	next := 0
	for _, s := range shortSteps(trace.Callees) {
		if next < len(wantInOrder) && s.name == wantInOrder[next] {
			next++
		}
	}
	if next != len(wantInOrder) {
		t.Errorf("missing step %q (found %d of %d in order)", wantInOrder[next], next, len(wantInOrder))
	}

	// Up from the inventory: which endpoint leads to a stock decrease?
	up := tracer.Trace("com.sivalabs.bookstore.inventory.domain.InventoryService", "decreaseStockLevel", Options{Callers: 5})
	found := false
	for _, s := range up.Callers {
		if s.Endpoint == "POST /orders" {
			found = true
		}
	}
	if !found {
		t.Errorf("going up from decreaseStockLevel should reach POST /orders: %+v", shortSteps(up.Callers))
	}
}

func TestTraceFollowsOnlyTheListenerOverloadThatHandlesTheEvent(t *testing.T) {
	tracer := newTracer(map[string]string{
		"order/OrderService.java": `package com.shop.order;
class OrderService {
    private final ApplicationEventPublisher events;
    void cancel() { events.publishEvent(new OrderEvent.Cancelled()); }
}`,
		"order/OrderEvent.java": `package com.shop.order;
public sealed interface OrderEvent {
    record Paid() implements OrderEvent { }
    record Cancelled() implements OrderEvent { }
}`,
		"credit/CreditListener.java": `package com.shop.credit;
import com.shop.order.OrderEvent;
class CreditListener {
    @ApplicationModuleListener
    void on(OrderEvent.Paid event) { spend(); }
    @ApplicationModuleListener
    void on(OrderEvent.Cancelled event) { release(); }
    void spend() { }
    void release() { }
}`,
	})

	trace := tracer.Trace("com.shop.order.OrderService", "cancel", Options{Callees: 3})
	checkSteps(t, trace.Callees, []step{
		// publishEvent is called on Spring's ApplicationEventPublisher, not a
		// project type, so it is not a step of its own.
		{1, StepEvent, "Cancelled.OrderEvent.Cancelled"},
		{1, StepListener, "CreditListener.on"},
		// Only on(Cancelled) is followed: release, not spend.
		{2, StepCall, "CreditListener.release"},
	})
	if listener := trace.Callees[1]; listener.StartLine != 6 || listener.EndLine != 7 {
		t.Errorf("listener lines = %d-%d, want the on(Cancelled) overload at 6-7", listener.StartLine, listener.EndLine)
	}
}

func TestTraceLibraryCallsAndFrameworkCallers(t *testing.T) {
	tracer := newTracer(map[string]string{
		"report/ReportJob.java": `package com.shop.report;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.List;
@Component
class ReportJob {
    private final JdbcTemplate jdbc;
    private final List<String> names;
    @Scheduled(cron = "0 0 * * * *")
    void run() {
        jdbc.update("delete from report");
        names.add("x");
        export();
    }
    void export() { }
}`,
		"report/AuditFilter.java": `package com.shop.report;
class AuditFilter extends BaseFilter {
    protected void doFilterInternal(Object request) { }
}`,
		"report/BaseFilter.java": `package com.shop.report;
import org.springframework.web.filter.OncePerRequestFilter;
abstract class BaseFilter extends OncePerRequestFilter { }`,
	})

	trace := tracer.Trace("com.shop.report.ReportJob", "run", Options{Callers: 1, Callees: 1})
	// The JdbcTemplate call is shown; List.add of the JDK is not.
	checkSteps(t, trace.Callees, []step{
		{1, StepLibrary, "JdbcTemplate.update"},
		{1, StepCall, "ReportJob.export"},
	})
	if trace.Callees[0].Type != "org.springframework.jdbc.core.JdbcTemplate" {
		t.Errorf("library type = %q, want the full name from the import", trace.Callees[0].Type)
	}
	if len(trace.Callers) != 1 || trace.Callers[0].Kind != StepFramework || trace.Callers[0].Name != `@Scheduled(cron = "0 0 * * * *")` {
		t.Errorf("callers = %+v, want one framework step for @Scheduled", trace.Callers)
	}

	filter := tracer.Trace("com.shop.report.AuditFilter", "doFilterInternal", Options{Callers: 1})
	if len(filter.Callers) != 1 || filter.Callers[0].Name != "OncePerRequestFilter.doFilterInternal" {
		t.Errorf("filter callers = %+v, want OncePerRequestFilter.doFilterInternal through the base class", filter.Callers)
	}
}
