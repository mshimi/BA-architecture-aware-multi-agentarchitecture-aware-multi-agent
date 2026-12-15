package events

import (
	"sort"
)

// SortRefs sorts by type and method, so the same project always gives the
// same trace, whatever the order of the files.
func SortRefs(refs []MethodRef) {
	sort.Slice(refs, func(i, j int) bool {
		if refs[i].Type != refs[j].Type {
			return refs[i].Type < refs[j].Type
		}
		return refs[i].Method < refs[j].Method
	})
}
