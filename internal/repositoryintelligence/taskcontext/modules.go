package taskcontext

import (
	"slices"
	"strings"

	ri "multi_agent/internal/repositoryintelligence"
)

// moduleContext returns the modules of the task's types and the modules
// the task names, then the modules around them: those they use (whose
// exposed types they may use) and those that use them (which a change may
// break).
func moduleContext(modules []ri.Module, types []Type, task string, maxModules int) ([]Module, int) {
	byName := map[string]ri.Module{}
	for _, module := range modules {
		byName[module.Name] = module
	}
	var list []Module
	listed := map[string]bool{}
	add := func(name, why string, neighbor bool) {
		module, known := byName[name]
		if !known || listed[name] {
			return
		}
		listed[name] = true
		item := Module{Name: name, BasePackage: module.BasePackage, Why: why, Exposes: module.ExposedTypes, neighbor: neighbor}
		for _, used := range module.Dependencies {
			if kinds := module.DependencyKinds[used]; len(kinds) > 0 {
				used += " (" + strings.Join(kinds, ", ") + ")"
			}
			item.Uses = append(item.Uses, used)
		}
		for _, other := range modules {
			if slices.Contains(other.Dependencies, name) {
				item.UsedBy = append(item.UsedBy, other.Name)
			}
		}
		list = append(list, item)
	}

	for _, item := range types {
		if item.Module != "" {
			add(item.Module, "holds "+simpleName(item.Name), false)
		}
	}
	words := map[string]bool{}
	for _, word := range wordPattern.FindAllString(strings.ToLower(task), -1) {
		words[word] = true
	}
	for _, module := range modules {
		if words[strings.ToLower(module.Name)] {
			add(module.Name, "named in the task", false)
		}
	}
	own := len(list)
	for _, item := range slices.Clone(list[:own]) {
		for _, used := range byName[item.Name].Dependencies {
			add(used, "used by "+item.Name, true)
		}
		for _, user := range item.UsedBy {
			add(user, "uses "+item.Name, true)
		}
	}

	dropped := 0
	if maxModules > 0 && len(list) > maxModules {
		dropped = len(list) - maxModules
		list = list[:maxModules]
	}
	return list, dropped
}
