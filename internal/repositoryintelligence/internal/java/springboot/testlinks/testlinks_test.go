package testlinks

import (
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/parser"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/endpoints"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// A small project with a controller, a service, a repository port with an
// adapter, and four kinds of tests: a unit test with a mock, a direct
// service test, an HTTP test with MockMvc, and a test with a helper method.
var testedShop = map[string]string{
	"web/OrderController.java": `package com.shop.web;
import com.shop.order.OrderService;
@RestController
@RequestMapping("/api/orders")
class OrderController {
    private final OrderService service;
    @PostMapping("/{id}/payment")
    void pay(@PathVariable String id) { service.pay(id); }
}`,
	"order/OrderService.java": `package com.shop.order;
public class OrderService {
    private final OrderPort port;
    public void pay(String id) { port.markPaid(id); }
    public void cancel(String id) { }
}`,
	"order/OrderPort.java":    "package com.shop.order; public interface OrderPort { void markPaid(String id); }",
	"order/OrderAdapter.java": "package com.shop.order; class OrderAdapter implements OrderPort { public void markPaid(String id) { } }",
}

var shopTests = map[string]string{
	"order/OrderServiceTest.java": `package com.shop.order;
class OrderServiceTest {
    @Mock OrderPort port;
    @InjectMocks OrderService service;

    @Test
    void paysOrder() {
        service.pay("1");
        verify(port).markPaid("1");
        port.markPaid("2");
    }

    @Test
    void cancelsWithHelper() {
        cancelFirst();
    }

    void cancelFirst() { service.cancel("1"); }
}`,
	"web/OrderApiTest.java": `package com.shop.web;
class OrderApiTest {
    private MockMvc mvc;

    @Test
    void paysOverHttp() throws Exception {
        mvc.perform(post("/api/orders/{id}/payment", "42"));
    }

    @Test
    void wrongMethodDoesNotMatch() throws Exception {
        mvc.perform(get("/api/orders/42/payment"));
    }

    void notATest() { }
}`,
}

func testIndexForShop(maxLevel int) *Index {
	return newIndex(parseFiles(testedShop), parseFiles(shopTests), maxLevel)
}

// linkNames lists the tests of a method as "Class.method level via".
func linkNames(links []Link) []string {
	var names []string
	for _, link := range links {
		class := link.Test.Class[lastIndexDot(link.Test.Class)+1:]
		names = append(names, class+"."+link.Test.Method+" "+string(rune('0'+link.Level))+" "+link.Via)
	}
	return names
}

func lastIndexDot(name string) int {
	for i := len(name) - 1; i >= 0; i-- {
		if name[i] == '.' {
			return i
		}
	}
	return -1
}

func checkLinks(t *testing.T, index *Index, typeName, method string, want []string) {
	t.Helper()
	got := linkNames(index.TestsFor(typeName, method))
	if len(got) != len(want) {
		t.Errorf("%s.%s tests = %v, want %v", typeName, method, got, want)
		return
	}
	for i := range want {
		if got[i] != want[i] {
			t.Errorf("%s.%s tests = %v, want %v", typeName, method, got, want)
			return
		}
	}
}

func TestFindsTestMethods(t *testing.T) {
	index := testIndexForShop(5)
	if len(index.Tests()) != 4 {
		t.Errorf("tests = %+v, want the 4 methods annotated @Test", index.Tests())
	}
}

func TestTestsPerMethod(t *testing.T) {
	index := testIndexForShop(5)

	// Called directly by the unit test, and reached over HTTP through the
	// controller one level deeper.
	checkLinks(t, index, "com.shop.order.OrderService", "pay", []string{
		"OrderServiceTest.paysOrder 1 call",
		"OrderApiTest.paysOverHttp 2 endpoint",
	})

	// The HTTP test sends POST /api/orders/{id}/payment to the handler.
	checkLinks(t, index, "com.shop.web.OrderController", "pay", []string{
		"OrderApiTest.paysOverHttp 1 endpoint",
	})

	// The unit test mocks OrderPort: service.pay() calls the mock, so the
	// real adapter is not tested by it. The HTTP test reaches the adapter.
	checkLinks(t, index, "com.shop.order.OrderAdapter", "markPaid", []string{
		"OrderApiTest.paysOverHttp 3 endpoint",
	})

	// The helper method in the test class is not a level of its own.
	checkLinks(t, index, "com.shop.order.OrderService", "cancel", []string{
		"OrderServiceTest.cancelsWithHelper 1 call",
	})
}

func TestTestLevelLimit(t *testing.T) {
	index := testIndexForShop(1)
	if links := index.TestsFor("com.shop.order.OrderAdapter", "markPaid"); len(links) != 0 {
		t.Errorf("level 3 is beyond the limit of 1: %v", linkNames(links))
	}
}

func TestRequestURLsBuiltFromConstants(t *testing.T) {
	tests := parseFiles(map[string]string{
		"web/Paths.java": `package com.shop.web;
public final class Paths {
    public static final String ORDERS = "/api/orders";
}`,
		"web/PaymentApiTest.java": `package com.shop.web;
class PaymentApiTest {
    private static final String BASE = Paths.ORDERS;
    private MockMvc mvc;

    @Test
    void paysWithConstants() throws Exception {
        String id = "42";
        mvc.perform(post(BASE + "/" + id + "/payment"));
    }
}`,
	})
	index := newIndex(parseFiles(testedShop), tests, 5)

	checkLinks(t, index, "com.shop.web.OrderController", "pay", []string{
		"PaymentApiTest.paysWithConstants 1 endpoint",
	})
}

func TestRequestsThroughHelpersAndLoops(t *testing.T) {
	sources := parseFiles(map[string]string{
		"web/AlbumController.java": `package com.shop.web;
@RestController
@RequestMapping("/api/albums")
class AlbumController {
    @GetMapping("/{id}") void get(@PathVariable String id) { }
    @PostMapping("/{id}/content") void content(@PathVariable String id) { }
    @PostMapping("/{id}/options") void options(@PathVariable String id) { }
    @DeleteMapping("/{id}") void delete(@PathVariable String id) { }
}`,
	})
	tests := parseFiles(map[string]string{
		"web/Requests.java": `package com.shop.web;
public class Requests {
    public static void delete(MockMvc mvc, String id) throws Exception {
        String url = "/api/albums/" + id;
        mvc.perform(MockMvcRequestBuilders.delete(url));
    }
}`,
		"web/AlbumApiTest.java": `package com.shop.web;
class AlbumApiTest {
    private MockMvc mvc;
    final String base = "/api/albums/" + java.util.UUID.randomUUID();

    private void send(String path) throws Exception {
        mvc.perform(post(base + path));
    }

    @Test
    void readsAlbum() throws Exception {
        String url = "/api/albums/42";
        mvc.perform(get(url));
    }

    @Test
    void editsContent() throws Exception {
        send("/content");
    }

    @Test
    void runsEveryAction() throws Exception {
        for (var path : List.of("/content", "/options")) {
            mvc.perform(post(base + path));
        }
    }

    @Test
    void deletesThroughAHelperClass() throws Exception {
        Requests.delete(mvc, "7");
    }
}`,
	})
	index := newIndex(sources, tests, 5)
	cases := map[string][]string{
		"get":     {"AlbumApiTest.readsAlbum 1 endpoint"},                                              // a local variable
		"content": {"AlbumApiTest.editsContent 1 endpoint", "AlbumApiTest.runsEveryAction 1 endpoint"}, // a helper argument, a loop element
		"options": {"AlbumApiTest.runsEveryAction 1 endpoint"},                                         // only the loop sends /options
		"delete":  {"AlbumApiTest.deletesThroughAHelperClass 1 endpoint"},                              // a static helper in another test class
	}
	for handler, want := range cases {
		checkLinks(t, index, "com.shop.web.AlbumController", handler, want)
	}
}

func TestEventsReachListeners(t *testing.T) {
	sources := parseFiles(map[string]string{
		"order/OrderPlaced.java": `package com.shop.order;
public record OrderPlaced(String id) {}`,
		"order/OrderService.java": `package com.shop.order;
class OrderService {
    private ApplicationEventPublisher events;
    void place(String id) {
        events.publishEvent(new OrderPlaced(id));
    }
}`,
		"stock/StockListener.java": `package com.shop.stock;
import com.shop.order.OrderPlaced;
class StockListener {
    private StockService stock;
    @ApplicationModuleListener
    void on(OrderPlaced event) {
        stock.reserve(event.id());
    }
}`,
		"stock/StockService.java": `package com.shop.stock;
class StockService {
    void reserve(String id) { }
}`,
	})
	tests := parseFiles(map[string]string{
		"order/OrderServiceTest.java": `package com.shop.order;
class OrderServiceTest {
    private OrderService service;
    @Test
    void placesOrder() {
        service.place("1");
    }
}`,
		"stock/StockModuleTest.java": `package com.shop.stock;
import com.shop.order.OrderPlaced;
class StockModuleTest {
    @Test
    void reservesOnOrder(Scenario scenario) {
        var event = new OrderPlaced("1");
        scenario.publish(event).andWaitForStateChange(() -> true);
    }
    @Test
    void sendsOnAnotherBus(MessageBus bus) {
        bus.publish(new OrderPlaced("2"));
    }
}`,
	})
	index := newIndex(sources, tests, 5)
	// A listener shares the level of the call that publishes its event.
	checkLinks(t, index, "com.shop.stock.StockListener", "on", []string{
		"StockModuleTest.reservesOnOrder 1 call", "OrderServiceTest.placesOrder 2 call",
	})
	checkLinks(t, index, "com.shop.stock.StockService", "reserve", []string{
		"StockModuleTest.reservesOnOrder 2 call", "OrderServiceTest.placesOrder 3 call",
	})
}

// newIndex builds the index with the endpoints found in the sources.
func newIndex(sources, tests []syntax.File, maxLevel int) *Index {
	return New(sources, tests, endpoints.Find(sources), maxLevel)
}

func parseFiles(sources map[string]string) []syntax.File {
	var files []syntax.File
	for path, source := range sources {
		files = append(files, parser.Parse(path, source))
	}
	return files
}
