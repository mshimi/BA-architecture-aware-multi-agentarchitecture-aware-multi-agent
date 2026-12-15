// Package search has search_code, the text search over the project.
package search

import (
	"context"
	"encoding/json"
	"fmt"
	"io/fs"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strings"

	"multi_agent/internal/tools"
)

// Code finds lines in the project's files.
type Code struct {
	Workspace *tools.Workspace
}

// defaultSearchResults is how many matching lines search_code shows
// unless asked, maxSearchResults the most it shows at all; with more
// matches it lists the files instead (at most maxSummaryFiles).
// maxLineLength cuts long lines, e.g. minified files.
const (
	defaultSearchResults = 50
	maxSearchResults     = 200
	maxSummaryFiles      = 400
	maxLineLength        = 200
)

func (Code) Name() string                 { return "search_code" }
func (Code) Capability() tools.Capability { return tools.CapabilityRead }

func (Code) Description() string {
	return "Searches the text files of the project for a word or a regular expression and returns the matching lines as " +
		"\"file:line: text\", sorted by file. Build output, dependencies and .git are left out. " +
		fmt.Sprintf("With more than %d matching lines it lists the files with their number of matches instead.", maxSearchResults)
}

// Limit cuts a long result at a line, which is one match.
func (Code) Limit() tools.Limit {
	return tools.Limit{MaxBytes: tools.DefaultLimit.MaxBytes, Keep: tools.KeepHead, Notice: "narrow the query, path or file_pattern"}
}

func (Code) Schema() tools.Schema {
	return tools.Object(map[string]tools.Schema{
		"query":          tools.String("The text to find, e.g. \"class OrderService\"."),
		"regex":          tools.Boolean("Treat the query as a regular expression (Go syntax), e.g. \"save\\\\w*\\\\(\"."),
		"case_sensitive": tools.Boolean("Match upper and lower case exactly. Default: ignore case."),
		"path":           tools.String("Search only this folder or file, relative to the project root."),
		"file_pattern":   tools.String("Search only files whose name matches this glob, e.g. \"*.java\"."),
		"max_results":    tools.Integer(fmt.Sprintf("The most matching lines to show. Default %d, at most %d.", defaultSearchResults, maxSearchResults), 1),
	}, "query")
}

func (s Code) Call(ctx context.Context, args json.RawMessage) tools.Result {
	var input struct {
		Query         string `json:"query"`
		Regex         bool   `json:"regex"`
		CaseSensitive bool   `json:"case_sensitive"`
		Path          string `json:"path"`
		FilePattern   string `json:"file_pattern"`
		MaxResults    int    `json:"max_results"`
	}
	if message, ok := tools.DecodeArguments(args, &input); !ok {
		return tools.ErrorResult(message)
	}
	if input.Query == "" {
		return tools.ErrorResult("give the text to search for in query")
	}
	if input.MaxResults <= 0 {
		input.MaxResults = defaultSearchResults
	}
	clamped := ""
	if input.MaxResults > maxSearchResults {
		input.MaxResults = maxSearchResults
		clamped = fmt.Sprintf("max_results above %d is reduced to %d.\n", maxSearchResults, maxSearchResults)
	}
	if _, err := filepath.Match(input.FilePattern, "x"); err != nil {
		return tools.ErrorResult(fmt.Sprintf("the file_pattern %q is not a valid glob: %v", input.FilePattern, err))
	}

	expression := input.Query
	if !input.Regex {
		expression = regexp.QuoteMeta(expression)
	}
	if !input.CaseSensitive {
		expression = "(?i)" + expression
	}
	pattern, err := regexp.Compile(expression)
	if err != nil {
		return tools.ErrorResult(fmt.Sprintf("the query is not a valid regular expression: %v; set regex to false to search the text as it is", err))
	}

	start, message := s.Workspace.Resolve(input.Path)
	if message != "" {
		return tools.ErrorResult(message)
	}
	if _, err := os.Stat(start); err != nil {
		return tools.ErrorResult(fmt.Sprintf("there is no file or folder %q", input.Path))
	}

	var shown []string
	matches := 0
	perFile := map[string]int{} // file -> matching lines
	filepath.WalkDir(start, func(path string, entry fs.DirEntry, err error) error {
		if err != nil || ctx.Err() != nil {
			return nil
		}
		if entry.IsDir() {
			if path != start && tools.SkippedFolder(entry.Name()) {
				return filepath.SkipDir
			}
			return nil
		}
		if input.FilePattern != "" {
			if matched, _ := filepath.Match(input.FilePattern, entry.Name()); !matched {
				return nil
			}
		}
		if info, err := entry.Info(); err != nil || info.Size() > tools.MaxFileSize {
			return nil
		}
		content, err := os.ReadFile(path)
		if err != nil || tools.IsBinary(content) {
			return nil
		}
		relative := s.Workspace.Relative(path)
		for number, line := range tools.SplitLines(string(content)) {
			if !pattern.MatchString(line) {
				continue
			}
			matches++
			perFile[relative]++
			if len(shown) < input.MaxResults {
				shown = append(shown, fmt.Sprintf("%s:%d: %s", relative, number+1, shorten(strings.TrimSpace(line))))
			}
		}
		return nil
	})

	if matches > maxSearchResults {
		return tools.Result{Content: clamped + fileSummary(matches, perFile)}
	}
	var text strings.Builder
	text.WriteString(clamped)
	fmt.Fprintf(&text, "%d matches in %d files", matches, len(perFile))
	if len(shown) < matches {
		fmt.Fprintf(&text, ", the first %d shown; narrow the query, path or file_pattern to see the others", len(shown))
	}
	text.WriteString("\n")
	for _, line := range shown {
		text.WriteString(line + "\n")
	}
	return tools.Result{Content: text.String()}
}

// fileSummary answers a search with too many matches to show: the files
// with their number of matches, most first. The set of files is what an
// agent needs from such a search (e.g. every file that imports a class),
// and a prefix of the lines would not give it.
func fileSummary(matches int, perFile map[string]int) string {
	var files []string
	for file := range perFile {
		files = append(files, file)
	}
	sort.Slice(files, func(i, j int) bool {
		if perFile[files[i]] != perFile[files[j]] {
			return perFile[files[i]] > perFile[files[j]]
		}
		return files[i] < files[j]
	})
	var text strings.Builder
	fmt.Fprintf(&text, "%d matches in %d files; too many to show the lines. The files, most matches first:\n", matches, len(files))
	for i, file := range files {
		if i == maxSummaryFiles {
			fmt.Fprintf(&text, "... and %d more files\n", len(files)-maxSummaryFiles)
			break
		}
		fmt.Fprintf(&text, "%s: %d\n", file, perFile[file])
	}
	text.WriteString("Narrow the query, path or file_pattern, or read the files above.\n")
	return text.String()
}

// shorten cuts a line that is longer than maxLineLength.
func shorten(line string) string {
	if len(line) <= maxLineLength {
		return line
	}
	return line[:maxLineLength] + " ..."
}
