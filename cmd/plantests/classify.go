package main

import (
	"os/exec"
	"path"
	"regexp"
	"strings"
)

// How much of the application a test class starts.
const (
	kindApp     = "app"     // the application context or a module of it, with JPA: @SpringBootTest, @ApplicationModuleTest
	kindSlice   = "slice"   // a Spring slice without the repositories: @WebMvcTest, @WebSliceTest, @SpringJUnitConfig
	kindPlain   = "plain"   // no Spring context (ModularityTests, unit tests)
	kindUnknown = "unknown" // no test class of that name at the pinned commit
)

var (
	appAnnotations   = regexp.MustCompile(`(?m)^\s*@(SpringBootTest|ApplicationModuleTest|DataJpaTest|JdbcTest)\b`)
	sliceAnnotations = regexp.MustCompile(`(?m)^\s*@(WebMvcTest|WebSliceTest|SpringJUnitConfig|WebFluxTest)\b`)
	extendsClause    = regexp.MustCompile(`\bclass\s+\w+(?:<[^>]*>)?\s+extends\s+(\w+)`)
)

// classifier reads the test classes of the project under test at its pinned
// commit, with git, so the working tree may be anywhere.
type classifier struct {
	repo, commit string
	paths        map[string][]string // simple name → paths under src/test/java
	kinds        map[string]string
}

func newClassifier(repo, commit string) (*classifier, error) {
	out, err := exec.Command("git", "-C", repo, "ls-tree", "-r", "--name-only", commit, "--", "src/test/java").Output()
	if err != nil {
		return nil, err
	}
	c := &classifier{repo: repo, commit: commit, paths: map[string][]string{}, kinds: map[string]string{}}
	for _, p := range strings.Split(strings.TrimSpace(string(out)), "\n") {
		if strings.HasSuffix(p, ".java") {
			simple := strings.TrimSuffix(path.Base(p), ".java")
			c.paths[simple] = append(c.paths[simple], p)
		}
	}
	return c, nil
}

// kind is the strongest kind among the classes of that simple name, following
// one superclass.
func (c *classifier) kind(simple string) string {
	if k, ok := c.kinds[simple]; ok {
		return k
	}
	k := c.classify(simple, 1)
	c.kinds[simple] = k
	return k
}

func (c *classifier) classify(simple string, depth int) string {
	paths := c.paths[simple]
	if len(paths) == 0 {
		return kindUnknown
	}
	best := kindPlain
	for _, p := range paths {
		source := c.show(p)
		switch {
		case appAnnotations.MatchString(source):
			return kindApp
		case sliceAnnotations.MatchString(source):
			best = kindSlice
		case depth > 0:
			if m := extendsClause.FindStringSubmatch(source); m != nil {
				if parent := c.classify(m[1], depth-1); parent == kindApp {
					return kindApp
				} else if parent == kindSlice {
					best = kindSlice
				}
			}
		}
	}
	return best
}

func (c *classifier) show(p string) string {
	out, err := exec.Command("git", "-C", c.repo, "show", c.commit+":"+p).Output()
	if err != nil {
		return ""
	}
	return string(out)
}
