package callgraph

import (
	"fmt"
	"strings"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/parser"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// resolvedTargets returns "line:Type.method" for every resolved call of a
// method, with simple type names.
func resolvedTargets(graph *CallGraph, typeName, methodName string) []string {
	method := graph.MethodsNamed(typeName, methodName)[0]
	var got []string
	for _, call := range method.Calls {
		if target, found := graph.Resolve(typeName, method, call); found && target.Declared {
			got = append(got, fmt.Sprintf("%d:%s.%s", call.Line, target.Type[strings.LastIndex(target.Type, ".")+1:], target.Method))
		}
	}
	return got
}

func TestInferenceThroughGenericsAndLibraries(t *testing.T) {
	files := []syntax.File{
		parser.Parse("Line.java", `package shop;
public record Line(String code) {
    public int total() { return 1; }
}`),
		parser.Parse("Status.java", `package shop;
public enum Status {
    OPEN, CLOSED;
    public String label() { return ""; }
}`),
		parser.Parse("Builder.java", `package shop;
public abstract class Builder<T extends Builder<T>> {
    public T note(String note) { return null; }
}`),
		parser.Parse("TripBuilder.java", `package shop;
public class TripBuilder extends Builder<TripBuilder> {
    public Trip build() { return null; }
}`),
		parser.Parse("Trip.java", `package shop;
public class Trip { public void start() { } }`),
		parser.Parse("Parser.java", `package shop;
public class Parser {
    public static <T> T require(T data) { return data; }
    public <T> T read(String json, Class<T> type) { return null; }
    public <T> long count(java.util.List<T> items, java.util.function.Predicate<T> filter) { return 0; }
}`),
		parser.Parse("Desk.java", `package shop;
import java.util.*;
import java.util.stream.*;
public class Desk {
    private Parser parser;
    private Line first;
    void run(Map<String, Line> byCode, List<Line> lines, Line given, Object value) {
        byCode.get("a").total();
        byCode.values().forEach(l -> l.code());
        var copy = new ArrayList<Line>();
        copy.getFirst().total();
        var same = first;
        same.total();
        var cast = (Line) value;
        cast.total();
        Parser.require(given).total();
        parser.read("{}", Line.class).total();
        new TripBuilder().note("x").build().start();
        Arrays.stream(Status.values()).map(s -> s.label());
        Optional.ofNullable(given).map(l -> l.total());
        lines.stream().sorted(Comparator.comparing(l -> l.code()));
        lines.stream().collect(Collectors.toMap(l -> l.code(), l -> l));
        lines.stream().map(l -> l.code().length());
        parser.count(lines, l -> l.total() > 0);
        lines.stream().<Integer>map(l -> l.total());
    }
}`),
	}
	got := resolvedTargets(New(files), "shop.Desk", "run")
	want := []string{
		"8:Line.total",         // Map.get gives the value type
		"9:Line.code",          // Map.values() holds the values
		"11:Line.total",        // var copy = new ArrayList<Line>() keeps <Line>
		"13:Line.total",        // var same = first: a field
		"15:Line.total",        // var cast = (Line) value
		"16:Parser.require",    //
		"16:Line.total",        // <T> T require(T data): T is the argument's type
		"17:Parser.read",       //
		"17:Line.total",        // <T> T read(String, Class<T>): T is Line
		"18:Builder.note",      // a method of the generic superclass ...
		"18:TripBuilder.build", // ... returns T = TripBuilder
		"18:Trip.start",        //
		"19:Status.label",      // Arrays.stream(Status.values())
		"20:Line.total",        // Optional.ofNullable(given)
		"21:Line.code",         // Comparator.comparing inside sorted
		"22:Line.code",         // Collectors.toMap inside collect
		"23:Line.code",         // map with a longer body
		"24:Parser.count",      //
		"24:Line.total",        // T of count from the List<T> argument
		"25:Line.total",        // x.<Integer>map(l -> ...)
	}
	if strings.Join(got, " ") != strings.Join(want, " ") {
		t.Errorf("resolved:\n got %v\nwant %v", got, want)
	}
}

func TestReturnTypeOfTheChosenOverload(t *testing.T) {
	files := []syntax.File{
		parser.Parse("Reserved.java", `package shop;
public class Reserved { public String code() { return ""; } }`),
		parser.Parse("Cancelled.java", `package shop;
public class Cancelled { public String reason() { return ""; } }`),
		parser.Parse("Handler.java", `package shop;
public class Handler {
    public Reserved execute(String id) { return null; }
    public Cancelled execute(String id, int count) { return null; }
}`),
		parser.Parse("Desk.java", `package shop;
public class Desk {
    private Handler handler;
    void run() {
        handler.execute("a", 1).reason();
    }
}`),
	}
	got := resolvedTargets(New(files), "shop.Desk", "run")
	if strings.Join(got, " ") != "5:Handler.execute 5:Cancelled.reason" {
		t.Errorf("resolved %v, want execute(String, int) returning Cancelled", got)
	}
}
