package fixtures

import (
	"multi_agent/internal/repositoryintelligence/internal/java/parser"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// Parse turns path -> source into parsed files, as sources.Read would.
func Parse(sources map[string]string) []syntax.File {
	var files []syntax.File
	for path, source := range sources {
		files = append(files, parser.Parse(path, source))
	}
	return files
}
