package syntax

import (
	"strings"
)

// Values turns the raw arguments of an annotation into a map from name to
// values:
//
//	type = Type.OPEN, allowedDependencies = {"shared", "order"}
//	-> type: [Type.OPEN], allowedDependencies: [shared order]
//
// A single unnamed argument is stored under "value". Quotes are removed.
func (a Annotation) Values() map[string][]string {
	arguments := map[string][]string{}
	for name, raw := range a.RawValues() {
		values := []string{} // not nil: "allowedDependencies = {}" is declared but empty
		for _, item := range raw {
			if item = strings.Trim(item, `"`); item != "" {
				values = append(values, item)
			}
		}
		arguments[name] = values
	}
	return arguments
}
