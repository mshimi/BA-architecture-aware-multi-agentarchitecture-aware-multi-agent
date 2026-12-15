package architecture

// module is the import path prefix of this program.
const module = "multi_agent/"

// allowed lists, for every package of the program, the packages of the
// program it may import, test files included. Packages below cmd/ may import
// anything: they wire the program together. The folders below
// internal/repositoryintelligence/internal are the Repository Intelligence's
// own, and the compiler already keeps them inside.
//
// This is the graph after the layer separation of October 2026
// (docs/improvements/09-layer-separation.md): a new edge is a decision to
// write down here, with its reason.
var allowed = map[string][]string{
	// Leaves: they import nothing of the program.
	"internal/benchmark": {},
	"internal/llm":       {},
	"internal/tools":     {},
	"internal/repositoryintelligence": {
		"internal/repositoryintelligence/taskcontext", // its external tests build a context
	},

	// The llm adapters and the provider that picks one.
	"internal/llm/anthropic": {"internal/llm"},
	"internal/llm/openai":    {"internal/llm"},
	"internal/llm/provider":  {"internal/llm", "internal/llm/anthropic", "internal/llm/openai"},

	// The prepared context is built from the Query API.
	"internal/repositoryintelligence/taskcontext": {"internal/repositoryintelligence"},

	// The tools: every folder imports the core, and toolstest in its tests.
	"internal/tools/toolstest":    {"internal/tools"},
	"internal/tools/build":        {"internal/tools", "internal/tools/toolstest"},
	"internal/tools/filesystem":   {"internal/tools", "internal/tools/toolstest"},
	"internal/tools/git":          {"internal/tools", "internal/tools/toolstest"},
	"internal/tools/search":       {"internal/tools", "internal/tools/toolstest"},
	"internal/tools/shell":        {"internal/tools", "internal/tools/build", "internal/tools/toolstest"},
	"internal/tools/testing":      {"internal/tools", "internal/tools/build", "internal/tools/toolstest"},
	"internal/tools/intelligence": {"internal/tools", "internal/tools/toolstest", "internal/repositoryintelligence"},
	"internal/tools/toolset": {
		"internal/tools", "internal/tools/build", "internal/tools/filesystem", "internal/tools/git",
		"internal/tools/intelligence", "internal/tools/search", "internal/tools/shell", "internal/tools/testing",
		"internal/repositoryintelligence", // the ri_ tools and FilesChanged are wired to it
		"internal/tools/toolstest",        // in its tests
	},

	// The team: agents run one task, the orchestrator runs a plan, the
	// manager plans.
	"internal/agents": {
		"internal/llm", "internal/tools",
		"internal/repositoryintelligence", "internal/repositoryintelligence/taskcontext",
	},
	"internal/orchestration": {"internal/agents", "internal/llm"},
	"internal/manager": {
		"internal/agents", "internal/orchestration", "internal/llm", "internal/tools",
		// its integration test runs a real team on the project tools
		"internal/tools/toolset", "internal/tools/toolstest", "internal/persistence/runstore",
	},

	// Persistence: the store the orchestrator saves to.
	"internal/persistence/runstore": {"internal/orchestration", "internal/agents", "internal/llm"},

	// The evaluation acts on the project after a task: build, tests, the
	// hidden tests of a benchmark task, the module rules, git.
	"internal/evaluation": {
		"internal/benchmark", "internal/repositoryintelligence",
		"internal/tools", "internal/tools/build", "internal/tools/intelligence", "internal/tools/testing",
	},

	// Measuring and recording: they read the team's types; cmd wires them in.
	"internal/telemetry": {
		"internal/agents", "internal/llm", "internal/manager", "internal/orchestration", "internal/tools",
		"internal/evaluation", // Quality is recorded as it is
	},
	"internal/trace":   {"internal/agents", "internal/llm", "internal/tools"},
	"internal/version": {}, // cmd gives it the prompts and the settings as plain data

	// This package.
	"internal/architecture": {},
}
