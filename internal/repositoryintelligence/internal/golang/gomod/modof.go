package gomod

import (
	"strings"
)

// ModOf returns the module a file or folder (relative to the root) belongs
// to: the one with the longest matching folder.
func (p Project) ModOf(relative string) (Mod, bool) {
	var best Mod
	found := false
	for _, mod := range p.Mods {
		if mod.Dir == "." || relative == mod.Dir || strings.HasPrefix(relative, mod.Dir+"/") {
			if !found || len(mod.Dir) > len(best.Dir) {
				best = mod
				found = true
			}
		}
	}
	return best, found
}
