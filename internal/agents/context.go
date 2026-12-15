package agents

import (
	"context"

	ri "multi_agent/internal/repositoryintelligence"
	"multi_agent/internal/repositoryintelligence/taskcontext"
)

// ContextProvider prepares the facts about the repository for a task
// before an agent starts it (Prepared Context Mode, blueprint §44). The
// baseline of the experiment has none.
type ContextProvider interface {
	Prepare(ctx context.Context, role, task string) PreparedContext
}

// PreparedContext is the context of one task, kept unchanged in the run
// for the experiment (research plan §51): what the agent got, and how big
// it was.
type PreparedContext struct {
	Text       string
	Tokens     int    // estimated size of Text
	Dropped    int    // items the context budget left out
	SnapshotID string // the analyzed state of the repository
	Error      string // why no context could be built; the agent starts without it
}

// RepositoryContext prepares contexts with the Repository Intelligence. It
// is the same one the tools ask, and it analyzes the project again when
// files changed, so a context built after a coder changed files sees the
// changes.
type RepositoryContext struct {
	Repo   ri.RepositoryIntelligence
	Budget taskcontext.Budget

	// QuestionsFor is the role whose context ends with the ri_ questions
	// that fit the task (taskcontext.Questions): the role that explores
	// the repository before it plans. Empty: nobody's.
	QuestionsFor string
}

// Prepare builds the context of a task for a role.
func (r RepositoryContext) Prepare(ctx context.Context, role, task string) PreparedContext {
	if _, err := r.Repo.Synchronize(ctx); err != nil {
		return PreparedContext{Error: err.Error()}
	}
	built, err := taskcontext.Build(ctx, r.Repo, taskcontext.Request{Task: task, Role: role}, r.Budget)
	if err != nil {
		return PreparedContext{Error: err.Error()}
	}
	text, tokens := built.Render(), built.Tokens
	if role != "" && role == r.QuestionsFor {
		questions := taskcontext.Questions(built, task)
		text += "\n" + questions
		tokens += len(questions) / 4 // the same estimate as the context's
	}
	return PreparedContext{Text: text, Tokens: tokens, Dropped: built.Dropped, SnapshotID: built.SnapshotID}
}
