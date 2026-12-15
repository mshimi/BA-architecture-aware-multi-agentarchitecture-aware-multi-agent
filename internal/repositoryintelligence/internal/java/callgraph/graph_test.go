package callgraph

import (
	"fmt"
	"reflect"
	"slices"
	"strings"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/parser"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// shop is a small project: a controller, a service behind an interface,
// a static helper, and a repository that extends a library interface.
func shop() []syntax.File {
	var files []syntax.File
	sources := map[string]string{
		"web/OrderController.java": `package com.shop.web;
import com.shop.order.OrderPort;
import com.shop.order.Order;
class OrderController {
    private final OrderPort port;
    Order create(Order order) {
        Mapper.check(order);
        return port.place(order);
    }
}`,
		"web/Mapper.java": "package com.shop.web; class Mapper { static void check(Object o) { } }",
		"order/OrderPort.java": `package com.shop.order;
public interface OrderPort { Order place(Order order); }`,
		"order/OrderService.java": `package com.shop.order;
class OrderService implements OrderPort {
    private final OrderRepository repository;
    public Order place(Order order) { return repository.save(order); }
}`,
		"order/OrderRepository.java": "package com.shop.order; interface OrderRepository extends JpaRepository<Order, Long> {}",
		"order/Order.java":           "package com.shop.order; public class Order {}",
	}
	for path, source := range sources {
		files = append(files, parser.Parse(path, source))
	}
	return files
}

func TestCallGraphResolve(t *testing.T) {
	graph := New(shop())
	controller := "com.shop.web.OrderController"
	create := graph.MethodsNamed(controller, "create")[0]

	var got []MethodCall
	for _, call := range create.Calls {
		if target, found := graph.Resolve(controller, create, call); found {
			got = append(got, target)
		}
	}

	want := []MethodCall{
		// A static call on a class name.
		{Type: "com.shop.web.Mapper", Method: "check", Line: 7, Declared: true, StartLine: 1},
		// A call through a field: the field's type is the receiver.
		{Type: "com.shop.order.OrderPort", Method: "place", Line: 8, Declared: true, StartLine: 2},
	}
	if len(got) != len(want) || got[0] != want[0] || got[1] != want[1] {
		t.Errorf("calls = %+v\nwant    %+v", got, want)
	}
}

func TestCallGraphOverridersAndLibraryMethods(t *testing.T) {
	graph := New(shop())

	got := graph.Overriders("com.shop.order.OrderPort", "place")
	if len(got) != 1 || got[0] != "com.shop.order.OrderService" {
		t.Errorf("implementations of OrderPort.place = %v", got)
	}

	// repository.save(...): OrderRepository is a project type, but save
	// comes from the JpaRepository library interface.
	service := "com.shop.order.OrderService"
	place := graph.MethodsNamed(service, "place")[0]
	target, found := graph.Resolve(service, place, place.Calls[0])
	if !found || target.Declared || target.Type != "com.shop.order.OrderRepository" || target.Method != "save" {
		t.Errorf("save = %+v (found %v), want an undeclared OrderRepository.save", target, found)
	}
}

func TestCallGraphResolvesLocalVariables(t *testing.T) {
	var files []syntax.File
	for path, source := range map[string]string{
		"UseCase.java": `package p;
class UseCase {
    private final CartRepository repository;
    void add(Item item) {
        Cart cart = repository.load();
        cart.addNewItem(item);
        for (Item each : cart.items()) {
            each.price();
        }
    }
}`,
		"Cart.java":           "package p; class Cart { void addNewItem(Item item) { } java.util.List<Item> items() { return null; } }",
		"Item.java":           "package p; class Item { long price() { return 0; } }",
		"CartRepository.java": "package p; interface CartRepository { Cart load(); }",
	} {
		files = append(files, parser.Parse(path, source))
	}

	graph := New(files)
	add := graph.MethodsNamed("p.UseCase", "add")[0]

	var got []string
	for _, call := range add.Calls {
		if target, found := graph.Resolve("p.UseCase", add, call); found {
			got = append(got, target.Type+"."+target.Method)
		}
	}
	want := []string{"p.CartRepository.load", "p.Cart.addNewItem", "p.Cart.items", "p.Item.price"}
	if !slices.Equal(got, want) {
		t.Errorf("resolved = %v\nwant       %v", got, want)
	}
}

func TestCallGraphResolvesNestedTypesByTheirSimpleName(t *testing.T) {
	files := []syntax.File{parser.Parse("AddItem.java", `package com.shop;
public class AddItem {
    public sealed interface Command permits ItemCommand {
        String userId();
    }
    public record ItemCommand(String userId) implements Command {}
    public void execute(Command command) {
        command.userId();
    }
}`)}
	g := New(files)
	typ, _, _ := g.Type("com.shop.AddItem")
	execute := g.MethodsNamed("com.shop.AddItem", "execute")[0]
	target, found := g.Resolve(typ.QualifiedName, execute, execute.Calls[0])
	if !found || target.Type != "com.shop.AddItem.Command" || target.Method != "userId" {
		t.Errorf("command.userId() resolves to %+v, %v", target, found)
	}
}

func TestCallGraphInfersVarFromInitializers(t *testing.T) {
	files := []syntax.File{
		parser.Parse("Hold.java", `package lib;
public class Hold {
    public boolean isHeldBy(String patron) { return true; }
    public Hold checkout() { return this; }
}`),
		parser.Parse("HoldRepository.java", `package lib;
import org.springframework.data.repository.CrudRepository;
public interface HoldRepository extends CrudRepository<Hold, String> {}`),
		parser.Parse("Finder.java", `package lib;
import java.util.Optional;
public class Finder {
    public Optional<Hold> find(String id) { return Optional.empty(); }
}`),
		parser.Parse("Desk.java", `package lib;
public class Desk {
    private HoldRepository holds;
    private Finder finder;
    public void checkout(String id) {
        var hold = holds.findById(id).orElseThrow(() -> new IllegalArgumentException("no"));
        hold.isHeldBy("me");
        var found = finder.find(id).get();
        found.checkout();
        var again = found.checkout();
        again.isHeldBy("you");
        var unknown = compute();
        unknown.isHeldBy("x");
    }
}`),
	}
	g := New(files)
	desk := g.MethodsNamed("lib.Desk", "checkout")[0]
	var got []string
	for _, call := range desk.Calls {
		if target, found := g.Resolve("lib.Desk", desk, call); found {
			got = append(got, target.Type+"."+target.Method)
		}
	}
	want := []string{
		"lib.HoldRepository.findById", // inherited from Spring Data: not declared
		"lib.Hold.isHeldBy",           // var hold: the entity of CrudRepository<Hold, String>
		"lib.Finder.find",
		"lib.Hold.checkout", // var found: Optional<Hold> taken apart with get()
		"lib.Hold.checkout",
		"lib.Hold.isHeldBy", // var again: the return type of Hold.checkout
		"lib.Desk.compute",  // a call of the own class (not declared); var unknown stays unknown
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("resolved calls =\n%v\nwant\n%v", got, want)
	}
}

func TestCallGraphResolvesChainedCalls(t *testing.T) {
	files := []syntax.File{
		parser.Parse("Status.java", `package shop;
public enum Status {
    NEW, PAID;
    public boolean canTransitionTo(Status next) { return true; }
}`),
		parser.Parse("Order.java", `package shop;
public class Order {
    public Order(String id) {}
    public Status getStatus() { return Status.NEW; }
    public Order copy() { return this; }
}`),
		parser.Parse("Util.java", `package shop.util;
public class Util {
    public static String format(String text) { return text; }
}`),
		parser.Parse("Service.java", `package shop;
public class Service {
    public void update(Order entity, Status next) {
        entity.getStatus().canTransitionTo(next);
        entity.copy().getStatus().canTransitionTo(next);
        new Order("1").getStatus();
        shop.util.Util.format("x");
        java.util.List.of("y");
    }
}`),
	}
	g := New(files)
	update := g.MethodsNamed("shop.Service", "update")[0]
	var got []string
	for _, call := range update.Calls {
		if target, found := g.Resolve("shop.Service", update, call); found {
			got = append(got, target.Type+"."+target.Method)
		}
	}
	want := []string{
		"shop.Order.getStatus",
		"shop.Status.canTransitionTo", // entity.getStatus() returns Status
		"shop.Order.copy",
		"shop.Order.getStatus",
		"shop.Status.canTransitionTo",
		"shop.Order.getStatus",  // new Order("1")
		"shop.util.Util.format", // a class written with its package
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("resolved =\n%v\nwant\n%v", got, want)
	}
}

func TestSelectOverload(t *testing.T) {
	files := []syntax.File{
		parser.Parse("Booking.java", `package shop;
public class Booking {
    public void execute(Confirm command) {
    }
    public void execute(Reserve command) {
    }
    public void execute(Confirm command, int count) {
    }
}`),
		parser.Parse("Confirm.java", `package shop;
public record Confirm(String id) {}`),
		parser.Parse("Reserve.java", `package shop;
public record Reserve(String id) {}`),
		parser.Parse("Desk.java", `package shop;
import java.util.List;
public class Desk {
    private Booking booking;
    void run(Reserve reserve) {
        booking.execute(reserve);
        booking.execute(new Confirm("a"), 2);
        booking.execute(unknown());
        List.<Reserve>of();
    }
}`),
	}
	graph := New(files)
	run := graph.MethodsNamed("shop.Desk", "run")[0]

	var got []int
	for _, call := range run.Calls {
		if call.Name != "execute" {
			continue
		}
		target, found := graph.Resolve("shop.Desk", run, call)
		if !found {
			t.Fatalf("execute on line %d not resolved", call.Line)
		}
		got = append(got, target.StartLine)
	}
	// By type, by count, and open when the argument type is not known.
	want := []int{5, 7, 0}
	if !slices.Equal(got, want) {
		t.Errorf("start lines = %v, want %v", got, want)
	}

	for _, call := range run.Calls {
		if call.Name == "of" && call.Receiver != "List" {
			t.Errorf("List.<Reserve>of() receiver = %q, want List", call.Receiver)
		}
	}
}

func TestLongBuilderChain(t *testing.T) {
	files := []syntax.File{
		parser.Parse("Order.java", `package shop;
@Builder
public class Order {
    private String a;
    private String b;
    private String c;
    private String d;
    private String e;
    private String f;
    private String g;
}`),
		parser.Parse("Shop.java", `package shop;
public class Shop {
    Order place() {
        return Order.builder().a("1").b("2").c("3").d("4").e("5").f("6").g("7").build();
    }
}`),
	}
	graph := New(files)
	place := graph.MethodsNamed("shop.Shop", "place")[0]
	resolved := map[string]bool{}
	for _, call := range place.Calls {
		if _, found := graph.Resolve("shop.Shop", place, call); found {
			resolved[call.Name] = true
		}
	}
	for _, name := range []string{"builder", "a", "g", "build"} {
		if !resolved[name] {
			t.Errorf("%s() in a long builder chain not resolved", name)
		}
	}
}

func TestSelectOverloadByArgumentKinds(t *testing.T) {
	files := []syntax.File{
		parser.Parse("Finder.java", `package shop;
public class Finder {
    public void find(String code) {
    }
    public void find(Order order) {
    }
}`),
		parser.Parse("Order.java", `package shop;
public class Order {
    public static Order create() { return new Order(); }
}`),
		parser.Parse("Desk.java", `package shop;
public class Desk {
    private Finder finder;
    Order current() { return null; }
    void run(Object value) {
        finder.find("A-1");
        finder.find("A-" + 1);
        finder.find(current());
        finder.find(Order.create());
        finder.find((Order) value);
        finder.find(value);
    }
}`),
	}
	graph := New(files)
	run := graph.MethodsNamed("shop.Desk", "run")[0]

	var got []int
	for _, call := range run.Calls {
		if call.Name != "find" {
			continue
		}
		target, _ := graph.Resolve("shop.Desk", run, call)
		got = append(got, target.StartLine)
	}
	// String literals, a String concatenation, a project method's result,
	// a static factory, a cast; an Object stays open.
	want := []int{3, 3, 5, 5, 5, 0}
	if !slices.Equal(got, want) {
		t.Errorf("start lines = %v, want %v", got, want)
	}
}

func TestResolveInferredReceivers(t *testing.T) {
	files := []syntax.File{
		parser.Parse("Line.java", `package shop;
public record Line(String code) {
    public int total() { return 1; }
}`),
		parser.Parse("CityUseCase.java", `package shop;
public interface CityUseCase {
    record ChangeState(String id) {}
}`),
		parser.Parse("Base.java", `package shop;
public abstract class Base {
    protected Line first;
}`),
		parser.Parse("Order.java", `package shop;
import java.util.List;
import java.util.Optional;
public record Order(Line item, List<Line> lines) {
    int sum() {
        return item.total();
    }
}`),
		parser.Parse("Desk.java", `package shop;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
public class Desk extends Base implements CityUseCase {
    void change(ChangeState command, Object value, Optional<Line> maybe, List<Line> lines, Order order) {
        command.id();
        if (value instanceof Line line) {
            line.total();
        }
        switch (value) {
            case Order o -> o.sum();
            default -> {}
        }
        var kept = Objects.requireNonNull(order, "order");
        kept.sum();
        maybe.get().total();
        lines.get(0).total();
        lines.getFirst().total();
        order.lines().getLast().total();
        lines.stream().filter(l -> l.code() != null).findFirst().orElseThrow().total();
        lines.stream().filter(l -> l.code() != null).map(l -> l.total());
        ((Line) value).total();
        first.total();
    }
}`),
	}
	graph := New(files)
	change := graph.MethodsNamed("shop.Desk", "change")[0]
	var got []string
	for _, call := range change.Calls {
		if target, found := graph.Resolve("shop.Desk", change, call); found && target.Declared {
			got = append(got, fmt.Sprintf("%d:%s.%s", call.Line, target.Type[strings.LastIndex(target.Type, ".")+1:], target.Method))
		}
	}
	want := []string{
		"7:ChangeState.id", // a type nested in an interface the class implements
		"9:Line.total",     // instanceof pattern
		"12:Order.sum",     // switch pattern
		"16:Order.sum",     // Objects.requireNonNull hands back its argument
		"17:Line.total",    // Optional variable .get()
		"18:Line.total",    // List variable .get(0)
		"19:Line.total",    // .getFirst()
		"20:Order.lines",   // a record accessor ...
		"20:Line.total",    // ... and .getLast() on what it returns
		"21:Line.code",     // lambda parameter after stream()
		"21:Line.total",    // findFirst().orElseThrow() after filter
		"22:Line.code",     // lambda parameter after stream()
		"22:Line.total",    // lambda parameter after filter(...)
		"23:Line.total",    // a cast in a chain
		"24:Line.total",    // a field of the superclass
	}
	if strings.Join(got, " ") != strings.Join(want, " ") {
		t.Errorf("resolved:\n got %v\nwant %v", got, want)
	}

	sum := graph.MethodsNamed("shop.Order", "sum")[0]
	if target, _ := graph.Resolve("shop.Order", sum, sum.Calls[0]); target.Type != "shop.Line" {
		t.Errorf("item.total() in a record: %+v, want shop.Line", target)
	}
}

func TestResolveThroughVarOptional(t *testing.T) {
	files := []syntax.File{
		parser.Parse("Product.java", `package shop;
public class Product {
    public int version() { return 1; }
}`),
		parser.Parse("Products.java", `package shop;
import java.util.Optional;
public interface Products {
    Optional<Product> find(String id);
}`),
		parser.Parse("Desk.java", `package shop;
public class Desk {
    private Products products;
    void run(String id) {
        var found = products.find(id);
        var product = found.get();
        product.version();
        found.orElseThrow().version();
    }
}`),
	}
	graph := New(files)
	run := graph.MethodsNamed("shop.Desk", "run")[0]
	resolved := 0
	for _, call := range run.Calls {
		if target, found := graph.Resolve("shop.Desk", run, call); found && target.Method == "version" {
			resolved++
		}
	}
	if resolved != 2 {
		t.Errorf("version() resolved %d times, want 2", resolved)
	}
}
