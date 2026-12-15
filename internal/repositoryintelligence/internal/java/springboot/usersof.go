package springboot

import (
	"sort"

	"multi_agent/internal/repositoryintelligence/internal/java/references"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// UsersOf returns the types that use a type, the test classes included:
// one TypeUse per using type, where its first use is written (usually the
// import). Production types come first, then tests, each sorted by name.
func (c *Code) UsersOf(typeName string) ([]model.TypeUse, error) {
	tests, err := c.testFilesOnce()
	if err != nil {
		return nil, err
	}
	isTest := map[string]bool{}
	for _, file := range tests {
		isTest[file.Path] = true
	}

	var all []syntax.File
	all = append(all, c.files...)
	all = append(all, tests...)
	var uses []model.TypeUse
	for _, reference := range references.Find(all) {
		if reference.To == typeName {
			uses = append(uses, model.TypeUse{From: reference.From, File: reference.File, Line: reference.Line, Test: isTest[reference.File]})
		}
	}
	sort.Slice(uses, func(a, b int) bool {
		if uses[a].Test != uses[b].Test {
			return !uses[a].Test
		}
		return uses[a].From < uses[b].From
	})
	return uses, nil
}
