package properties

import (
	"strings"
)

type yamlKey struct {
	name   string
	indent int
}

// ValueInYAML returns the value of a dotted key in a YAML file. It
// understands nested keys ("spring:\n  modulith:\n    x: y") and keys
// written with dots ("spring.modulith.x: y").
func ValueInYAML(text, key string) (string, bool) {
	var parents []yamlKey
	for _, line := range strings.Split(text, "\n") {
		trimmed := strings.TrimSpace(line)
		if trimmed == "" || strings.HasPrefix(trimmed, "#") {
			continue
		}
		if trimmed == "---" { // a new document starts
			parents = nil
			continue
		}
		name, value, found := strings.Cut(trimmed, ":")
		if !found {
			continue
		}
		indent := len(line) - len(strings.TrimLeft(line, " "))
		for len(parents) > 0 && parents[len(parents)-1].indent >= indent {
			parents = parents[:len(parents)-1]
		}
		fullName := strings.TrimSpace(name)
		if len(parents) > 0 {
			var names []string
			for _, parent := range parents {
				names = append(names, parent.name)
			}
			fullName = strings.Join(names, ".") + "." + fullName
		}
		value, _, _ = strings.Cut(value, " #") // drop a comment at the end
		value = strings.Trim(strings.TrimSpace(value), `"'`)
		if value == "" {
			parents = append(parents, yamlKey{name: strings.TrimSpace(name), indent: indent})
			continue
		}
		if fullName == key {
			return value, true
		}
	}
	return "", false
}
