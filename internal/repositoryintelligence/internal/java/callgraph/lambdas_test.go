package callgraph

import (
	"reflect"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/parser"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

func TestCallGraphResolvesLambdaParameters(t *testing.T) {
	files := []syntax.File{
		parser.Parse("Order.java", `package shop;
public class Order {
    public long total() { return 0; }
    public Line first() { return null; }
}`),
		parser.Parse("Line.java", `package shop;
public class Line { public String sku() { return ""; } }`),
		parser.Parse("OrderRepository.java", `package shop;
import org.springframework.data.jpa.repository.JpaRepository;
public interface OrderRepository extends JpaRepository<Order, Long> {}`),
		parser.Parse("Shop.java", `package shop;
import java.util.*;
public class Shop {
    private OrderRepository orders;
    private Map<String, Order> byId;
    List<Order> open() { return null; }
    void run(List<Order> list, Optional<Line> line) {
        list.stream().map(o -> o.total());
        list.forEach(order -> order.first());
        line.ifPresent(l -> l.sku());
        orders.findById(1L).ifPresent(found -> found.total());
        orders.findAll().forEach(each -> each.first());
        open().forEach(x -> x.total());
        byId.forEach((key, value) -> value.total());
        list.stream().map(o -> o.first()).filter(unknown -> unknown.sku() != null);
        Runnable r = () -> this.open();
    }
}`),
	}
	g := New(files)
	run := g.MethodsNamed("shop.Shop", "run")[0]
	var got []string
	for _, call := range run.Calls {
		if target, found := g.Resolve("shop.Shop", run, call); found && target.Declared {
			got = append(got, target.Type+"."+target.Method)
		}
	}
	want := []string{
		"shop.Order.total", // o in list.stream().map(o -> ...)
		"shop.Order.first", // order in List<Order>.forEach
		"shop.Line.sku",    // l in Optional<Line>.ifPresent
		"shop.Order.total", // found: findById gives Optional<Order>
		"shop.Order.first", // each: findAll gives List<Order>
		"shop.Shop.open",
		"shop.Order.total", // x: the return type List<Order>
		"shop.Order.total", // value in Map<String, Order>.forEach
		"shop.Order.first",
		"shop.Line.sku", // unknown: after map(o -> o.first()) an element is a Line
		"shop.Shop.open",
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("resolved =\n%v\nwant\n%v", got, want)
	}
}

func TestCallGraphUnwrapsWrappers(t *testing.T) {
	files := []syntax.File{
		parser.Parse("Client.java", `package shop;
import org.springframework.http.ResponseEntity;
import java.util.concurrent.CompletableFuture;
public class Client {
    public ResponseEntity<Order> fetch() { return null; }
    public CompletableFuture<Order> later() { return null; }
}`),
		parser.Parse("Order.java", `package shop;
public class Order { public long total() { return 0; } }`),
		parser.Parse("Shop.java", `package shop;
public class Shop {
    private Client client;
    void run() {
        var order = client.fetch().getBody();
        order.total();
        client.later().join().total();
    }
}`),
	}
	g := New(files)
	run := g.MethodsNamed("shop.Shop", "run")[0]
	var got []string
	for _, call := range run.Calls {
		if target, found := g.Resolve("shop.Shop", run, call); found && target.Declared {
			got = append(got, target.Type+"."+target.Method)
		}
	}
	want := []string{"shop.Client.fetch", "shop.Order.total", "shop.Client.later", "shop.Order.total"}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("resolved = %v, want %v", got, want)
	}
}

func TestLambdaPassedToProjectMethod(t *testing.T) {
	files := []syntax.File{
		parser.Parse("Ticket.java", `package shop;
public class Ticket {
    public void close() { }
}`),
		parser.Parse("TicketChange.java", `package shop;
public interface TicketChange {
    void apply(Ticket ticket, String reason);
}`),
		parser.Parse("Tickets.java", `package shop;
import java.util.function.Consumer;
import java.util.function.BiFunction;
public class Tickets {
    public void edit(String id, Consumer<? super Ticket> change) { }
    public void merge(BiFunction<Ticket, Ticket, Ticket> merger) { }
    public void change(String id, TicketChange change) { }
}`),
		parser.Parse("Desk.java", `package shop;
public class Desk {
    private Tickets tickets;
    void run() {
        tickets.edit("1", ticket -> ticket.close());
        tickets.merge((a, b) -> { b.close(); return a; });
        tickets.change("1", (t, reason) -> t.close());
    }
}`),
	}
	graph := New(files)
	run := graph.MethodsNamed("shop.Desk", "run")[0]
	closes := 0
	for _, call := range run.Calls {
		if target, found := graph.Resolve("shop.Desk", run, call); found && target.Type == "shop.Ticket" && target.Method == "close" {
			closes++
		}
	}
	if closes != 3 {
		t.Errorf("close() resolved %d times, want 3 (Consumer, BiFunction, project interface)", closes)
	}
}

func TestLambdaAfterMap(t *testing.T) {
	files := []syntax.File{
		parser.Parse("Customer.java", `package shop;
public class Customer {
    public String name() { return ""; }
}`),
		parser.Parse("Order.java", `package shop;
public class Order {
    public Customer customer() { return null; }
}`),
		parser.Parse("Desk.java", `package shop;
import java.util.List;
public class Desk {
    void run(List<Order> orders) {
        orders.stream().map(Order::customer).forEach(c -> c.name());
        orders.stream().map(o -> o.customer()).filter(c -> c.name() != null).findFirst().orElseThrow().name();
    }
}`),
	}
	graph := New(files)
	run := graph.MethodsNamed("shop.Desk", "run")[0]
	names := 0
	for _, call := range run.Calls {
		if target, found := graph.Resolve("shop.Desk", run, call); found && target.Type == "shop.Customer" && target.Method == "name" {
			names++
		}
	}
	if names != 3 {
		t.Errorf("name() resolved %d times, want 3", names)
	}
}

func TestLambdaOfGenericProjectType(t *testing.T) {
	files := []syntax.File{
		parser.Parse("Result.java", `package shop;
import java.util.function.Function;
public sealed interface Result<S, F extends Problem> {
    <R> R fold(Function<? super S, ? extends R> onSuccess, Function<? super F, ? extends R> onFailure);
}`),
		parser.Parse("Problem.java", `package shop;
public class Problem { public String message() { return ""; } }`),
		parser.Parse("Session.java", `package shop;
public class Session { public String id() { return ""; } }`),
		parser.Parse("Payments.java", `package shop;
public interface Payments {
    Result<Session, Problem> open();
}`),
		parser.Parse("Desk.java", `package shop;
public class Desk {
    private Payments payments;
    String run() {
        return payments.open().fold(session -> session.id(), failure -> failure.message());
    }
}`),
	}
	graph := New(files)
	if got := graph.types["shop.Result"].typ.TypeParameters; !reflect.DeepEqual(got, []string{"S", "F"}) {
		t.Fatalf("type parameters = %v, want [S F]", got)
	}
	run := graph.MethodsNamed("shop.Desk", "run")[0]
	var got []string
	for _, call := range run.Calls {
		if target, found := graph.Resolve("shop.Desk", run, call); found && target.Declared {
			got = append(got, target.Type+"."+target.Method)
		}
	}
	want := []string{"shop.Payments.open", "shop.Result.fold", "shop.Session.id", "shop.Problem.message"}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("resolved = %v, want %v", got, want)
	}
}

func TestLambdaAfterTwoMapsWithTheSameName(t *testing.T) {
	files := []syntax.File{
		parser.Parse("Customer.java", `package shop;
public class Customer { public String name() { return ""; } }`),
		parser.Parse("Order.java", `package shop;
public class Order { public Customer customer() { return null; } }`),
		parser.Parse("Desk.java", `package shop;
import java.util.List;
public class Desk {
    void run(List<Order> orders) {
        orders.stream().map(x -> x.customer()).map(x -> x.name());
    }
}`),
	}
	graph := New(files)
	run := graph.MethodsNamed("shop.Desk", "run")[0]
	var got []string
	for _, call := range run.Calls {
		if target, found := graph.Resolve("shop.Desk", run, call); found && target.Declared {
			got = append(got, target.Type+"."+target.Method)
		}
	}
	want := []string{"shop.Order.customer", "shop.Customer.name"}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("resolved = %v, want %v", got, want)
	}
}
