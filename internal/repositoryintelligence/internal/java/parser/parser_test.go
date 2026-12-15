package parser

import (
	"reflect"
	"slices"
	"strings"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// orderService contains the tricky cases: words and braces in comments,
// strings, char literals and text blocks; a class literal; nested,
// anonymous, record and enum types. The line numbers in the test refer
// to this text.
const orderService = `// class Fake in a comment
/* interface AlsoFake { } */
package com.shop.order;

import java.util.List;
import static java.util.Objects.requireNonNull;
import com.shop.payment.*;

/**
 * Javadoc mentions class Nope { with a brace.
 */
@Service
@RequiredArgsConstructor
public class OrderService {

    private final String text = "class InString {";
    private final char brace = '{';
    private final String block = """
        record Fake(int a) {
        """;

    public Class<?> type() {
        return OrderService.class;
    }

    static class Inner {
        void run() {
            Runnable r = new Runnable() {
                public void run() { }
            };
        }
    }

    public record Line(String sku, int qty) {
        public Line {
            requireNonNull(sku);
        }
    }

    enum Status { NEW, PAID { }, CANCELLED }
}

interface OrderPort {
    void save();
}

@interface Audited {
}
`

func TestParsePackageAndImports(t *testing.T) {
	file := Parse("OrderService.java", orderService)

	if file.Package != "com.shop.order" {
		t.Errorf("package = %q", file.Package)
	}

	want := []syntax.Import{
		{Name: "java.util.List", Line: 5},
		{Name: "java.util.Objects.requireNonNull", Static: true, Line: 6},
		{Name: "com.shop.payment.*", Wildcard: true, Line: 7},
	}
	if !slices.Equal(file.Imports, want) {
		t.Errorf("imports = %+v\nwant      %+v", file.Imports, want)
	}
}

func TestParseTypes(t *testing.T) {
	file := Parse("OrderService.java", orderService)

	want := []struct {
		qualifiedName string
		kind          string
		outer         string
		startLine     int
		endLine       int
	}{
		{"com.shop.order.OrderService", "class", "", 12, 41},
		{"com.shop.order.OrderService.Inner", "class", "com.shop.order.OrderService", 26, 32},
		{"com.shop.order.OrderService.Line", "record", "com.shop.order.OrderService", 34, 38},
		{"com.shop.order.OrderService.Status", "enum", "com.shop.order.OrderService", 40, 40},
		{"com.shop.order.OrderPort", "interface", "", 43, 45},
		{"com.shop.order.Audited", "annotation", "", 47, 48},
	}

	if len(file.Types) != len(want) {
		for _, typ := range file.Types {
			t.Logf("found %s (%s)", typ.QualifiedName, typ.Kind)
		}
		t.Fatalf("found %d types, want %d", len(file.Types), len(want))
	}

	for i, w := range want {
		got := file.Types[i]
		if got.QualifiedName != w.qualifiedName || got.Kind != w.kind || got.Outer != w.outer ||
			got.StartLine != w.startLine || got.EndLine != w.endLine {
			t.Errorf("type %d = %s %s outer=%q lines %d-%d\nwant       %s %s outer=%q lines %d-%d",
				i, got.Kind, got.QualifiedName, got.Outer, got.StartLine, got.EndLine,
				w.kind, w.qualifiedName, w.outer, w.startLine, w.endLine)
		}
	}
}

func TestParseModifiersAndAnnotations(t *testing.T) {
	file := Parse("OrderService.java", orderService)

	service := file.Types[0]
	wantAnnotations := []syntax.Annotation{{Name: "Service"}, {Name: "RequiredArgsConstructor"}}
	if !slices.Equal(service.Annotations, wantAnnotations) {
		t.Errorf("annotations = %v", service.Annotations)
	}
	if !slices.Equal(service.Modifiers, []string{"public"}) {
		t.Errorf("modifiers = %v", service.Modifiers)
	}

	inner := file.Types[1]
	if !slices.Equal(inner.Modifiers, []string{"static"}) {
		t.Errorf("inner modifiers = %v", inner.Modifiers)
	}
}

func TestParsePackageInfo(t *testing.T) {
	source := `/**
 * Isolated channel.
 */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {"shared"})
package com.example.demo.getyourguide;
`
	file := Parse("package-info.java", source)

	if file.Package != "com.example.demo.getyourguide" {
		t.Errorf("package = %q", file.Package)
	}
	// The string value survives, even though cleaning blanks strings.
	want := []syntax.Annotation{{
		Name:      "org.springframework.modulith.ApplicationModule",
		Arguments: `allowedDependencies = {"shared"}`,
	}}
	if !slices.Equal(file.PackageAnnotations, want) {
		t.Errorf("package annotations = %v, want %v", file.PackageAnnotations, want)
	}
	if len(file.Types) != 0 {
		t.Errorf("package-info should declare no types, found %d", len(file.Types))
	}
}

func TestParseRecordKeywordIsContextual(t *testing.T) {
	source := `package p;
class Recorder {
    String record;
    void record(String record) { }
}
`
	file := Parse("Recorder.java", source)
	if len(file.Types) != 1 || file.Types[0].Name != "Recorder" {
		t.Errorf("types = %+v, want only Recorder", file.Types)
	}
}

// controller has methods of many shapes. Line numbers in the test refer to it.
const controller = `package com.shop.order.web;

@RestController
@RequestMapping("/api/orders")
class OrderController {

    private final OrderService service = create("x");

    OrderController(OrderService service) {
        this.service = service;
    }

    @GetMapping("/{id}")
    public ResponseEntity<OrderDto> get(@PathVariable UUID id) {
        Runnable r = new Runnable() {
            public void run() { }
        };
        return ResponseEntity.ok(service.find(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public <T> Map<String, T> create(
            @RequestBody @Valid CreateOrder command) {
        record Local(int a) { }
        return null;
    }

    enum Status {
        NEW, PAID("p");
        Status() { }
        Status(String code) { }
        String code() { return ""; }
    }

    interface Port {
        void save(Order order);
        default int size() { return 0; }
    }

    @interface Audited {
        String[] tags() default {"a", "b"};
    }
}
`

func TestParseMethods(t *testing.T) {
	file := Parse("OrderController.java", controller)

	type method struct {
		owner, name, kind, returnType, parameters string
		startLine, endLine                        int
	}
	var got []method
	for _, typ := range file.Types {
		for _, m := range typ.Methods {
			if m.Implicit {
				continue // written by the compiler: see TestImplicitMembers
			}
			got = append(got, method{typ.Name, m.Name, m.Kind, m.ReturnType, m.Parameters, m.StartLine, m.EndLine})
		}
	}

	want := []method{
		{"OrderController", "OrderController", "constructor", "", "OrderService service", 9, 11},
		{"OrderController", "get", "method", "ResponseEntity<OrderDto>", "@PathVariable UUID id", 13, 19},
		{"OrderController", "create", "method", "Map<String, T>", "@RequestBody @Valid CreateOrder command", 21, 27},
		{"Status", "Status", "constructor", "", "", 31, 31},
		{"Status", "Status", "constructor", "", "String code", 32, 32},
		{"Status", "code", "method", "String", "", 33, 33},
		{"Port", "save", "method", "void", "Order order", 37, 37},
		{"Port", "size", "method", "int", "", 38, 38},
		{"Audited", "tags", "method", "String[]", "", 42, 42},
	}

	if len(got) != len(want) {
		for _, m := range got {
			t.Logf("found %s.%s (%s) lines %d-%d", m.owner, m.name, m.kind, m.startLine, m.endLine)
		}
		t.Fatalf("found %d methods, want %d", len(got), len(want))
	}
	for i := range want {
		if got[i] != want[i] {
			t.Errorf("method %d = %+v\nwant       %+v", i, got[i], want[i])
		}
	}
}

func TestParseMethodAnnotations(t *testing.T) {
	file := Parse("OrderController.java", controller)
	create := file.Types[0].Methods[2]

	want := []syntax.Annotation{
		{Name: "PostMapping"},
		{Name: "ResponseStatus", Arguments: "HttpStatus.CREATED"},
	}
	if !slices.Equal(create.Annotations, want) {
		t.Errorf("annotations = %+v", create.Annotations)
	}
	if !slices.Equal(create.Modifiers, []string{"public"}) {
		t.Errorf("modifiers = %v", create.Modifiers)
	}

	// The local record inside create() is still found as a type.
	found := false
	for _, typ := range file.Types {
		if typ.Name == "Local" {
			found = true
		}
	}
	if !found {
		t.Error("local record inside a method body was not found")
	}
}

func TestParseSupertypes(t *testing.T) {
	file := Parse("Types.java", `package p;
class Order<T extends Item> extends com.shop.BaseEntity implements Serializable, Comparable<Order> { }
interface OrderRepository extends JpaRepository<Order, UUID>, OrderQueries { }
record Line(String sku) implements Priced { }
sealed interface Shape permits Circle, Square { }
enum Status implements Labeled { NEW }
class Plain { }
`)

	cases := []struct {
		name       string
		extends    []string
		implements []string
	}{
		{"Order", []string{"com.shop.BaseEntity"}, []string{"Serializable", "Comparable"}},
		{"OrderRepository", []string{"JpaRepository", "OrderQueries"}, nil},
		{"Line", nil, []string{"Priced"}},
		{"Shape", nil, nil},
		{"Status", nil, []string{"Labeled"}},
		{"Plain", nil, nil},
	}
	for i, c := range cases {
		typ := file.Types[i]
		if typ.Name != c.name || !slices.Equal(typ.Extends, c.extends) || !slices.Equal(typ.Implements, c.implements) {
			t.Errorf("%s: extends %v implements %v, want %v and %v", typ.Name, typ.Extends, typ.Implements, c.extends, c.implements)
		}
	}
}

const service = `package com.shop.order;

@Service
@RequiredArgsConstructor
class OrderService {
    private final OrderRepository orderRepository;
    private final Map<String, Order> cache = new HashMap<>();
    static final int LIMIT = 10, MAX = 20;

    enum State { NEW, PAID }

    Order create(CreateOrder command) {
        Order order = OrderMapper.toEntity(command);
        if (order.isValid()) {
            validate(order);
        }
        Order saved = this.orderRepository.save(order);
        events.publishEvent(new OrderCreated(saved.id()));
        repository().find(saved.id());
        return saved;
    }

    private void validate(Order order) { }
}
`

func TestParseFields(t *testing.T) {
	file := Parse("OrderService.java", service)

	want := []syntax.Field{
		{Name: "orderRepository", Type: "OrderRepository", Modifiers: []string{"private", "final"}, Line: 6},
		{Name: "cache", Type: "Map<String, Order>", Modifiers: []string{"private", "final"}, Line: 7, Initializer: "new HashMap<>()"},
		// "LIMIT = 10, MAX = 20" declares two fields in one line; only the
		// first is recorded, the list after the comma is skipped.
		{Name: "LIMIT", Type: "int", Modifiers: []string{"static", "final"}, Line: 8, Initializer: "10"},
	}
	if !reflect.DeepEqual(file.Types[0].Fields, want) {
		t.Errorf("fields = %+v\nwant     %+v", file.Types[0].Fields, want)
	}
	// Enum constants are no fields.
	if len(file.Types[1].Fields) != 0 {
		t.Errorf("enum fields = %+v", file.Types[1].Fields)
	}
}

func TestParseCalls(t *testing.T) {
	file := Parse("OrderService.java", service)
	create := file.Types[0].Methods[0]

	want := []syntax.Call{
		{Kind: syntax.CallMethod, Receiver: "OrderMapper", Name: "toEntity", Line: 13, FirstArgument: "command"},
		{Kind: syntax.CallMethod, Receiver: "order", Name: "isValid", Line: 14},
		{Kind: syntax.CallMethod, Receiver: "", Name: "validate", Line: 15, FirstArgument: "order"},
		{Kind: syntax.CallMethod, Receiver: "orderRepository", Name: "save", Line: 17, FirstArgument: "order"},
		{Kind: syntax.CallMethod, Receiver: "events", Name: "publishEvent", Line: 18, FirstArgument: "new OrderCreated(saved.id())"},
		{Kind: syntax.CallNew, Receiver: "", Name: "OrderCreated", Line: 18, FirstArgument: "saved.id()"},
		{Kind: syntax.CallMethod, Receiver: "saved", Name: "id", Line: 18},
		{Kind: syntax.CallMethod, Receiver: "", Name: "repository", Line: 19},
		// repository().find(...): kept, but its receiver type is unknown.
		{Kind: syntax.CallMethod, Receiver: syntax.ChainedReceiver, Chain: "repository()", Name: "find", Line: 19, FirstArgument: "saved.id()"},
		{Kind: syntax.CallMethod, Receiver: "saved", Name: "id", Line: 19},
	}
	var got []syntax.Call
	for _, call := range create.Calls {
		call.Arguments = nil // checked in TestParseCallArguments
		call.Offset = 0
		got = append(got, call)
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("calls =\n%+v\nwant\n%+v", got, want)
	}
}

func TestParseCallArguments(t *testing.T) {
	file := Parse("Api.java", `package p;
class ApiTest {
    void run() {
        send("POST", BASE + "/orders/" + id, body("{a, b}"));
        empty();
        mvc.perform(post(url + path).header("k", "v"));
    }
}`)
	var got [][]string
	for _, call := range file.Types[0].Methods[0].Calls {
		got = append(got, call.Arguments)
	}
	want := [][]string{
		{`"POST"`, `BASE + "/orders/" + id`, `body("{a, b}")`},
		{`"{a, b}"`},
		nil,
		{`post(url + path).header("k", "v")`},
		{`url + path`},
		{`"k"`, `"v"`},
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("arguments =\n%q\nwant\n%q", got, want)
	}
}

const locals = `package p;
class Use {
    int run(List<Item> items, boolean flag) {
        Cart cart = repository.load();
        final Map<String, List<Item>> byKey = new HashMap<>();
        CartEvent.ItemAdded added;
        Item[] array = null;
        var order = new Order(1);
        var unknown = compute();
        for (Item item : items) { }
        int total = flag ? 1 : 2;
        total = 3;
        this.cart = cart;
        String label = switch (total) { case 1 -> "one"; default -> "many"; };
        return total;
    }
}
`

func TestParseLocals(t *testing.T) {
	file := Parse("Use.java", locals)
	var got []syntax.Field
	for _, local := range file.Types[0].Methods[0].Locals {
		local.Offset = 0 // only used to tell same-line locals apart
		got = append(got, local)
	}

	// Not recorded: plain assignments
	// (total = 3, this.cart = cart), return, case labels and arrows.
	want := []syntax.Field{
		{Name: "cart", Type: "Cart", Line: 4, Initializer: "repository.load()"},
		{Name: "byKey", Type: "Map<String, List<Item>>", Line: 5, Initializer: "new HashMap<>()"},
		{Name: "added", Type: "CartEvent.ItemAdded", Line: 6},
		{Name: "array", Type: "Item[]", Line: 7, Initializer: "null"},
		{Name: "order", Type: "Order", Line: 8, Initializer: "new Order(1)"},
		{Name: "unknown", Type: "var", Line: 9, Initializer: "compute()"}, // the call graph infers the type
		{Name: "item", Type: "Item", Line: 10, Initializer: "items", ForEach: true},
		{Name: "total", Type: "int", Line: 11, Initializer: "flag ? 1 : 2"},
		{Name: "label", Type: "String", Line: 14, Initializer: `switch (total) { case 1 -> "one"; default -> "many"; }`},
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("locals =\n%+v\nwant\n%+v", got, want)
	}
}

func TestParseMethodReferences(t *testing.T) {
	file := Parse("Desk.java", `package lib;
class Desk {
    void run(java.util.List<Hold> list) {
        list.stream().map(HoldInformation::from).forEach(holds::save);
        list.forEach(this::check);
        list.stream().map(Hold::new);
        list.stream().map(lib.util.Format::text);
        java.util.function.Function<Object, String> f = holds.repository()::name;
        Object x = cond ? a : b;
    }
}`)
	var got []string
	for _, call := range file.Types[0].Methods[0].Calls {
		got = append(got, call.Kind+" "+call.Receiver+"|"+call.Chain+"|"+call.Name)
	}
	want := []string{
		"call list||stream",
		"call ()|list.stream()|map",
		"call HoldInformation||from",
		"call ()|list.stream().map(HoldInformation::from)|forEach",
		"call holds||save",
		"call list||forEach",
		"call ||check",
		"call list||stream",
		"call ()|list.stream()|map",
		"new ||Hold",
		"call list||stream",
		"call ()|list.stream()|map",
		"call ()|lib.util.Format|text",
		"call holds||repository",
		"call ()|holds.repository()|name",
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("calls =\n%s\nwant\n%s", strings.Join(got, "\n"), strings.Join(want, "\n"))
	}
}

func TestParseEnumConstantArguments(t *testing.T) {
	file := Parse("TokenType.java", `package shop;
public enum TokenType {
    /** a comment */
    EMAIL(Duration.ofHours(24)),
    RESET(Duration.ofHours(1));

    private final Duration ttl;

    TokenType(Duration ttl) {
        this.ttl = ttl;
    }
}`)
	var names []string
	for _, m := range file.Types[0].Methods {
		names = append(names, m.Name)
	}
	if strings.Join(names, " ") != "TokenType" {
		t.Errorf("methods = %v, want only the constructor", names)
	}
}
