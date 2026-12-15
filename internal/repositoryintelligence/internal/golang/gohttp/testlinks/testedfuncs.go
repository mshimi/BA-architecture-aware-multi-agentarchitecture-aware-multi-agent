package testlinks

import (
	"sort"
)

// TestedFuncs returns every production function some test reaches, sorted.
func (x *Index) TestedFuncs() []string {
	var ids []string
	for id := range x.byFunc {
		ids = append(ids, id)
	}
	sort.Strings(ids)
	return ids
}
