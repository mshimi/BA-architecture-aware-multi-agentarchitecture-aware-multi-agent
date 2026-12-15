package callgraph

import (
	"reflect"
	"strings"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/parser"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

func TestImplicitMembers(t *testing.T) {
	file := parser.Parse("Shop.java", `package shop;
import lombok.*;

public record Line(String sku, int qty) implements Item {
    public int qty() { return qty; }
}

@Data
@Builder
public class Order {
    private String id;
    private boolean paid;
    @Getter(AccessLevel.NONE) private Status status;
}

public class Customer {
    @Getter private String email;
    private String hidden;
}`)

	implicit := map[string][]string{}
	for _, typ := range file.Types {
		for _, m := range typ.Methods {
			if m.Implicit {
				implicit[typ.Name] = append(implicit[typ.Name], m.Name+":"+m.ReturnType)
			}
		}
	}
	want := map[string][]string{
		"Line":         {"sku:String"}, // qty() is written in the source
		"Order":        {"getId:String", "setId:void", "isPaid:boolean", "setPaid:void", "setStatus:void", "builder:OrderBuilder"},
		"OrderBuilder": {"id:OrderBuilder", "paid:OrderBuilder", "status:OrderBuilder", "build:Order"},
		"Customer":     {"getEmail:String"},
	}
	if !reflect.DeepEqual(implicit, want) {
		t.Errorf("implicit members =\n%v\nwant\n%v", implicit, want)
	}

	var builder syntax.Type
	for _, typ := range file.Types {
		if typ.Name == "OrderBuilder" {
			builder = typ
		}
	}
	if builder.QualifiedName != "shop.Order.OrderBuilder" || !builder.Implicit || builder.Outer != "shop.Order" {
		t.Errorf("builder type = %+v", builder)
	}
	if line := file.Types[0]; !reflect.DeepEqual(line.Components, []syntax.Field{{Name: "sku", Type: "String"}, {Name: "qty", Type: "int"}}) {
		t.Errorf("record components = %+v", line.Components)
	}
}

func TestBuilderChainResolves(t *testing.T) {
	files := []syntax.File{
		parser.Parse("Order.java", `package shop;
@lombok.Builder
@lombok.Getter
public class Order {
    private Status status;
}`),
		parser.Parse("Status.java", `package shop;
public enum Status { NEW; public boolean isFinal() { return false; } }`),
		parser.Parse("Shop.java", `package shop;
public class Shop {
    void run() {
        Order order = Order.builder().status(Status.NEW).build();
        order.getStatus().isFinal();
    }
}`),
	}
	g := New(files)
	run := g.MethodsNamed("shop.Shop", "run")[0]
	var got []string
	for _, call := range run.Calls {
		if target, found := g.Resolve("shop.Shop", run, call); found {
			got = append(got, target.Type+"."+target.Method)
		}
	}
	want := []string{
		"shop.Order.builder",
		"shop.Order.OrderBuilder.status",
		"shop.Order.OrderBuilder.build",
		"shop.Order.getStatus", // a Lombok getter
		"shop.Status.isFinal",  // the chain goes on through it
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("resolved =\n%v\nwant\n%v", got, want)
	}
}

func TestRecordComponentsWithComments(t *testing.T) {
	file := parser.Parse("Statement.java", `package shop;
public record Statement(
        /** What is spendable right now, it is the same. */
        List<Money> balances,

        // spending stops while it is frozen
        boolean blocked) {
}`)
	var names []string
	for _, c := range file.Types[0].Components {
		names = append(names, c.Name)
	}
	if strings.Join(names, " ") != "balances blocked" {
		t.Errorf("components = %v, want [balances blocked]", names)
	}
}

func TestRecordComponentsWithAnnotationStrings(t *testing.T) {
	file := parser.Parse("Bracket.java", `package shop;
public record Bracket(
        @Positive(message = "a bracket must start at pax >= 1") int paxFrom,
        @Positive(message = "a bracket's upper pax, if any") Integer paxTo,
        @Pattern(regexp = "^\d+(\.\d+)?$", message = "a decimal, like 1.5") String basePrice) {
}`)
	var got []string
	for _, c := range file.Types[0].Components {
		got = append(got, c.Type+" "+c.Name)
	}
	if strings.Join(got, ", ") != "int paxFrom, Integer paxTo, String basePrice" {
		t.Errorf("components = %v", got)
	}
}

func TestLombokWithersAndBuilderOptions(t *testing.T) {
	file := parser.Parse("Content.java", `package shop;
@Builder(builderMethodName = "hiddenBuilder", access = AccessLevel.PACKAGE, toBuilder = true)
@With(AccessLevel.PACKAGE)
public class Content {
    private String title;
}`)
	var got []string
	for _, m := range file.Types[0].Methods {
		got = append(got, m.Name)
	}
	if strings.Join(got, " ") != "withTitle hiddenBuilder toBuilder" {
		t.Errorf("methods = %v, want [withTitle hiddenBuilder toBuilder]", got)
	}
}
