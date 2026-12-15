package endpoints

import (
	"strings"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/parser"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

const orderController = `package com.shop.order.web;

@RestController
@RequestMapping("/api/orders")
class OrderController {

    OrderController(OrderService service) { }

    @GetMapping
    List<OrderDto> list() { return null; }

    @GetMapping("/{id}")
    OrderDto get(@PathVariable UUID id) { return null; }

    @PostMapping(value = "/", consumes = "application/json")
    ResponseEntity<OrderDto> create(@RequestBody CreateOrder command) { return null; }

    @org.springframework.web.bind.annotation.DeleteMapping(path = "/{id}")
    void delete(@PathVariable UUID id) { }

    @RequestMapping(value = {"/search", "/find"}, method = {RequestMethod.GET, RequestMethod.POST})
    List<OrderDto> search(String query) { return null; }

    @RequestMapping("/legacy")
    String legacy() { return ""; }

    private void helper() { }
}
`

func TestFindEndpoints(t *testing.T) {
	files := []syntax.File{
		parser.Parse("OrderController.java", orderController),
		parser.Parse("HomeController.java", `package com.shop.web;
@Controller
public class HomeController {
    @GetMapping("/")
    public String home() { return "index"; }
}`),
		parser.Parse("OrderService.java", `package com.shop.order;
@Service
public class OrderService {
    @GetMapping("/not-a-controller")
    public void ignored() { }
}`),
	}

	endpoints := Find(files)

	type endpoint struct{ method, path, handler string }
	want := []endpoint{
		{"GET", "/api/orders", "list"},
		{"GET", "/api/orders/{id}", "get"},
		{"POST", "/api/orders", "create"},
		{"DELETE", "/api/orders/{id}", "delete"},
		{"GET", "/api/orders/search", "search"},
		{"POST", "/api/orders/search", "search"},
		{"GET", "/api/orders/find", "search"},
		{"POST", "/api/orders/find", "search"},
		{"ANY", "/api/orders/legacy", "legacy"},
		{"GET", "/", "home"},
	}

	if len(endpoints) != len(want) {
		for _, e := range endpoints {
			t.Logf("found %s %s -> %s", e.HTTPMethod, e.Path, e.Handler)
		}
		t.Fatalf("found %d endpoints, want %d", len(endpoints), len(want))
	}
	for i, w := range want {
		e := endpoints[i]
		got := endpoint{e.HTTPMethod, e.Path, e.Handler}
		if got != w {
			t.Errorf("endpoint %d = %+v, want %+v", i, got, w)
		}
	}

	get := endpoints[1]
	if get.Controller != "com.shop.order.web.OrderController" || get.ReturnType != "OrderDto" ||
		get.Parameters != "@PathVariable UUID id" || get.File != "OrderController.java" ||
		get.StartLine != 12 || get.EndLine != 13 {
		t.Errorf("details of get = %+v", get)
	}
}

func TestJoinPath(t *testing.T) {
	cases := [][3]string{
		{"", "", "/"},
		{"/api", "", "/api"},
		{"", "/x", "/x"},
		{"/api/", "/x/", "/api/x"},
		{"api", "x", "/api/x"},
	}
	for _, c := range cases {
		if got := joinPath(c[0], c[1]); got != c[2] {
			t.Errorf("joinPath(%q, %q) = %q, want %q", c[0], c[1], got, c[2])
		}
	}
}

func TestEndpointPathsFromConstants(t *testing.T) {
	files := parseFiles(map[string]string{
		"audit/AuditPaths.java": `package com.shop.audit;
public final class AuditPaths {
    public static final String API = "/internal";
    static final String PUSH = API + "/audit-push";
}`,
		"audit/AuditController.java": `package com.shop.audit;
@RestController
@RequestMapping(AuditController.BASE)
class AuditController {
    static final String BASE = "/api";
    @PostMapping(value = AuditPaths.PUSH, consumes = "application/json")
    void receive() { }
    @GetMapping(AuditPaths.API + "/{id}")
    void read() { }
    @GetMapping(Unknown.PATH)
    void unknown() { }
}`,
	})
	var got []string
	for _, e := range Find(files) {
		got = append(got, e.HTTPMethod+" "+e.Path)
	}
	want := []string{"POST /api/internal/audit-push", "GET /api/internal/{id}", "GET /api/Unknown.PATH"}
	if strings.Join(got, ", ") != strings.Join(want, ", ") {
		t.Errorf("endpoints = %v, want %v", got, want)
	}
}

func parseFiles(sources map[string]string) []syntax.File {
	var files []syntax.File
	for path, source := range sources {
		files = append(files, parser.Parse(path, source))
	}
	return files
}
