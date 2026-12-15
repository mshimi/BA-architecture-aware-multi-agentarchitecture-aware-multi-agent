// Package tools contains the tool system the agents and the team manager
// call through an LLM's function calling (blueprint §30–32).
//
// This package is the core every tool uses:
//
//   - port.go: the Tool interface, Result and the capabilities;
//   - registry.go: the Catalog. Agents never call a tool directly: the
//     catalog finds the tool, checks the arguments against its schema,
//     keeps tools a role may not use away from it, and counts the call;
//   - schema.go: the JSON Schema of the arguments, which the llm package
//     hands to the model as it is (see Definition);
//   - stats.go: the counts for the experiment (how often the agents search
//     and read files, how many files and lines they read and change);
//   - workspace.go: every path stays inside the project folder;
//   - command.go: programs run without a shell, with a timeout and a limit
//     on their output; on a timeout, the programs they started stop too.
//
// The tools are in folders by category, as in the blueprint:
//
//   - filesystem: list_files, read_file (read), apply_patch (write);
//   - search: search_code (read);
//   - git: git_status, git_diff (read);
//   - build: build_validate (execute), and how a project is built;
//   - testing: run_tests (execute);
//   - shell: run_command (execute), one program of an allow-list;
//   - intelligence: ri_modules, ri_violations, ri_methods, ri_endpoints,
//     ri_trace and ri_tests (repository_intelligence). After apply_patch
//     changed files, the next question analyzes the project again;
//   - toolset: ForProject puts all of them into one catalog;
//   - toolstest: helpers for the tests of the tool packages.
//
// Every answer is sized for an LLM prompt, and every problem the model can
// fix comes back as a Result with IsError and a message that says what to
// do instead.
package tools
