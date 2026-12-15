package trace

import (
	"fmt"

	"multi_agent/internal/repositoryintelligence/internal/java/springboot/events"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// walk collects the steps of one direction of a trace.
type walk struct {
	tracer   *Tracer
	maxLevel int
	visited  map[string]bool // "Type.method" already expanded
	steps    []Step
}

func (w *walk) add(step Step) {
	w.steps = append(w.steps, w.tracer.complete(step))
}

// callees adds what a method calls, in source order, and follows each call.
// A call names a method but not its overload, so all methods with that
// name are followed.
func (w *walk) callees(typeName, methodName string, level int) {
	w.calleesOf(typeName, methodName, 0, level)
}

// calleesOf is callees for one overload when startLine is set (a listener
// is known exactly), or for every method with the name when it is 0.
func (w *walk) calleesOf(typeName, methodName string, startLine, level int) {
	key := fmt.Sprintf("%s.%s@%d", typeName, methodName, startLine)
	if level > w.maxLevel || w.visited[key] {
		return
	}
	w.visited[key] = true
	graph := w.tracer.graph

	for _, method := range graph.MethodsNamed(typeName, methodName) {
		if startLine != 0 && method.StartLine != startLine {
			continue // another overload
		}
		publishes := events.Publishes(method)

		for _, call := range method.Calls {
			if call.Kind == syntax.CallNew {
				if publishes {
					w.event(typeName, call, level)
				}
				continue
			}

			target, found := graph.Resolve(typeName, method, call)
			if !found {
				// jdbc.query(...) on a JdbcTemplate field: shown, not followed.
				if library := graph.LibraryReceiver(typeName, method, call); library != "" {
					w.add(Step{Level: level, Kind: StepLibrary, Type: library, Name: call.Name, CallLine: call.Line})
				}
				continue
			}
			if !target.Declared {
				w.add(Step{Level: level, Kind: w.tracer.undeclaredKind(target.Type), Type: target.Type, Name: target.Method, CallLine: call.Line})
				continue
			}

			kind := StepCall
			if graph.IsImplicit(target.Type, target.Method) {
				kind = StepGenerated // a record accessor or a Lombok method
			}
			w.add(Step{Level: level, Kind: kind, Type: target.Type, Name: target.Method, CallLine: call.Line, StartLine: target.StartLine})
			w.calleesOf(target.Type, target.Method, target.StartLine, level+1)

			// An interface (or overridden) method: go on into the classes
			// that implement it. Same level: it is the same call.
			for _, implementation := range graph.Overriders(target.Type, target.Method) {
				overload := graph.SelectOverload(implementation, target.Method, typeName, method, call)
				w.add(Step{Level: level, Kind: StepImplementation, Type: implementation, Name: target.Method, CallLine: call.Line, StartLine: overload})
				w.calleesOf(implementation, target.Method, overload, level+1)
			}
		}
	}
}

// event adds an event created next to a publishing call, if some listener
// handles it, and follows those listeners. A listener of a supertype of the
// event handles it too: onCart(CartEvent e) receives CartEvent.ItemAdded.
func (w *walk) event(typeName string, created syntax.Call, level int) {
	graph := w.tracer.graph
	eventType := graph.ResolveType(typeName, created.Name)
	if eventType == "" {
		return
	}

	var handlers []events.MethodRef
	for _, handledType := range graph.TypeAndSupertypes(eventType) {
		handlers = append(handlers, w.tracer.listeners[handledType]...)
	}
	if len(handlers) == 0 {
		return
	}

	w.add(Step{Level: level, Kind: StepEvent, Type: eventType, Name: created.Name, CallLine: created.Line})
	for _, handler := range handlers {
		// The listener is known exactly, so only its own overload is followed.
		w.add(Step{Level: level, Kind: StepListener, Type: handler.Type, Name: handler.Method, StartLine: handler.StartLine})
		w.calleesOf(handler.Type, handler.Method, handler.StartLine, level+1)
	}
}

// callers adds the methods that lead to a method, and follows each of them up.
func (w *walk) callers(typeName, methodName string, level int) {
	key := typeName + "." + methodName
	if level > w.maxLevel || w.visited[key] {
		return
	}
	w.visited[key] = true

	for _, caller := range w.tracer.callersOf(typeName, methodName) {
		caller.Level = level
		w.add(caller)
		w.callers(caller.Type, caller.Name, level+1)
	}
	for _, reason := range w.tracer.frameworkReasons(typeName, methodName) {
		w.add(Step{Level: level, Kind: StepFramework, Name: reason})
	}
}
