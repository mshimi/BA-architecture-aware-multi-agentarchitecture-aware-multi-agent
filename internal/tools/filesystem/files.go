// Package filesystem has the tools on the project's files: list_files,
// read_file and apply_patch.
package filesystem

import (
	"context"
	"encoding/json"
	"fmt"
	"io/fs"
	"os"
	"path/filepath"
	"sort"
	"strings"

	"multi_agent/internal/tools"
)

// --- list_files -------------------------------------------------------------

// ListFiles lists the files and folders of the project.
type ListFiles struct {
	Workspace *tools.Workspace
}

// defaultListResults is how many paths list_files shows unless asked,
// maxListResults the most it shows at all; with more entries it shows the
// folder tree instead.
const (
	defaultListResults = 200
	maxListResults     = 400
)

func (ListFiles) Name() string                 { return "list_files" }
func (ListFiles) Capability() tools.Capability { return tools.CapabilityRead }

func (ListFiles) Description() string {
	return "Lists the files of a folder of the project, sorted. Without recursive, it shows the folder's files and subfolders " +
		"(subfolders end with \"/\"); with recursive, all files below it. Build output, dependencies and .git are left out. " +
		fmt.Sprintf("Above %d entries it shows the folders with their number of files instead.", maxListResults)
}

// Limit cuts a long listing at a line.
func (ListFiles) Limit() tools.Limit {
	return tools.Limit{MaxBytes: tools.DefaultLimit.MaxBytes, Keep: tools.KeepHead, Notice: "give a path or a pattern"}
}

func (ListFiles) Schema() tools.Schema {
	return tools.Object(map[string]tools.Schema{
		"path":        tools.String("The folder, relative to the project root. Empty for the root."),
		"pattern":     tools.String("Only files whose name matches this glob, e.g. \"*.java\" or \"*Service*\"."),
		"recursive":   tools.Boolean("List all files below the folder, not only its direct entries."),
		"max_results": tools.Integer(fmt.Sprintf("The most paths to show. Default %d, at most %d.", defaultListResults, maxListResults), 1),
	})
}

func (l ListFiles) Call(ctx context.Context, args json.RawMessage) tools.Result {
	var input struct {
		Path       string `json:"path"`
		Pattern    string `json:"pattern"`
		Recursive  bool   `json:"recursive"`
		MaxResults int    `json:"max_results"`
	}
	if message, ok := tools.DecodeArguments(args, &input); !ok {
		return tools.ErrorResult(message)
	}
	if input.MaxResults <= 0 {
		input.MaxResults = defaultListResults
	}
	clamped := ""
	if input.MaxResults > maxListResults {
		input.MaxResults = maxListResults
		clamped = fmt.Sprintf("max_results above %d is reduced to %d.\n", maxListResults, maxListResults)
	}
	if _, err := filepath.Match(input.Pattern, "x"); err != nil {
		return tools.ErrorResult(fmt.Sprintf("the pattern %q is not a valid glob: %v", input.Pattern, err))
	}
	folder, message := l.Workspace.Resolve(input.Path)
	if message != "" {
		return tools.ErrorResult(message)
	}
	info, err := os.Stat(folder)
	if err != nil {
		return tools.ErrorResult(fmt.Sprintf("there is no folder %q", input.Path))
	}
	if !info.IsDir() {
		return tools.ErrorResult(fmt.Sprintf("%q is a file, not a folder; use read_file to read it", input.Path))
	}

	var paths []string
	matches := func(name string) bool {
		if input.Pattern == "" {
			return true
		}
		matched, _ := filepath.Match(input.Pattern, name)
		return matched
	}
	if input.Recursive {
		paths = l.filesBelow(ctx, folder, matches)
	} else {
		entries, _ := os.ReadDir(folder)
		for _, entry := range entries {
			switch {
			case entry.IsDir() && !tools.SkippedFolder(entry.Name()) && input.Pattern == "":
				paths = append(paths, l.Workspace.Relative(filepath.Join(folder, entry.Name()))+"/")
			case !entry.IsDir() && matches(entry.Name()):
				paths = append(paths, l.Workspace.Relative(filepath.Join(folder, entry.Name())))
			}
		}
	}
	sort.Strings(paths)

	// Too many entries: the folders with their number of files say more
	// than the first few hundred paths.
	if len(paths) > maxListResults {
		files := paths
		if !input.Recursive {
			files = l.filesBelow(ctx, folder, matches)
		}
		return tools.Result{Content: clamped + folderTree(l.Workspace.Relative(folder), files)}
	}

	var text strings.Builder
	text.WriteString(clamped)
	shown := min(len(paths), input.MaxResults)
	fmt.Fprintf(&text, "%d entries", len(paths))
	if shown < len(paths) {
		fmt.Fprintf(&text, ", the first %d shown; narrow the path or the pattern to see the others", shown)
	}
	text.WriteString("\n")
	for _, path := range paths[:shown] {
		text.WriteString(path + "\n")
	}
	return tools.Result{Content: text.String()}
}

// filesBelow lists the files below a folder whose name matches, relative
// to the project root; skipped folders are left out.
func (l ListFiles) filesBelow(ctx context.Context, folder string, matches func(name string) bool) []string {
	var paths []string
	filepath.WalkDir(folder, func(path string, entry fs.DirEntry, err error) error {
		if err != nil || ctx.Err() != nil {
			return nil
		}
		if entry.IsDir() {
			if path != folder && tools.SkippedFolder(entry.Name()) {
				return filepath.SkipDir
			}
			return nil
		}
		if matches(entry.Name()) {
			paths = append(paths, l.Workspace.Relative(path))
		}
		return nil
	})
	sort.Strings(paths)
	return paths
}

// --- read_file --------------------------------------------------------------

// ReadFile reads lines of a file of the project.
type ReadFile struct {
	Workspace *tools.Workspace
}

// maxReadLines is the most lines one read_file call returns, maxReadBytes
// the most text: a file of very long lines stops earlier.
const (
	maxReadLines = 400
	maxReadBytes = 20 * 1024
)

// Limit is a safety net only: read_file stops at maxReadBytes itself, at a
// line, and says where to read on.
func (ReadFile) Limit() tools.Limit {
	return tools.Limit{MaxBytes: maxReadBytes + 1024, Keep: tools.KeepHead, Notice: "call read_file with start_line to read on"}
}

func (ReadFile) Name() string                 { return "read_file" }
func (ReadFile) Capability() tools.Capability { return tools.CapabilityRead }

func (ReadFile) Description() string {
	return fmt.Sprintf("Reads a text file of the project and returns its lines with line numbers. "+
		"At most %d lines per call: give start_line and end_line to read a part, and call again for the rest.", maxReadLines)
}

func (ReadFile) Schema() tools.Schema {
	return tools.Object(map[string]tools.Schema{
		"path":       tools.String("The file, relative to the project root, e.g. \"src/main/java/com/shop/OrderService.java\"."),
		"start_line": tools.Integer("The first line to read, counting from 1. Default 1.", 1),
		"end_line":   tools.Integer(fmt.Sprintf("The last line to read. Default: start_line + %d.", maxReadLines-1), 1),
	}, "path")
}

func (r ReadFile) Call(ctx context.Context, args json.RawMessage) tools.Result {
	var input struct {
		Path      string `json:"path"`
		StartLine int    `json:"start_line"`
		EndLine   int    `json:"end_line"`
	}
	if message, ok := tools.DecodeArguments(args, &input); !ok {
		return tools.ErrorResult(message)
	}
	if strings.TrimSpace(input.Path) == "" {
		return tools.ErrorResult("give the path of the file to read")
	}
	path, message := r.Workspace.Resolve(input.Path)
	if message != "" {
		return tools.ErrorResult(message)
	}
	info, err := os.Stat(path)
	switch {
	case err != nil:
		return tools.ErrorResult(fmt.Sprintf("there is no file %q; list_files or search_code can find it", input.Path))
	case info.IsDir():
		return tools.ErrorResult(fmt.Sprintf("%q is a folder; use list_files to see what is in it", input.Path))
	case info.Size() > tools.MaxFileSize:
		return tools.ErrorResult(fmt.Sprintf("%q is %d bytes, too large to read; search it with search_code instead", input.Path, info.Size()))
	}
	content, err := os.ReadFile(path)
	if err != nil {
		return tools.ErrorResult(fmt.Sprintf("the file %q cannot be read: %v", input.Path, err))
	}
	if tools.IsBinary(content) {
		return tools.ErrorResult(fmt.Sprintf("%q is not a text file", input.Path))
	}

	lines := tools.SplitLines(string(content))
	start := max(input.StartLine, 1)
	end := input.EndLine
	if end <= 0 || end-start+1 > maxReadLines {
		end = start + maxReadLines - 1
	}
	end = min(end, len(lines))
	relative := r.Workspace.Relative(path)
	if start > len(lines) {
		return tools.ErrorResult(fmt.Sprintf("%q has only %d lines", relative, len(lines)))
	}

	// The lines, until maxReadBytes would be passed; end becomes the last
	// line shown, so the note below says where to read on.
	width := len(fmt.Sprint(end))
	var body strings.Builder
	last := start - 1
	for number := start; number <= end; number++ {
		line := fmt.Sprintf("%*d| %s\n", width, number, lines[number-1])
		if number > start && body.Len()+len(line) > maxReadBytes {
			break
		}
		body.WriteString(line)
		last = number
	}
	end = last

	var text strings.Builder
	fmt.Fprintf(&text, "%s (lines %d-%d of %d)\n", relative, start, end, len(lines))
	text.WriteString(body.String())
	if end < len(lines) {
		fmt.Fprintf(&text, "... %d more lines; call read_file with start_line %d to read on\n", len(lines)-end, end+1)
	}
	return tools.Result{Content: text.String(), Reads: []tools.FileRead{{Path: relative, Lines: end - start + 1}}}
}
