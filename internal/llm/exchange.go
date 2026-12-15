package llm

import (
	"context"
	"time"
)

// Exchange is one HTTP request to a provider and its answer, byte for byte
// as they were sent and received. The headers are left out: they hold the
// API key.
type Exchange struct {
	Provider string
	URL      string
	Task     string // the agent task the call belongs to, see WithTask
	Attempt  int    // 1 for the first try; a busy provider is asked again
	Status   int    // the HTTP status; 0 when there was no answer
	Request  []byte // the JSON body that was sent
	Response []byte // the body of the answer; empty when there was none
	Error    string // what went wrong, when something did
	Started  time.Time
	Duration time.Duration
}

type exchangeObserverKey struct{}
type taskKey struct{}

// WithExchanges returns a context whose model calls report every HTTP
// exchange to observe, e.g. to save the raw requests of a run. observe may
// be called from several goroutines at once.
func WithExchanges(ctx context.Context, observe func(Exchange)) context.Context {
	return context.WithValue(ctx, exchangeObserverKey{}, observe)
}

// WithTask returns a context whose model calls belong to an agent task, so
// an exchange can be traced back to it.
func WithTask(ctx context.Context, taskID string) context.Context {
	return context.WithValue(ctx, taskKey{}, taskID)
}

// report gives an exchange to the observer of the context, if it has one.
func report(ctx context.Context, exchange Exchange) {
	observe, ok := ctx.Value(exchangeObserverKey{}).(func(Exchange))
	if !ok || observe == nil {
		return
	}
	exchange.Task, _ = ctx.Value(taskKey{}).(string)
	observe(exchange)
}
