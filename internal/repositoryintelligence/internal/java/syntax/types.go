package syntax

// File is what the reader found in one .java file.
type File struct {
	Path               string
	Package            string       // e.g. "com.shop.order"; empty for the default package
	PackageAnnotations []Annotation // annotations on the package line, used in package-info.java
	Imports            []Import
	Types              []Type // in order of appearance, nested types included

	// Names are the type names used in the code, outside package and import
	// lines: "List", "Order.Line", "com.erp.crm.enums.DealStage.WON".
	// Each name appears once, with the line of its first use.
	Names []NameUse
}

// NameUse is a name written in the code that probably refers to a type,
// because one of its parts starts with a capital letter.
type NameUse struct {
	Name string
	Line int
}

// Import is one import statement.
type Import struct {
	Name     string // as written, e.g. "java.util.List" or "com.shop.payment.*"
	Static   bool   // import static ...
	Wildcard bool   // ends with .*
	Line     int
}

// Annotation is one annotation, e.g. @ApplicationModule(type = Type.OPEN).
type Annotation struct {
	Name      string // as written, without "@": "ApplicationModule" or "org.x.ApplicationModule"
	Arguments string // raw text between the parentheses, e.g. `type = Type.OPEN`; empty if none
}

// Type is a class, interface, enum, record or annotation declaration.
type Type struct {
	Name          string   // simple name, e.g. "Inner"
	QualifiedName string   // e.g. "com.shop.order.OrderService.Inner"
	Kind          string   // "class", "interface", "enum", "record", "annotation"
	Modifiers     []string // e.g. "public", "static", "final"
	Annotations   []Annotation
	Outer         string   // qualified name of the enclosing type; empty for top-level types
	Extends       []string // supertypes after "extends", as written without type arguments: "BaseEntity"

	// SupertypeArguments are the type arguments written on a supertype:
	// "CrudRepository" -> [Hold Hold.HoldId] for extends CrudRepository<Hold, Hold.HoldId>.
	SupertypeArguments map[string][]string `json:",omitempty"`
	Implements         []string            // interfaces after "implements", as written: "Serializable"
	StartLine          int                 // first line, including annotations and modifiers
	EndLine            int                 // line of the closing brace
	Methods            []Method            // methods and constructors declared directly in this type
	Fields             []Field             // fields declared directly in this type

	// Components are the components of a record: record Order(String id).
	Components []Field `json:",omitempty"`

	// TypeParameters are the names of the type parameters:
	// interface Result<S, F extends Problem> has [S F].
	TypeParameters []string `json:",omitempty"`

	// Implicit is true for a type the source does not show, written by
	// Lombok: the builder class of @Builder.
	Implicit bool `json:",omitempty"`
}

// Field is a field declared in a type: "private final OrderService orderService;".
type Field struct {
	Name        string   // "orderService"
	Type        string   // as written, e.g. "OrderService" or "Map<String, Order>"
	Modifiers   []string `json:",omitempty"` // e.g. "private", "final"; empty for local variables
	Line        int
	Annotations []Annotation // e.g. @Mock on a test field; empty for local variables

	// Initializer is the raw text after "=", e.g. "\"/api/admin\"" for
	// static final String BASE = "/api/admin"; empty when there is none.
	Initializer string

	// LambdaOf, LambdaIndex and LambdaArgument describe the parameter of a
	// lambda (Type "lambda"): the method the lambda is passed to
	// ("forEach"), the place of the parameter in the lambda, and the place
	// of the lambda among the arguments of that call. Initializer then
	// holds the receiver of that call ("orders.stream()").
	LambdaOf       string `json:",omitempty"`
	LambdaIndex    int    `json:",omitempty"`
	LambdaArgument int    `json:",omitempty"`

	// OuterOf and OuterReceiver name the call around the call that takes
	// the lambda: in orders.stream().sorted(Comparator.comparing(o -> ...)),
	// "sorted" on "orders.stream()". The elements there are the lambda's.
	OuterOf       string `json:",omitempty"`
	OuterReceiver string `json:",omitempty"`

	// ForEach is true for the variable of "for (Item item : items)": it
	// holds one element of Initializer ("items").
	ForEach bool `json:",omitempty"`

	// Offset is where a local variable is declared in the source; it tells
	// apart two lambda parameters with the same name on one line.
	Offset int `json:"-"`
}

// Call is a method call or object creation written inside a method body.
type Call struct {
	Kind     string // CallMethod or CallNew
	Receiver string // "orderService" in orderService.create(); "" for the own class; "this"; ChainedReceiver

	// Arguments are the arguments as written; an argument longer than
	// maxArgumentLength is "". FirstArgument is Arguments[0].
	Arguments []string `json:",omitempty"`

	// Chain is the receiver as written when Receiver is ChainedReceiver:
	// "entity.getStatus()" in entity.getStatus().canTransitionTo(s), or a
	// class with its package in com.shop.Util.format(x).
	Chain string `json:",omitempty"`
	Name  string // the called method ("create"), or the created class for CallNew ("OrderCreatedEvent")

	// ElementsOf is set for a method reference passed to a stream or list
	// step: in rides.stream().map(this::status) it is "rides.stream()", and
	// status takes one of its elements.
	ElementsOf string `json:",omitempty"`

	// Offset is where the call is written in the source; see Field.Offset.
	Offset int `json:"-"`
	Line   int

	// FirstArgument is the raw text of the first argument, e.g. "\"/api/cart\""
	// or "BASE + \"/\" + id". Empty when there is no argument.
	FirstArgument string
}

// ChainedReceiver is the receiver of a call on the result of another call
// or expression: a().b(), get().uri("/x"). Its type is unknown without
// type inference, so such calls are not resolved, but their name and first
// argument are kept (e.g. the URL of a test request).
const ChainedReceiver = "()"

// Kinds of calls.
const (
	CallMethod = "call" // name(...), x.name(...), this.name(...)
	CallNew    = "new"  // new Name(...)
)

// Method is a method or constructor declared directly in a type.
type Method struct {
	Name        string
	Kind        string // "method" or "constructor"
	Modifiers   []string
	Annotations []Annotation
	ReturnType  string // as written, e.g. "ResponseEntity<OrderDto>"; empty for constructors
	Parameters  string // raw text between the parentheses, e.g. "@PathVariable UUID id"
	StartLine   int    // first line, including annotations and modifiers
	EndLine     int    // line of the closing brace, or of the ";" for methods without body
	Calls       []Call // calls written in the body, in source order

	// Locals are the local variables declared in the body with a visible
	// type: "Cart cart = ...", "for (Item item : items)", "var x = new Foo()".
	// Scopes are not tracked: a name declared twice appears twice.
	Locals []Field

	// Implicit is true for a method the source does not show: a record
	// accessor, a Lombok getter, setter or builder method.
	Implicit bool `json:",omitempty"`

	// TypeParameters are the names of the method's own type parameters:
	// <T> T requireData(T data) has [T].
	TypeParameters []string `json:",omitempty"`

	// ParsedParams are the parameters, read once from Parameters; see Params.
	ParsedParams []Param `json:"-"`
}
