package properties

import (
	"strings"
)

// ValueInProperties returns the value of a key in a .properties file.
func ValueInProperties(text, key string) (string, bool) {
	for _, line := range strings.Split(text, "\n") {
		line = strings.TrimSpace(line)
		if line == "" || strings.HasPrefix(line, "#") || strings.HasPrefix(line, "!") {
			continue
		}
		separator := strings.IndexAny(line, "=:")
		if separator == -1 {
			continue
		}
		if strings.TrimSpace(line[:separator]) == key {
			return strings.TrimSpace(line[separator+1:]), true
		}
	}
	return "", false
}
