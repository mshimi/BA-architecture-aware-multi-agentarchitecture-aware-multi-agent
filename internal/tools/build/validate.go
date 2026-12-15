package build

import (
	"context"
	"encoding/json"
	"fmt"
	"strings"
	"time"

	"multi_agent/internal/tools"
)

// compileTimeout limits build_validate: compiling a Spring Boot project
// takes a minute or two.
const compileTimeout = 10 * time.Minute

// Validate is build_validate: it compiles the project, its tests too,
// and reports the compiler errors.
type Validate struct {
	Workspace *tools.Workspace
}

func (Validate) Name() string                 { return "build_validate" }
func (Validate) Capability() tools.Capability { return tools.CapabilityExecute }

func (Validate) Description() string {
	return "Compiles the project, main and test code, with its build tool (Maven test-compile, Gradle testClasses, go list -test -export) without running tests, " +
		"and lists the compiler errors as file:line:column: message. Use it after changing files, before run_tests."
}

// Limit: build_validate bounds its own report (the compiler errors and a
// short output tail), so the catalog does not cut it.
func (Validate) Limit() tools.Limit {
	return tools.Limit{MaxBytes: 0}
}

func (Validate) Schema() tools.Schema {
	return tools.Object(map[string]tools.Schema{})
}

func (v Validate) Call(ctx context.Context, args json.RawMessage) tools.Result {
	var input struct{}
	if message, ok := tools.DecodeArguments(args, &input); !ok {
		return tools.ErrorResult(message)
	}
	check := Compile(ctx, v.Workspace)
	if check.Problem != "" {
		return tools.ErrorResult(check.Problem)
	}
	return tools.Result{Content: check.Text}
}

// Check is the outcome of compiling the project.
type Check struct {
	OK      bool
	Errors  []CompilerError
	Text    string // the report build_validate shows the model
	Problem string // the build tool could not run or did not finish; OK is false
}

// Compile compiles the main and the test code of the project, as
// build_validate does; the evaluation after a task uses it too.
func Compile(ctx context.Context, workspace *tools.Workspace) Check {
	system, message := Detect(workspace.Root())
	if message != "" {
		return Check{Problem: message}
	}
	result, message := system.Run(ctx, workspace, system.compileArgs(), compileTimeout)
	if message != "" {
		return Check{Problem: message}
	}
	if result.ExitCode == 0 {
		return Check{OK: true, Text: fmt.Sprintf("build ok (%s): main and test code compile\n", system.Name)}
	}

	var text strings.Builder
	fmt.Fprintf(&text, "build failed (%s)\n", system.Name)
	output := result.Stdout + "\n" + result.Stderr
	errors := CompilerErrors(output, workspace)
	if len(errors) > 0 {
		WriteCompilerErrors(&text, errors)
	} else {
		WriteOutputTail(&text, output)
	}
	return Check{Errors: errors, Text: text.String()}
}
