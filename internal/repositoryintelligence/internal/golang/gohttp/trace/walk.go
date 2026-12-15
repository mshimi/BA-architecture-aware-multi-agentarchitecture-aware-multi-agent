package trace

import (
	"multi_agent/internal/repositoryintelligence/internal/golang/flow"
)

type walk struct {
	tracer   *Tracer
	maxLevel int
	visited  map[string]bool
	steps    []Step
}

// callees adds what a function calls, in source order, and follows each
// call into the project.
func (w *walk) callees(id string, level int) {
	if level > w.maxLevel || w.visited[id] {
		return
	}
	w.visited[id] = true
	t := w.tracer

	for _, call := range t.graph.Calls(id) {
		if t.isTest(call.Target) {
			continue // e.g. a callback a test hands to a production function
		}
		switch call.Kind {
		case flow.CallLibrary:
			owner, name := flow.SplitID(call.Target)
			w.steps = append(w.steps, Step{Level: level, Kind: StepLibrary, Type: owner, Name: name, CallLine: call.Line})

		case flow.CallStatic, flow.CallDynamic:
			kind := StepCall
			if call.Kind == flow.CallDynamic {
				kind = StepDynamic
			}
			w.add(level, kind, call.Target, call.Line)
			w.callees(call.Target, level+1)

		case flow.CallInterface:
			// The interface method, then every implementation at the same
			// level: it is the same call.
			owner, name := flow.SplitID(call.Target)
			w.steps = append(w.steps, t.completeInterface(Step{Level: level, Kind: StepCall, Type: owner, Name: name, CallLine: call.Line}))
			for _, implementation := range t.graph.ImplementationsOf(call) {
				w.add(level, StepImplementation, implementation, call.Line)
				w.callees(implementation, level+1)
			}
		}
	}
}

// add appends a step for a project function.
func (w *walk) add(level int, kind, id string, line int) {
	owner, name := w.tracer.ownerAndName(id)
	if fn, found := w.tracer.graph.Func(id); found && fn.Generated && kind == StepCall {
		kind = StepGenerated
	}
	w.steps = append(w.steps, w.tracer.complete(Step{Level: level, Kind: kind, Type: owner, Name: name, CallLine: line}, id))
}

// callers adds the functions that lead to a function, and follows each of
// them up.
func (w *walk) callers(id string, level int) {
	if level > w.maxLevel || w.visited[id] {
		return
	}
	w.visited[id] = true
	t := w.tracer

	for _, ref := range t.callers[id] {
		owner, name := t.ownerAndName(ref.id)
		step := t.complete(Step{Level: level, Kind: StepCaller, Type: owner, Name: name, CallLine: ref.line, Through: ref.through}, ref.id)
		w.steps = append(w.steps, step)
		w.callers(ref.id, level+1)
	}
}
