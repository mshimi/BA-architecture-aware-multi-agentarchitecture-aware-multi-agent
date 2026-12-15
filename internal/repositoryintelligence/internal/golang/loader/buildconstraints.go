package loader

import (
	"go/ast"
	"go/build/constraint"
	"path"
	"strings"
)

// The analysis reads a project as it is built for a Linux server on amd64,
// the usual target of a Go backend. Files for other systems are left out.
const (
	targetOS   = "linux"
	targetArch = "amd64"
)

// knownOS and knownArch are the values the go command treats as system and
// architecture names, in build tags and in file names like x_windows.go.
var knownOS = map[string]bool{
	"aix": true, "android": true, "darwin": true, "dragonfly": true, "freebsd": true,
	"hurd": true, "illumos": true, "ios": true, "js": true, "linux": true, "nacl": true,
	"netbsd": true, "openbsd": true, "plan9": true, "solaris": true, "wasip1": true,
	"windows": true, "zos": true,
}

var knownArch = map[string]bool{
	"386": true, "amd64": true, "arm": true, "arm64": true, "loong64": true, "mips": true,
	"mipsle": true, "mips64": true, "mips64le": true, "ppc64": true, "ppc64le": true,
	"riscv64": true, "s390x": true, "wasm": true,
}

// fileNameMatches applies the file name rule: x_windows.go, x_arm64.go and
// x_windows_arm64.go are built only for that system or architecture.
func fileNameMatches(name string) bool {
	base := strings.TrimSuffix(path.Base(name), ".go")
	base = strings.TrimSuffix(base, "_test")
	parts := strings.Split(base, "_")
	if len(parts) < 2 {
		return true
	}
	last := parts[len(parts)-1]
	if knownArch[last] {
		if last != targetArch {
			return false
		}
		if len(parts) >= 3 && knownOS[parts[len(parts)-2]] {
			return parts[len(parts)-2] == targetOS
		}
		return true
	}
	if knownOS[last] {
		return last == targetOS
	}
	return true
}

// buildConstraintsMatch evaluates the //go:build (or old // +build) lines
// at the top of a file.
//
// System and architecture tags are true only for the target. "ignore",
// "tools" and "generate" are false: by convention they mark files that are never built
// (generators, and files that only pin tool versions). Every other
// tag, e.g. "integration", is true, because such files hold real code and
// tests of the project.
func buildConstraintsMatch(file *ast.File) bool {
	for _, group := range file.Comments {
		if group.Pos() >= file.Package {
			break // constraints must come before the package clause
		}
		for _, comment := range group.List {
			if !constraint.IsGoBuild(comment.Text) && !constraint.IsPlusBuild(comment.Text) {
				continue
			}
			expression, err := constraint.Parse(comment.Text)
			if err != nil {
				continue
			}
			if !expression.Eval(tagIsSet) {
				return false
			}
		}
	}
	return true
}

func tagIsSet(tag string) bool {
	switch {
	case tag == "ignore" || tag == "tools" || tag == "generate":
		return false
	case knownOS[tag]:
		return tag == targetOS
	case knownArch[tag]:
		return tag == targetArch
	case tag == "unix":
		return true // Linux is a Unix system
	}
	return true // cgo, gc, go1.x and the project's own tags
}
