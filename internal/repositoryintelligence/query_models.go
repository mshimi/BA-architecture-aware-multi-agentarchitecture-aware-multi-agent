package repositoryintelligence

import (
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// --- Request ---

// Filter makes a query answer smaller. Every field is optional; the zero
// value means "no limit". The fields work together: an item must pass all
// of them.
type Filter struct {
	// Scope keeps only what lies in one part of the project.
	Scope Scope

	// Kinds keeps only items of these kinds. What a kind is depends on the
	// question, see Query. Empty keeps all kinds.
	Kinds []string

	// Depth keeps only items up to this level away. 0 means no limit.
	Depth int

	// Limit is the highest number of items in the answer. 0 means no limit.
	Limit int

	// Detail says how much of each item to show. Empty means DetailFull.
	Detail Detail

	// MaxTokens is the highest size of the answer, in tokens of an LLM
	// prompt (estimated as 4 characters per token of JSON). Items at the
	// end are dropped until the answer fits. 0 means no limit.
	MaxTokens int
}

// Scope is a part of the project. Set fields must all match.
type Scope struct {
	Module  string // a module name, e.g. "order"
	Package string // a package and its subpackages, e.g. "com.shop.order"
	Type    string // a type, simple or qualified name, e.g. "OrderService"
	File    string // a file or folder, e.g. "OrderService.java" or "src/main/java/com/shop"
}

// Detail says how much of each item a query shows.
type Detail string

const (
	// DetailNames shows only what identifies an item: names and levels.
	DetailNames Detail = "names"

	// DetailSignatures adds what an item looks like from the outside:
	// parameters, return types, endpoints, dependencies.
	DetailSignatures Detail = "signatures"

	// DetailFull adds where an item is: files and lines.
	DetailFull Detail = "full"
)

// --- Response ---
//
// Fields left out by the Detail stay empty and are omitted from JSON.

// Result is the answer to a query that returns a list.
type Result[T any] struct {
	Items []T

	// Total is the number of items that passed Scope, Kinds and Depth,
	// before Limit and MaxTokens cut the list.
	Total int

	// Truncated is true when Limit or MaxTokens dropped items.
	Truncated bool
}

// Module is an application module.
type Module struct {
	Name         string   `json:",omitempty"`
	BasePackage  string   `json:",omitempty"`
	Open         bool     `json:",omitempty"` // exposes everything; left out of the cycle detection
	Dependencies []string `json:",omitempty"` // names of the modules it uses

	// DependencyKinds says how each used module is used, e.g.
	// "payment": ["event_listener", "uses_component"]. Kinds depend on the
	// technology; Spring Modulith has uses_component, event_listener,
	// entity and default.
	DependencyKinds map[string][]string `json:",omitempty"`
	ExposedTypes    []string            `json:",omitempty"` // types other modules may use
}

// Violation is a broken architecture rule.
type Violation struct {
	Kind    string `json:",omitempty"`
	Source  string `json:",omitempty"` // the module that breaks the rule
	Target  string `json:",omitempty"` // the module that is used
	Message string `json:",omitempty"`
}

// Method is a method of the production code.
type Method struct {
	Type       string `json:",omitempty"`
	Name       string `json:",omitempty"`
	Kind       string `json:",omitempty"`
	Parameters string `json:",omitempty"`
	ReturnType string `json:",omitempty"`
	File       string `json:",omitempty"`
	StartLine  int    `json:",omitempty"`
	EndLine    int    `json:",omitempty"`
}

// Endpoint is an HTTP endpoint and its handler method.
type Endpoint struct {
	HTTPMethod string `json:",omitempty"`
	Path       string `json:",omitempty"`
	Type       string `json:",omitempty"`
	Handler    string `json:",omitempty"`
	Parameters string `json:",omitempty"`
	ReturnType string `json:",omitempty"`
	File       string `json:",omitempty"`
	StartLine  int    `json:",omitempty"`
	EndLine    int    `json:",omitempty"`
}

// TraceResult is the answer to Trace.
type TraceResult struct {
	Start   Step
	Callers []Step `json:",omitempty"`
	Callees []Step `json:",omitempty"`

	// Total is the number of steps that passed Scope and Kinds, before
	// Limit and MaxTokens dropped levels.
	Total     int
	Truncated bool
}

// Step is one method (or event) in a trace.
type Step struct {
	Level     int    `json:",omitempty"`
	Kind      string `json:",omitempty"`
	Type      string `json:",omitempty"`
	Name      string `json:",omitempty"`
	Through   string `json:",omitempty"`
	Endpoint  string `json:",omitempty"`
	CallLine  int    `json:",omitempty"`
	File      string `json:",omitempty"`
	StartLine int    `json:",omitempty"`
	EndLine   int    `json:",omitempty"`
}

// Test is a test that reaches a method.
type Test struct {
	Class     string `json:",omitempty"`
	Method    string `json:",omitempty"`
	Level     int    `json:",omitempty"`
	Via       string `json:",omitempty"` // "call" or "endpoint"
	Endpoint  string `json:",omitempty"`
	File      string `json:",omitempty"`
	StartLine int    `json:",omitempty"`
	EndLine   int    `json:",omitempty"`
}

// MaxTestLevel is how many calls deep the Repository Intelligence follows a
// test: a test further away from a method is not found by Tests.
const MaxTestLevel = model.MaxTestLevel
