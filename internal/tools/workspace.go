package tools

import (
	"bytes"
	"fmt"
	"os"
	"path/filepath"
	"strings"
)

// skippedFolders are never listed, read or searched: version control,
// build output, dependencies and IDE settings say nothing about the code.
var skippedFolders = map[string]bool{
	".git": true, "target": true, "build": true, "node_modules": true, ".idea": true,
	"vendor": true, ".gradle": true, "out": true, "dist": true, ".vscode": true,
}

// SkippedFolder reports whether a folder is never listed, read or searched.
func SkippedFolder(name string) bool {
	return skippedFolders[name]
}

// MaxFileSize is the largest file the tools read or search, in bytes.
const MaxFileSize = 2 << 20 // 2 MB

// Workspace is the project folder the tools work in. Every path a tool
// gets from the model goes through Resolve, so no tool can reach a file
// outside the project.
type Workspace struct {
	root string // absolute, with symlinks resolved
}

// NewWorkspace opens the project folder at root.
func NewWorkspace(root string) (*Workspace, error) {
	absolute, err := filepath.Abs(root)
	if err != nil {
		return nil, err
	}
	resolved, err := filepath.EvalSymlinks(absolute)
	if err != nil {
		return nil, err
	}
	info, err := os.Stat(resolved)
	if err != nil {
		return nil, err
	}
	if !info.IsDir() {
		return nil, fmt.Errorf("tools: %s is not a folder", root)
	}
	return &Workspace{root: resolved}, nil
}

// Resolve returns the absolute path of a path the model gave, relative to
// the project root ("" and "." are the root). The second result is a
// message for the model when the path is not allowed: outside the project,
// or inside a skipped folder.
func (w *Workspace) Resolve(path string) (string, string) {
	path = strings.TrimSpace(path)
	if path == "" {
		path = "."
	}
	if filepath.IsAbs(path) || filepath.VolumeName(path) != "" {
		return "", fmt.Sprintf("the path %q is absolute; give a path relative to the project root, e.g. \"src/main/java\"", path)
	}
	joined := filepath.Join(w.root, filepath.FromSlash(path))
	if !w.inside(joined) {
		return "", fmt.Sprintf("the path %q is outside the project", path)
	}
	// A symlink inside the project may point outside of it.
	if resolved, err := filepath.EvalSymlinks(joined); err == nil && !w.inside(resolved) {
		return "", fmt.Sprintf("the path %q leads outside the project", path)
	}
	for _, part := range strings.Split(w.Relative(joined), "/") {
		if SkippedFolder(part) {
			return "", fmt.Sprintf("the folder %q is not part of the code the tools show (build output, dependencies or tool settings)", part)
		}
	}
	return joined, ""
}

// Relative returns an absolute path inside the project as a path relative
// to the root, with "/" separators: what the model sees.
func (w *Workspace) Relative(absolute string) string {
	relative, err := filepath.Rel(w.root, absolute)
	if err != nil {
		return absolute
	}
	return filepath.ToSlash(relative)
}

// Root is the absolute project folder.
func (w *Workspace) Root() string {
	return w.root
}

func (w *Workspace) inside(path string) bool {
	relative, err := filepath.Rel(w.root, path)
	if err != nil {
		return false
	}
	return relative != ".." && !strings.HasPrefix(relative, ".."+string(filepath.Separator))
}

// IsBinary is true for content that is not text: it holds a zero byte in
// its first 8000 bytes, as git decides.
func IsBinary(content []byte) bool {
	if len(content) > 8000 {
		content = content[:8000]
	}
	return bytes.IndexByte(content, 0) != -1
}
