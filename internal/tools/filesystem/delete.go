package filesystem

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"strings"

	"multi_agent/internal/tools"
)

// DeleteFile deletes one file of the project, e.g. a class that is no
// longer needed. apply_patch can only empty a file, not remove it.
type DeleteFile struct {
	Workspace *tools.Workspace

	// AfterChange is called after the file was deleted, e.g. to tell the
	// Repository Intelligence that its knowledge is out of date. Optional.
	AfterChange func()
}

func (DeleteFile) Name() string                 { return "delete_file" }
func (DeleteFile) Capability() tools.Capability { return tools.CapabilityWrite }

func (DeleteFile) Description() string {
	return "Deletes one file of the project. Folders are not deleted. Make sure nothing uses the file any more."
}

func (DeleteFile) Schema() tools.Schema {
	return tools.Object(map[string]tools.Schema{
		"path": tools.String("The file to delete, relative to the project root."),
	}, "path")
}

func (d DeleteFile) Call(ctx context.Context, args json.RawMessage) tools.Result {
	var input struct {
		Path string `json:"path"`
	}
	if message, ok := tools.DecodeArguments(args, &input); !ok {
		return tools.ErrorResult(message)
	}
	if strings.TrimSpace(input.Path) == "" {
		return tools.ErrorResult("give the path of the file")
	}
	path, message := d.Workspace.Resolve(input.Path)
	if message != "" {
		return tools.ErrorResult(message)
	}
	info, err := os.Stat(path)
	switch {
	case err != nil:
		return tools.ErrorResult(fmt.Sprintf("%s does not exist", input.Path))
	case info.IsDir():
		return tools.ErrorResult(fmt.Sprintf("%s is a folder; only files can be deleted", input.Path))
	}
	content, err := os.ReadFile(path)
	if err != nil {
		return tools.ErrorResult(fmt.Sprintf("%s cannot be read: %v", input.Path, err))
	}
	if err := os.Remove(path); err != nil {
		return tools.ErrorResult(fmt.Sprintf("%s cannot be deleted: %v", input.Path, err))
	}
	if d.AfterChange != nil {
		d.AfterChange()
	}
	lines := countLines(string(content))
	relative := d.Workspace.Relative(path)
	return tools.Result{
		Content: fmt.Sprintf("deleted %s (%d lines)\n", relative, lines),
		Writes:  []tools.FileWrite{{Path: relative, Removed: lines}},
	}
}
