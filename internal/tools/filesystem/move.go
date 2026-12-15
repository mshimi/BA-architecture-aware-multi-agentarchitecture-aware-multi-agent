package filesystem

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"strings"

	"multi_agent/internal/tools"
)

// MoveFile moves or renames one file of the project, e.g. a class into
// another package. apply_patch can only change and create files, so without
// it an agent could not finish a move: the old file would stay.
type MoveFile struct {
	Workspace *tools.Workspace

	// AfterChange is called after the file was moved, e.g. to tell the
	// Repository Intelligence that its knowledge is out of date. Optional.
	AfterChange func()
}

func (MoveFile) Name() string                 { return "move_file" }
func (MoveFile) Capability() tools.Capability { return tools.CapabilityWrite }

func (MoveFile) Description() string {
	return "Moves or renames one file of the project. The target must not exist; missing folders are created. " +
		"The content stays as it is: when you move a class into another package, also change its package line " +
		"and the imports of its users with apply_patch."
}

func (MoveFile) Schema() tools.Schema {
	return tools.Object(map[string]tools.Schema{
		"from": tools.String("The file to move, relative to the project root."),
		"to":   tools.String("The new path of the file, relative to the project root."),
	}, "from", "to")
}

func (m MoveFile) Call(ctx context.Context, args json.RawMessage) tools.Result {
	var input struct {
		From string `json:"from"`
		To   string `json:"to"`
	}
	if message, ok := tools.DecodeArguments(args, &input); !ok {
		return tools.ErrorResult(message)
	}
	if strings.TrimSpace(input.From) == "" || strings.TrimSpace(input.To) == "" {
		return tools.ErrorResult("give both from and to")
	}
	from, message := m.Workspace.Resolve(input.From)
	if message != "" {
		return tools.ErrorResult(message)
	}
	to, message := m.Workspace.Resolve(input.To)
	if message != "" {
		return tools.ErrorResult(message)
	}
	info, err := os.Stat(from)
	switch {
	case err != nil:
		return tools.ErrorResult(fmt.Sprintf("%s does not exist", input.From))
	case info.IsDir():
		return tools.ErrorResult(fmt.Sprintf("%s is a folder; move its files one by one", input.From))
	}
	if _, err := os.Stat(to); err == nil {
		return tools.ErrorResult(fmt.Sprintf("%s exists already; nothing was moved", input.To))
	}
	content, err := os.ReadFile(from)
	if err != nil {
		return tools.ErrorResult(fmt.Sprintf("%s cannot be read: %v", input.From, err))
	}
	if err := os.MkdirAll(filepath.Dir(to), 0o755); err != nil {
		return tools.ErrorResult(fmt.Sprintf("the folder of %s cannot be created: %v", input.To, err))
	}
	if err := os.Rename(from, to); err != nil {
		return tools.ErrorResult(fmt.Sprintf("%s cannot be moved: %v", input.From, err))
	}
	if m.AfterChange != nil {
		m.AfterChange()
	}
	lines := countLines(string(content))
	oldPath, newPath := m.Workspace.Relative(from), m.Workspace.Relative(to)
	return tools.Result{
		Content: fmt.Sprintf("moved %s to %s (%d lines)\n", oldPath, newPath, lines),
		Writes: []tools.FileWrite{
			{Path: oldPath, Removed: lines},
			{Path: newPath, Added: lines},
		},
	}
}
