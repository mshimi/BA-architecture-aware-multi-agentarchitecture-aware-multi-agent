package taskcontext

import (
	"multi_agent/internal/repositoryintelligence"
)

// Budget limits a TaskContext (research plan §49).
type Budget struct {
	MaxTokens  int // estimated size of the rendered text
	MaxModules int
	MaxTypes   int
	MaxTests   int
}

// DefaultBudget keeps a context near the size of one or two read_file calls.
var DefaultBudget = Budget{MaxTokens: 2000, MaxModules: 6, MaxTypes: 8, MaxTests: 10}

// maxMethodsPerType is how many methods of a type the context lists; the
// methods the task names come first.
const maxMethodsPerType = 12

// Request is what the context is built for.
type Request struct {
	Task string // the task text: the user's task, or a planned goal with its facts
	Role string // who gets the context, e.g. "coder"
}

// TaskContext is the prepared context of one task.
type TaskContext struct {
	Mode       repositoryintelligence.ContextMode
	SnapshotID string // the analyzed state of the repository
	Role       string

	Types      []Type
	Modules    []Module
	Violations []repositoryintelligence.Violation
	Tests      []Test

	Dropped int // items the budget left out
	Tokens  int // estimated size of Render()
}

// Type is a type the task is about.
type Type struct {
	Name        string // qualified
	Module      string
	File        string
	Why         string // why it is in the context, e.g. "named in the task"
	Methods     []repositoryintelligence.Method
	MoreMethods int // methods not listed

	rank int // 1 named, 2 found by a named method or endpoint, 3 found by a keyword
}

// Test is a test that reaches the code of the task.
type Test struct {
	repositoryintelligence.Test
	Reaches string // the method or endpoint of the task it reaches, e.g. "com.shop.OrderService.place"
}

// Module is a module around the task.
type Module struct {
	Name        string
	BasePackage string
	Why         string   // e.g. "holds CirculationDesk", or "used by borrow"
	Uses        []string // the modules it uses, with how, e.g. "catalog (event_listener)"
	UsedBy      []string
	Exposes     []string // the types other modules may use (named interfaces)

	neighbor bool // around a module of the task, not one of the task's own
}
