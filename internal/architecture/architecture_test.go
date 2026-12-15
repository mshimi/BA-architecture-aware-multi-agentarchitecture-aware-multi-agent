package architecture

import (
	"os/exec"
	"slices"
	"strings"
	"testing"
)

// TestImportsFollowTheRules reads the imports of every package of the
// program with go list and compares them with allowed.
func TestImportsFollowTheRules(t *testing.T) {
	packages := listPackages(t)
	for _, pkg := range packages {
		if pkg.exempt() {
			continue
		}
		rules, known := allowed[pkg.path]
		if !known {
			t.Errorf("%s is not in the rules: add it to allowed in rules.go", pkg.path)
			continue
		}
		for _, imported := range pkg.imports {
			if !slices.Contains(rules, imported) {
				t.Errorf("%s imports %s, which the rules do not allow", pkg.path, imported)
			}
		}
	}
	for path := range allowed {
		found := slices.ContainsFunc(packages, func(pkg listedPackage) bool { return pkg.path == path })
		if !found {
			t.Errorf("the rules name %s, but there is no such package", path)
		}
	}
}

// listedPackage is one package of the program with the packages of the
// program it imports, in its code and in its tests.
type listedPackage struct {
	path    string
	imports []string
}

// exempt says whether the rules leave a package alone: cmd wires everything,
// and the Repository Intelligence's internal folders are the compiler's.
func (pkg listedPackage) exempt() bool {
	return strings.HasPrefix(pkg.path, "cmd/") || insideRepositoryIntelligence(pkg.path)
}

func insideRepositoryIntelligence(path string) bool {
	return strings.HasPrefix(path, "internal/repositoryintelligence/internal/")
}

// listPackages runs go list over the whole program. Every line is one
// package: its path, then its imports, test imports and external test
// imports, separated by "|".
func listPackages(t *testing.T) []listedPackage {
	t.Helper()
	format := "{{.ImportPath}}|{{join .Imports \" \"}}|{{join .TestImports \" \"}}|{{join .XTestImports \" \"}}"
	command := exec.Command("go", "list", "-f", format, "./...")
	command.Dir = "../.."
	output, err := command.Output()
	if err != nil {
		t.Fatalf("go list: %v", err)
	}
	var packages []listedPackage
	for _, line := range strings.Split(strings.TrimSpace(string(output)), "\n") {
		parts := strings.Split(strings.TrimSpace(line), "|")
		if len(parts) != 4 {
			t.Fatalf("unexpected go list line: %q", line)
		}
		pkg := listedPackage{path: strings.TrimPrefix(parts[0], module)}
		for _, imported := range strings.Fields(parts[1] + " " + parts[2] + " " + parts[3]) {
			if !strings.HasPrefix(imported, module) {
				continue
			}
			imported = strings.TrimPrefix(imported, module)
			// A package's external tests import the package itself.
			if imported == pkg.path || insideRepositoryIntelligence(imported) {
				continue
			}
			if !slices.Contains(pkg.imports, imported) {
				pkg.imports = append(pkg.imports, imported)
			}
		}
		packages = append(packages, pkg)
	}
	return packages
}
