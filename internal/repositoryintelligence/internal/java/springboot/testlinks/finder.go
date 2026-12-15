package testlinks

import (
	"strconv"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/callgraph"
	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/endpoints"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/events"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// mockAnnotations mark fields that hold a test double. Calls on them stub
// or verify the double; they do not test the real method.
var mockAnnotations = map[string]bool{
	"Mock":           true,
	"MockBean":       true,
	"MockitoBean":    true,
	"Spy":            true,
	"SpyBean":        true,
	"MockitoSpyBean": true,
}

// testFinder follows test methods through the code.
type testFinder struct {
	graph      *callgraph.CallGraph
	production map[string]bool
	endpoints  []endpoints.Endpoint
	maxLevel   int
	index      *Index
	listeners  map[string][]events.MethodRef // event type -> methods that handle it
}

// reached is a method found on the way from a test.
type reached struct {
	typeName string
	method   string
	level    int
	via      string
	endpoint string

	// context is set for test code (helpers): the arguments of the call
	// that entered it, so a helper send(url) sends what this call gives.
	context *callContext
	site    string // the call that entered a helper, to walk it once per call

	// startLine picks one overload when the call decides it; 0 for all.
	startLine int
}

// callContext is where an expression is written: the method, and for a
// helper the arguments of the call that entered it.
type callContext struct {
	typeName string
	method   syntax.Method
	bindings map[string]boundArgument // parameter name -> argument
}

// boundArgument is an argument as written, with the context of the caller
// it is written in.
type boundArgument struct {
	text    string
	context *callContext
}

// follow walks from one test method through the calls it makes. Test code
// (the test class, helpers in other test classes) is walked at the level of
// its caller and is read for HTTP requests, with the arguments of each call.
func (f *testFinder) follow(test Test, typ syntax.Type, method syntax.Method) {
	mocks := mockFields(typ)
	mocked := map[string]bool{}
	for _, field := range typ.Fields {
		if mocks[field.Name] {
			mocked[f.graph.ResolveType(typ.QualifiedName, field.Type)] = true
		}
	}

	start := reached{typeName: typ.QualifiedName, method: method.Name, level: 1, via: ViaCall,
		context: &callContext{typeName: typ.QualifiedName, method: method}}
	queue := []reached{start}
	seen := map[string]bool{}
	first := true
	for len(queue) > 0 {
		next := queue[0]
		queue = queue[1:]

		key := next.typeName + "." + next.method + "@" + next.site + "#" + strconv.Itoa(next.startLine)
		if seen[key] || next.level > f.maxLevel {
			continue
		}
		seen[key] = true

		isProduction := f.production[next.typeName] && !first
		if isProduction && !f.graph.IsImplicit(next.typeName, next.method) {
			// Record accessors and Lombok methods are not code of the
			// project; they are walked through but not linked.
			f.index.byMethod[next.typeName+"."+next.method] = append(f.index.byMethod[next.typeName+"."+next.method], Link{
				Test: test, Level: next.level, Via: next.via, Endpoint: next.endpoint,
			})
		}
		childLevel := next.level + 1
		if !isProduction {
			childLevel = next.level // test code is not a level of its own
		}
		if next.context != nil {
			queue = append(queue, f.requestsIn(next.context, next.level)...)
		}
		queue = append(queue, f.callsOf(next, childLevel, mocked, mocks, first)...)
		first = false
	}
}

// callsOf returns the methods a reached method calls, and the
// implementations of the interface methods it calls. Calls on mocked types
// are left out; on the test method itself, so are calls on its mock fields.
// A call into test code carries its arguments along.
func (f *testFinder) callsOf(from reached, level int, mocked map[string]bool, mockFieldNames map[string]bool, isTest bool) []reached {
	var result []reached
	var methods []syntax.Method
	for _, method := range f.graph.MethodsNamed(from.typeName, from.method) {
		if from.startLine == 0 || method.StartLine == from.startLine {
			methods = append(methods, method)
		}
	}
	if from.context != nil {
		methods = []syntax.Method{from.context.method}
	}
	for _, method := range methods {
		publishes := events.Publishes(method) || (!f.production[from.typeName] && f.publishesWithScenario(from.typeName, method))
		for _, call := range method.Calls {
			if isTest && mockFieldNames[call.Receiver] {
				continue // a test double is stubbed or verified, not tested
			}
			if call.Kind == syntax.CallNew && publishes {
				// An event: its listeners run as part of the same call.
				result = append(result, f.listenersOf(from, call, level)...)
				continue
			}
			target, found := f.graph.Resolve(from.typeName, method, call)
			if !found || !target.Declared || mocked[target.Type] {
				continue
			}
			targets := append([]string{target.Type}, f.graph.Overriders(target.Type, target.Method)...)
			for _, targetType := range targets {
				step := reached{typeName: targetType, method: target.Method, level: level, via: from.via, endpoint: from.endpoint,
					startLine: f.graph.SelectOverload(targetType, target.Method, from.typeName, method, call)}
				if !f.production[targetType] {
					step.context = f.enter(from, method, targetType, target.Method, call)
					step.site = from.typeName + "." + from.method + ":" + strconv.Itoa(call.Line)
				}
				result = append(result, step)
			}
		}
	}
	return result
}

// listenersOf returns the listeners of an event created next to a
// publishing call, as the tracer finds them (see walk.event). They share
// the level of the call.
func (f *testFinder) listenersOf(from reached, created syntax.Call, level int) []reached {
	eventType := f.graph.ResolveType(from.typeName, created.Name)
	if eventType == "" {
		return nil
	}
	var result []reached
	for _, handledType := range f.graph.TypeAndSupertypes(eventType) {
		for _, handler := range f.listeners[handledType] {
			result = append(result, reached{typeName: handler.Type, method: handler.Method, level: level,
				via: from.via, endpoint: from.endpoint, startLine: handler.StartLine})
		}
	}
	return result
}

// publishesWithScenario is true when test code publishes an event with
// Spring Modulith's Scenario: scenario.publish(new OrderCreated(...)).
func (f *testFinder) publishesWithScenario(typeName string, method syntax.Method) bool {
	for _, call := range method.Calls {
		if call.Name != "publish" || call.Receiver == "" {
			continue
		}
		written := f.graph.WrittenType(typeName, method, call.Receiver, call.Line)
		if written == "Scenario" || strings.HasSuffix(written, ".Scenario") {
			return true
		}
	}
	return false
}

// enter builds the context of a call into test code: the parameters of
// the called method get the arguments of the call.
func (f *testFinder) enter(from reached, caller syntax.Method, typeName, methodName string, call syntax.Call) *callContext {
	callerContext := from.context
	if callerContext == nil {
		callerContext = &callContext{typeName: from.typeName, method: caller}
	}
	methods := f.graph.MethodsNamed(typeName, methodName)
	if len(methods) == 0 {
		return nil
	}
	chosen := methods[0]
	for _, method := range methods {
		if len(method.Params()) == len(call.Arguments) {
			chosen = method // the overload that takes this many arguments
			break
		}
	}
	context := &callContext{typeName: typeName, method: chosen, bindings: map[string]boundArgument{}}
	for i, param := range chosen.Params() {
		if i < len(call.Arguments) {
			context.bindings[param.Name] = boundArgument{text: call.Arguments[i], context: callerContext}
		}
	}
	return context
}

// mockFields returns the names of the fields that hold test doubles.
func mockFields(typ syntax.Type) map[string]bool {
	mocks := map[string]bool{}
	for _, field := range typ.Fields {
		for _, annotation := range field.Annotations {
			if mockAnnotations[lexical.LastPart(annotation.Name)] {
				mocks[field.Name] = true
			}
		}
	}
	return mocks
}
