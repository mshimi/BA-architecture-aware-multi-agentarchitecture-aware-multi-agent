package manager

// Project is the repository a plan is checked against when the manager
// hands the plan in (see checkFacts). cmd gives the manager an adapter on
// the tools' workspace; nil means the paths are not looked up.
type Project interface {
	// Java says whether the project is a Java or Kotlin one, whose test
	// names must be fully qualified classes (com.shop.OrderTest); a Go
	// project names test functions.
	Java() bool

	// IsFile says whether a path of the plan, relative to the project root,
	// is a file in the project now. refused is set when the path may not be
	// used at all (outside the project, in build output).
	IsFile(path string) (found bool, refused string)
}
