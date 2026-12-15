package parser

import (
	"os"

	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// byteOrderMark is the UTF-8 encoding of U+FEFF, which some editors put at
// the start of a file.
const byteOrderMark = "\xef\xbb\xbf"

// ReadFile reads and parses one .java file.
func ReadFile(path string) (syntax.File, error) {
	data, err := os.ReadFile(path)
	if err != nil {
		return syntax.File{}, err
	}
	return Parse(path, string(data)), nil
}
