// Package intelligence offers the Repository Intelligence's Query API as
// tools: ri_modules, ri_violations, ri_methods, ri_endpoints, ri_trace and
// ri_tests.
package intelligence

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"strings"

	ri "multi_agent/internal/repositoryintelligence"
	"multi_agent/internal/tools"
)

// defaultMaxTokens is the size an answer of the Repository Intelligence
// tools gets unless the model asks for another: large enough for a trace
// of a use case, small enough to keep the prompt short.
const defaultMaxTokens = 4000

// maxMaxTokens is the largest answer a model may ask for, about 20 KB: a
// single answer must fit into one step's results (tools.StepMaxBytes).
const maxMaxTokens = 5000

// testsDepth is how far ri_tests looks when the caller gives no depth:
// tests that call the code, or reach it through one or two classes between.
// Further away are mostly tests of other features that happen to pass
// through (cart and checkout tests for a media use case), which only fill
// the conversation.
const testsDepth = 3

// depthText describes the depth argument of a question.
func depthText(byDefault int) string {
	if byDefault == 0 {
		return "Only tests up to this level away. Default: all."
	}
	return fmt.Sprintf("Only tests up to this level away. Default %d; give a larger depth for tests further away.", byDefault)
}

// riQuestion is one question of the Repository Intelligence's Query API,
// offered as a tool.
type riQuestion struct {
	name           string
	description    string
	kinds          string                  // what "kinds" means for this question
	extra          map[string]tools.Schema // arguments besides the filter
	required       []string
	depth          bool             // the question takes a depth
	depthByDefault int              // the depth when the caller gives none; 0: all levels
	capability     tools.Capability // empty: CapabilityRepositoryIntelligence
	ask            func(ctx context.Context, repo ri.RepositoryIntelligence, input riInput, filter ri.Filter) (any, error)
}

// riInput holds every argument of the Repository Intelligence tools; each
// tool's schema says which ones it takes.
type riInput struct {
	Target    string   `json:"target"`
	Callers   int      `json:"callers"`
	Callees   int      `json:"callees"`
	Scope     riScope  `json:"scope"`
	Kinds     []string `json:"kinds"`
	Depth     int      `json:"depth"`
	Limit     int      `json:"limit"`
	Detail    string   `json:"detail"`
	MaxTokens int      `json:"max_tokens"`
}

type riScope struct {
	Module  string `json:"module"`
	Package string `json:"package"`
	Type    string `json:"type"`
	File    string `json:"file"`
}

var riQuestions = []riQuestion{
	{
		name: "ri_modules",
		description: "Lists the application modules: base package, the modules each one uses and how " +
			"(uses_component, event_listener, entity, default), and the types other modules may use. " +
			"Ask it before a change that crosses modules: it says which types of a module the others may use.",
		ask: func(ctx context.Context, repo ri.RepositoryIntelligence, _ riInput, filter ri.Filter) (any, error) {
			return repo.Modules(ctx, filter)
		},
	},
	{
		name: "ri_violations",
		description: "Lists the broken architecture rules between modules: cycles, uses of types a module does not expose, dependencies that are not allowed. " +
			"Ask it to know which rules are broken before a change, and whether a change broke one.",
		kinds:      "the rules, e.g. \"cycle\", \"internal_access\", \"not_allowed\"",
		capability: tools.CapabilityArchitecture,
		ask: func(ctx context.Context, repo ri.RepositoryIntelligence, _ riInput, filter ri.Filter) (any, error) {
			return repo.Violations(ctx, filter)
		},
	},
	{
		name:        "ri_methods",
		description: "Lists the methods of the production code with their signature and, with detail \"full\", file and lines. Use a scope to find methods of a type, package, module or file.",
		kinds:       "\"method\" or \"constructor\"",
		ask: func(ctx context.Context, repo ri.RepositoryIntelligence, _ riInput, filter ri.Filter) (any, error) {
			return repo.Methods(ctx, filter)
		},
	},
	{
		name:        "ri_endpoints",
		description: "Lists the HTTP (and gRPC) endpoints with the method that handles each one.",
		kinds:       "HTTP methods, e.g. \"GET\", \"POST\"",
		ask: func(ctx context.Context, repo ri.RepositoryIntelligence, _ riInput, filter ri.Filter) (any, error) {
			return repo.Endpoints(ctx, filter)
		},
	},
	{
		name: "ri_trace",
		description: "Follows a method or an endpoint through the code: what it calls (callees), level by level, and what calls it (callers). " +
			"Interface calls show the implementations, events show their listeners, library calls are shown but not followed. " +
			"Use it to see what a change touches. Before you rename, move or change a method, ask for its callers: one call finds them " +
			"in every module, also through interfaces and events, where a text search finds only the name as it is written. " +
			"With a type as the target (e.g. \"ProductDto\"), it lists every type that uses it, the test classes included (kind \"test\"), " +
			"with the file and the line of the first use: before you move, rename or delete a class, this is the list of files to update.",
		kinds: "step kinds, e.g. \"call\", \"implementation\", \"event\", \"listener\", \"library\", \"framework\"; for a type: \"uses\", \"test\"",
		extra: map[string]tools.Schema{
			"target": tools.String("The method, e.g. \"OrderService.place\" or \"com.shop.order.OrderService.place\", an endpoint, e.g. \"POST /api/orders\", " +
				"or a type, e.g. \"OrderService\" or \"com.shop.order.OrderService\"."),
			"callers": tools.Integer("How many levels of callers to follow. Default 0.", 0),
			"callees": tools.Integer("How many levels of callees to follow. Default 0.", 0),
		},
		required: []string{"target"},
		ask: func(ctx context.Context, repo ri.RepositoryIntelligence, input riInput, filter ri.Filter) (any, error) {
			return repo.Trace(ctx, input.Target, input.Callers, input.Callees, filter)
		},
	},
	{
		name: "ri_tests",
		description: "Lists the tests that reach a method or an endpoint, nearest first: level 1 calls it directly. " +
			"Via says whether a test calls the code or sends an HTTP request to an endpoint. Use it to know which tests to run after a change: " +
			"it also finds tests that reach the code through other classes or HTTP requests, which a search for the name misses.",
		kinds: "\"call\" or \"endpoint\"",
		extra: map[string]tools.Schema{
			"target": tools.String("The method, e.g. \"OrderService.place\", or an endpoint, e.g. \"POST /api/orders\"."),
		},
		required:       []string{"target"},
		depth:          true,
		depthByDefault: testsDepth,
		ask: func(ctx context.Context, repo ri.RepositoryIntelligence, input riInput, filter ri.Filter) (any, error) {
			return repo.Tests(ctx, input.Target, filter)
		},
	},
}

// Tools returns the Repository Intelligence tools: ri_modules,
// ri_violations, ri_methods, ri_endpoints, ri_trace and ri_tests.
func Tools(repo ri.RepositoryIntelligence) []tools.Tool {
	var list []tools.Tool
	for _, question := range riQuestions {
		list = append(list, QueryTool{repo: repo, question: question})
	}
	return list
}

// QueryTool is one question to the Repository Intelligence. Before it
// asks, the Repository Intelligence analyzes the project again when files
// changed since the last analysis, so the answer shows the changes.
type QueryTool struct {
	repo     ri.RepositoryIntelligence
	question riQuestion
}

func (r QueryTool) Name() string { return r.question.name }

// Capability: ri_violations is the architecture check, which the coder of
// the gate condition gets alone; the others are the RI's exploration.
func (r QueryTool) Capability() tools.Capability {
	if r.question.capability != "" {
		return r.question.capability
	}
	return tools.CapabilityRepositoryIntelligence
}

// Limit: the answer is JSON on one line, bounded by max_tokens; the
// Repository Intelligence drops whole items and says so, so the catalog
// does not cut it.
func (r QueryTool) Limit() tools.Limit {
	return tools.Limit{MaxBytes: 0}
}

func (r QueryTool) Description() string {
	return r.question.description + fmt.Sprintf(" The answer is JSON, at most max_tokens (default %d) tokens; Total and Truncated say when items were left out.", defaultMaxTokens)
}

func (r QueryTool) Schema() tools.Schema {
	properties := map[string]tools.Schema{
		"scope": tools.Object(map[string]tools.Schema{
			"module":  tools.String("A module name, e.g. \"order\"."),
			"package": tools.String("A package and its subpackages, e.g. \"com.shop.order\"."),
			"type":    tools.String("A type, simple or qualified, e.g. \"OrderService\"."),
			"file":    tools.String("A file or folder, e.g. \"OrderService.java\" or \"src/main/java/com/shop\"."),
		}),
		"limit":      tools.Integer("The most items to return.", 1),
		"detail":     tools.Enum("How much of each item to show: names only, signatures, or full (with files and lines). Default full.", "names", "signatures", "full"),
		"max_tokens": tools.Integer(fmt.Sprintf("The largest answer, in tokens. Default %d, at most %d.", defaultMaxTokens, maxMaxTokens), 100),
	}
	if r.question.kinds != "" {
		properties["kinds"] = tools.Array("Only items of these kinds: "+r.question.kinds+".", tools.String(""))
	}
	if r.question.depth {
		properties["depth"] = tools.Integer(depthText(r.question.depthByDefault), 1)
	}
	for name, schema := range r.question.extra {
		properties[name] = schema
	}
	return tools.Object(properties, r.question.required...)
}

func (r QueryTool) Call(ctx context.Context, args json.RawMessage) tools.Result {
	var input riInput
	if message, ok := tools.DecodeArguments(args, &input); !ok {
		return tools.ErrorResult(message)
	}
	filter := ri.Filter{
		Scope:     ri.Scope{Module: input.Scope.Module, Package: input.Scope.Package, Type: input.Scope.Type, File: input.Scope.File},
		Kinds:     input.Kinds,
		Depth:     input.Depth,
		Limit:     input.Limit,
		Detail:    ri.Detail(input.Detail),
		MaxTokens: input.MaxTokens,
	}
	if filter.Depth == 0 {
		filter.Depth = r.question.depthByDefault
	}
	if filter.MaxTokens == 0 {
		filter.MaxTokens = defaultMaxTokens
	}
	clamped := ""
	if filter.MaxTokens > maxMaxTokens {
		filter.MaxTokens = maxMaxTokens
		clamped = fmt.Sprintf("NOTE: max_tokens above %d is reduced to %d.", maxMaxTokens, maxMaxTokens)
	}

	// Not initialized is the question's error to explain (see explain).
	if _, err := r.repo.Synchronize(ctx); err != nil && !errors.Is(err, ri.ErrNotInitialized) {
		return tools.ErrorResult("the Repository Intelligence could not analyze the changed project: " + err.Error())
	}
	answer, err := r.question.ask(ctx, r.repo, input, filter)
	if err != nil {
		return tools.ErrorResult(r.explain(err, input))
	}
	data, err := json.Marshal(answer)
	if err != nil {
		return tools.ErrorResult("the answer could not be written as JSON: " + err.Error())
	}
	content := string(data)
	if hint := truncationHint(answer); hint != "" {
		content += "\n" + hint
	}
	if hint := noTestsHint(answer, input); hint != "" {
		content += "\n" + hint
	}
	if clamped != "" {
		content += "\n" + clamped
	}
	return tools.Result{Content: content}
}

// explain turns an error of the Repository Intelligence into a message
// that says what to do next.
func (r QueryTool) explain(err error, input riInput) string {
	switch {
	case errors.Is(err, ri.ErrNotFound):
		return fmt.Sprintf("nothing matches %q. Give a method as \"Type.method\" (e.g. \"OrderService.place\"), an endpoint as \"POST /api/orders\", "+
			"or, for ri_trace, a type as \"OrderService\"; ri_methods or ri_endpoints with a scope can find the right name", input.Target)
	case errors.Is(err, ri.ErrAmbiguous):
		return err.Error() + ". Give the qualified name, e.g. \"com.shop.order.OrderService.place\""
	case errors.Is(err, ri.ErrUnknownModule):
		return err.Error() + ". ri_modules lists the module names"
	case errors.Is(err, ri.ErrInvalidFilter):
		return err.Error()
	case errors.Is(err, ri.ErrNotSupported):
		return fmt.Sprintf("%s is not available for this project's technology; use search_code and read_file instead", r.question.name)
	case errors.Is(err, ri.ErrNotInitialized):
		return "the Repository Intelligence has not analyzed the project yet; this is a setup problem, not a problem of the call"
	}
	return "the Repository Intelligence failed: " + err.Error()
}

// truncationHint says how to see more when an answer was cut.
func truncationHint(answer any) string {
	var total, shown int
	var truncated bool
	switch a := answer.(type) {
	case ri.Result[ri.Module]:
		total, shown, truncated = a.Total, len(a.Items), a.Truncated
	case ri.Result[ri.Violation]:
		total, shown, truncated = a.Total, len(a.Items), a.Truncated
	case ri.Result[ri.Method]:
		total, shown, truncated = a.Total, len(a.Items), a.Truncated
	case ri.Result[ri.Endpoint]:
		total, shown, truncated = a.Total, len(a.Items), a.Truncated
	case ri.Result[ri.Test]:
		total, shown, truncated = a.Total, len(a.Items), a.Truncated
	case ri.TraceResult:
		total, shown, truncated = a.Total, len(a.Callers)+len(a.Callees), a.Truncated
	}
	if !truncated {
		return ""
	}
	return strings.TrimSpace(fmt.Sprintf("NOTE: the answer was cut: %d of %d items are shown. Narrow it with scope or kinds, "+
		"ask for detail \"names\", fewer levels, or raise max_tokens.", shown, total))
}
