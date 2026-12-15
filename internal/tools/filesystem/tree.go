package filesystem

import (
	"fmt"
	"sort"
	"strings"
)

// maxTreeLevel is how deep the folder tree of a large listing goes.
const maxTreeLevel = 2

// folder is one folder of the tree: the files directly in it, all files
// below it, and its subfolders.
type folder struct {
	files    int
	total    int
	children map[string]*folder
}

// folderTree answers a listing with too many entries: one line per folder
// with its number of files, instead of the first entries, which would say
// nothing about the rest. base is the listed folder, relative to the
// project root ("" for the root); files are the matching files below it,
// relative to the project root.
//
// Two rules keep the tree short and still informative for a Java source
// tree (src/main/java/com/example/demo/<modules>):
//   - a chain of folders with no files and a single subfolder is one line;
//   - a folder with no files of its own does not count as a level, so the
//     modules below src/main/java/com/example/demo are shown.
func folderTree(base string, files []string) string {
	root := &folder{children: map[string]*folder{}}
	prefix := ""
	if base != "" && base != "." {
		prefix = strings.TrimSuffix(base, "/") + "/"
	}
	for _, file := range files {
		node := root
		node.total++
		parts := strings.Split(strings.TrimPrefix(file, prefix), "/")
		for _, name := range parts[:len(parts)-1] {
			child, found := node.children[name]
			if !found {
				child = &folder{children: map[string]*folder{}}
				node.children[name] = child
			}
			node = child
			node.total++
		}
		node.files++
	}

	var text strings.Builder
	fmt.Fprintf(&text, "%d entries; too many to list. The folders with their files:\n", len(files))
	writeFolder(&text, root, prefix, 0)
	text.WriteString("Give a path or a pattern to list the files.\n")
	return text.String()
}

// writeFolder writes the line of a folder and, up to maxTreeLevel, the
// lines of its subfolders.
func writeFolder(text *strings.Builder, node *folder, path string, level int) {
	for node.files == 0 && len(node.children) == 1 {
		for name, child := range node.children {
			path += name + "/"
			node = child
		}
	}
	shown := path
	if shown == "" {
		shown = "./"
	}
	fmt.Fprintf(text, "%s: %d files, %d folders\n", shown, node.total, len(node.children))
	if level >= maxTreeLevel {
		return
	}
	next := level + 1
	if node.files == 0 {
		next = level
	}
	var names []string
	for name := range node.children {
		names = append(names, name)
	}
	sort.Strings(names)
	for _, name := range names {
		writeFolder(text, node.children[name], path+name+"/", next)
	}
}
