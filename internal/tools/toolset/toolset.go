// Package toolset puts all tools of a project into one catalog.
package toolset

import (
	ri "multi_agent/internal/repositoryintelligence"
	"multi_agent/internal/tools"
	"multi_agent/internal/tools/build"
	"multi_agent/internal/tools/filesystem"
	"multi_agent/internal/tools/git"
	"multi_agent/internal/tools/intelligence"
	"multi_agent/internal/tools/search"
	"multi_agent/internal/tools/shell"
	"multi_agent/internal/tools/testing"
)

// ForProject builds the catalog with all tools for a project:
//
//   - list_files, read_file (filesystem), search_code (search),
//     git_status, git_diff (git): read;
//   - apply_patch, move_file, delete_file (filesystem): write;
//   - build_validate (build), run_tests (testing), run_command (shell):
//     execute;
//   - the Repository Intelligence tools (intelligence) on the given
//     Repository Intelligence, which must be initialized.
//
// A tool that changes files tells the Repository Intelligence
// (FilesChanged), and the next question to it analyzes the project again
// (Synchronize). The caller gives the same Repository Intelligence to what
// else asks it, e.g. the prepared contexts, so they all see the changes.
func ForProject(workspace *tools.Workspace, repo ri.RepositoryIntelligence) *tools.Catalog {
	return catalogFor(workspace, repo)
}

// catalogFor builds the catalog on a workspace and a Repository
// Intelligence. Both may be nil when only the tools' definitions and limits
// are read (see Definitions): describing a tool does not touch the project.
func catalogFor(workspace *tools.Workspace, repo ri.RepositoryIntelligence) *tools.Catalog {
	var afterChange func()
	if repo != nil {
		afterChange = repo.FilesChanged
	}
	catalog := tools.NewCatalog(
		filesystem.ListFiles{Workspace: workspace},
		filesystem.ReadFile{Workspace: workspace},
		filesystem.ApplyPatch{Workspace: workspace, AfterChange: afterChange},
		filesystem.MoveFile{Workspace: workspace, AfterChange: afterChange},
		filesystem.DeleteFile{Workspace: workspace, AfterChange: afterChange},
		search.Code{Workspace: workspace},
		git.Status{Workspace: workspace},
		git.Diff{Workspace: workspace},
		build.Validate{Workspace: workspace},
		testing.RunTests{Workspace: workspace},
		shell.RunCommand{Workspace: workspace, AfterChange: afterChange},
	)
	for _, tool := range intelligence.Tools(repo) {
		catalog.Register(tool)
	}
	return catalog
}
