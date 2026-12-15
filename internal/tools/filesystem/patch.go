package filesystem

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"sort"
	"strings"

	"multi_agent/internal/tools"
)

// ApplyPatch changes the project's files with exact text replacements. A
// replacement names the text to change as it is in the file, so the model
// never has to count lines; it is applied only when that text is found
// exactly once.
type ApplyPatch struct {
	Workspace *tools.Workspace

	// AfterChange is called after files were written, e.g. to tell the
	// Repository Intelligence that its knowledge is out of date. Optional.
	AfterChange func()
}

// maxEdits is the most replacements one apply_patch call takes.
const maxEdits = 50

func (ApplyPatch) Name() string                 { return "apply_patch" }
func (ApplyPatch) Capability() tools.Capability { return tools.CapabilityWrite }

func (ApplyPatch) Description() string {
	return "Changes files of the project. Each edit replaces old_text with new_text in a file: old_text must be in the file " +
		"exactly once, as it is (with its indentation); include a few lines around the change to make it unique. " +
		"An empty old_text creates a new file with new_text; an empty new_text deletes old_text. " +
		"All edits of a call are applied together, or none of them when one does not fit. Read the file first."
}

func (ApplyPatch) Schema() tools.Schema {
	edit := tools.Object(map[string]tools.Schema{
		"path":     tools.String("The file, relative to the project root."),
		"old_text": tools.String("The text to replace, exactly as it is in the file. Empty to create a new file."),
		"new_text": tools.String("The text that replaces it. Empty to delete old_text."),
	}, "path", "old_text", "new_text")
	return tools.Object(map[string]tools.Schema{
		"edits": tools.Array(fmt.Sprintf("The changes, applied in order; at most %d.", maxEdits), edit),
	}, "edits")
}

// edit is one replacement the model asked for.
type edit struct {
	Path    string `json:"path"`
	OldText string `json:"old_text"`
	NewText string `json:"new_text"`
}

// changedFile is the new content of a file, before it is written.
type changedFile struct {
	path     string // absolute
	relative string
	content  string
	created  bool
	added    int
	removed  int
}

func (a ApplyPatch) Call(ctx context.Context, args json.RawMessage) tools.Result {
	var input struct {
		Edits []edit `json:"edits"`
	}
	if message, ok := tools.DecodeArguments(args, &input); !ok {
		return tools.ErrorResult(message)
	}
	switch {
	case len(input.Edits) == 0:
		return tools.ErrorResult("give at least one edit")
	case len(input.Edits) > maxEdits:
		return tools.ErrorResult(fmt.Sprintf("give at most %d edits per call", maxEdits))
	}

	// Work out every change in memory first: one edit that does not fit
	// leaves all files as they were.
	files := map[string]*changedFile{}
	var order []string
	for i, change := range input.Edits {
		file, message := a.prepare(files, change)
		if message != "" {
			return tools.ErrorResult(fmt.Sprintf("edit %d (%s): %s. No file was changed.", i+1, change.Path, message))
		}
		if _, seen := files[file.path]; !seen {
			files[file.path] = file
			order = append(order, file.path)
		}
	}

	var writes []tools.FileWrite
	var report []string
	for _, path := range order {
		file := files[path]
		if err := os.MkdirAll(filepath.Dir(file.path), 0o755); err != nil {
			return tools.ErrorResult(fmt.Sprintf("the folder of %s cannot be created: %v", file.relative, err))
		}
		if err := os.WriteFile(file.path, []byte(file.content), 0o644); err != nil {
			return tools.ErrorResult(fmt.Sprintf("%s cannot be written: %v", file.relative, err))
		}
		writes = append(writes, tools.FileWrite{Path: file.relative, Added: file.added, Removed: file.removed})
		state := "changed"
		if file.created {
			state = "created"
		}
		report = append(report, fmt.Sprintf("%s %s: +%d -%d lines", state, file.relative, file.added, file.removed))
	}
	if a.AfterChange != nil {
		a.AfterChange()
	}
	sort.Strings(report)
	return tools.Result{Content: strings.Join(report, "\n") + "\n", Writes: writes}
}

// prepare applies one edit to the content in memory. It returns the file
// with its new content, or a message that says why the edit does not fit.
func (a ApplyPatch) prepare(files map[string]*changedFile, change edit) (*changedFile, string) {
	if strings.TrimSpace(change.Path) == "" {
		return nil, "the path is empty"
	}
	path, message := a.Workspace.Resolve(change.Path)
	if message != "" {
		return nil, message
	}
	file, inMemory := files[path]
	if !inMemory {
		file = &changedFile{path: path, relative: a.Workspace.Relative(path)}
		info, err := os.Stat(path)
		switch {
		case err == nil && info.IsDir():
			return nil, "this is a folder, not a file"
		case err == nil:
			if info.Size() > tools.MaxFileSize {
				return nil, "the file is too large to change with apply_patch"
			}
			content, err := os.ReadFile(path)
			if err != nil {
				return nil, "the file cannot be read: " + err.Error()
			}
			if tools.IsBinary(content) {
				return nil, "this is not a text file"
			}
			file.content = string(content)
		case change.OldText == "":
			file.created = true
		default:
			return nil, "the file does not exist; give an empty old_text to create it"
		}
	}

	// A new file: its whole content is new_text.
	if change.OldText == "" {
		if !file.created || file.content != "" {
			return nil, "the file already exists; give old_text to say what to replace"
		}
		file.content = change.NewText
		file.added += countLines(change.NewText)
		return file, ""
	}

	// The file keeps its line endings: the model writes "\n", a Windows
	// file has "\r\n".
	oldText, newText := change.OldText, change.NewText
	if strings.Contains(file.content, "\r\n") {
		oldText = toCRLF(oldText)
		newText = toCRLF(newText)
	}
	switch count := strings.Count(file.content, oldText); {
	case count == 0:
		return nil, "old_text is not in the file; read the file again and copy the text exactly, with its spaces and indentation"
	case count > 1:
		return nil, fmt.Sprintf("old_text is in the file %d times; include more lines around it so it is there only once", count)
	}
	file.content = strings.Replace(file.content, oldText, newText, 1)
	added, removed := changedLines(change.OldText, change.NewText)
	file.added += added
	file.removed += removed
	return file, ""
}

// toCRLF turns "\n" line endings into "\r\n".
func toCRLF(text string) string {
	return strings.ReplaceAll(strings.ReplaceAll(text, "\r\n", "\n"), "\n", "\r\n")
}

// countLines counts the lines of a piece of text: "a\nb" and "a\nb\n" are
// two lines, "" is none.
func countLines(text string) int {
	if text == "" {
		return 0
	}
	return strings.Count(strings.TrimSuffix(strings.ReplaceAll(text, "\r\n", "\n"), "\n"), "\n") + 1
}

// changedLines counts the lines an edit really adds and removes, like git
// does: lines that old_text and new_text share (the context the model
// gives around a change) are not counted. It keeps the longest common
// sequence of lines and counts the rest.
func changedLines(oldText, newText string) (int, int) {
	oldLines := tools.SplitLines(oldText)
	newLines := tools.SplitLines(newText)
	if oldText == "" {
		oldLines = nil
	}
	if newText == "" {
		newLines = nil
	}
	if len(oldLines)*len(newLines) > 1_000_000 {
		return len(newLines), len(oldLines) // too large to compare; count all
	}
	// common[i][j] is the longest common sequence of oldLines[i:] and newLines[j:].
	common := make([][]int, len(oldLines)+1)
	for i := range common {
		common[i] = make([]int, len(newLines)+1)
	}
	for i := len(oldLines) - 1; i >= 0; i-- {
		for j := len(newLines) - 1; j >= 0; j-- {
			if oldLines[i] == newLines[j] {
				common[i][j] = common[i+1][j+1] + 1
			} else {
				common[i][j] = max(common[i+1][j], common[i][j+1])
			}
		}
	}
	same := common[0][0]
	return len(newLines) - same, len(oldLines) - same
}
