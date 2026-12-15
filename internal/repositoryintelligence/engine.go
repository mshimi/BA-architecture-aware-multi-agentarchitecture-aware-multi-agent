package repositoryintelligence

import (
	"sync"

	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp"
	"multi_agent/internal/repositoryintelligence/internal/golang/gomodules"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith"
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Compile-time check: engine must implement the full API.
var _ RepositoryIntelligence = (*engine)(nil)

// engine is the implementation behind the RepositoryIntelligence interface.
// It is unexported; other packages only see the interface.
type engine struct {
	projectPath string

	// analyzers are all known technology analyzers. Initialize picks the
	// first one that supports the project.
	analyzers []model.Analyzer

	// mutex guards everything below: an analysis replaces the knowledge
	// while questions may be asked from other tasks. Questions read, the
	// lifecycle writes.
	mutex sync.RWMutex

	// Set by Initialize.
	analyzer   model.Analyzer  // the chosen analyzer
	knowledge  model.Knowledge // what the analyzer extracted
	snapshotID string
	state      State
	message    string
	stale      bool // files changed since the analysis (FilesChanged)
}

// New creates the Repository Intelligence for a project.
func New(projectPath string) RepositoryIntelligence {
	return &engine{
		projectPath: projectPath,
		analyzers:   defaultAnalyzers(),
		state:       StateInitializing,
	}
}

// defaultAnalyzers lists the technology analyzers this build knows about.
// The order matters: the first analyzer that supports a project wins, so
// the more specific ones come first. A Spring Boot project with modules is
// a modulith; without modules it falls through to the monolith analyzer.
// The same holds for Go.
func defaultAnalyzers() []model.Analyzer {
	return []model.Analyzer{
		springmodulith.New(),
		springboot.New(),
		gomodules.New(),
		gohttp.New(),
	}
}
