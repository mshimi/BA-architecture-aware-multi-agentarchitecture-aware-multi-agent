package testlinks

import (
	"go/ast"
	"go/types"
	"strconv"

	"multi_agent/internal/repositoryintelligence/internal/golang/flow"
	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp/endpoints"
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// testFinder follows test functions through the code.
type testFinder struct {
	graph     *flow.CallGraph
	endpoints []endpoints.Endpoint
	maxLevel  int
	index     *Index

	mockTypes      map[string]loader.TypeDecl // qualified name -> mock type
	mockInterfaces map[string][]string        // mock type -> project interfaces it implements
}

func newTestFinder(graph *flow.CallGraph, endpoints []endpoints.Endpoint, maxLevel int, index *Index) *testFinder {
	f := &testFinder{
		graph:          graph,
		endpoints:      endpoints,
		maxLevel:       maxLevel,
		index:          index,
		mockTypes:      map[string]loader.TypeDecl{},
		mockInterfaces: map[string][]string{},
	}
	var interfaces []loader.TypeDecl
	for _, typ := range graph.Program().Types() {
		if typ.Object == nil {
			continue
		}
		if typ.Kind == "interface" {
			interfaces = append(interfaces, typ)
		} else if loader.IsMock(typ) {
			f.mockTypes[typ.QualifiedName()] = typ
		}
	}
	for name, mock := range f.mockTypes {
		for _, iface := range interfaces {
			underlying, ok := iface.Object.Type().Underlying().(*types.Interface)
			if ok && flow.Implements(mock.Object.Type(), underlying) {
				f.mockInterfaces[name] = append(f.mockInterfaces[name], iface.QualifiedName())
			}
		}
	}
	return f
}

// reached is a function found on the way, with how it was reached.
type reached struct {
	id       string
	via      string
	endpoint string
	bindings flow.Bindings // the arguments of the call into a test helper
}

// follow walks from one test level by level. Helpers in test code and
// generated code are walked at the level of their caller: they are not a
// step of the production code.
func (f *testFinder) follow(test Test, testID string) {
	mocked := f.mockedInterfaces(testID)
	linked := map[string]bool{}
	walked := map[string]bool{testID: true} // helpers, by call site

	current := []reached{{id: testID, via: ViaCall}}
	for level := 0; level <= f.maxLevel && len(current) > 0; level++ {
		var next []reached
		for i := 0; i < len(current); i++ { // current grows with helpers
			from := current[i]
			nextLevel := level + 1

			for _, target := range f.requestTargets(from.id, from.bindings) {
				f.index.addEndpointTest(target.endpoint, test)
				if nextLevel > f.maxLevel || linked[target.id] {
					continue
				}
				linked[target.id] = true
				f.link(test, target.id, nextLevel, ViaEndpoint, target.endpoint)
				next = append(next, target)
			}

			for _, call := range f.callTargets(from, mocked) {
				target := call.target
				switch {
				case f.isPassThrough(target):
					// A helper is walked once per call, with the arguments
					// of that call: send(t, "POST", "/a") and send(t, "GET", "/b").
					key := target + "@" + call.site
					if !walked[key] {
						walked[key] = true
						current = append(current, reached{id: target, via: from.via, endpoint: from.endpoint, bindings: f.bind(from, call)})
					}
				case nextLevel <= f.maxLevel && !linked[target]:
					linked[target] = true
					f.link(test, target, nextLevel, from.via, from.endpoint)
					// The arguments of the call go along, so a callback
					// parameter calls only what this path gives it.
					next = append(next, reached{id: target, via: from.via, endpoint: from.endpoint, bindings: f.bind(from, call)})
				}
			}
		}
		current = next
	}
}

func (x *Index) addEndpointTest(endpoint string, test Test) {
	for _, existing := range x.byEndpoint[endpoint] {
		if existing == test {
			return
		}
	}
	x.byEndpoint[endpoint] = append(x.byEndpoint[endpoint], test)
}

func (f *testFinder) link(test Test, id string, level int, via, endpoint string) {
	f.index.byFunc[id] = append(f.index.byFunc[id], Link{Test: test, Level: level, Via: via, Endpoint: endpoint})
}

// callTargets returns the project functions a function calls. Calls of an
// interface the test mocks are not followed: the mock runs, not the real
// code. Mocks themselves are never entered.
func (f *testFinder) callTargets(from reached, mocked map[string]bool) []callTarget {
	var targets []callTarget
	dynamicDone := map[*ast.CallExpr]bool{}
	for _, call := range f.graph.Calls(from.id) {
		site := ""
		if call.Node != nil {
			site = strconv.Itoa(int(call.Node.Pos()))
		}
		switch call.Kind {
		case flow.CallDynamic:
			// A call through a function value: with the arguments of this
			// path, only the function given here.
			if call.Node == nil || dynamicDone[call.Node] {
				continue
			}
			dynamicDone[call.Node] = true
			for _, target := range f.dynamicTargets(from, call) {
				if !f.isMockFunc(target) {
					targets = append(targets, callTarget{target: target, call: call, site: site})
				}
			}
		case flow.CallStatic:
			if !f.isMockFunc(call.Target) {
				targets = append(targets, callTarget{target: call.Target, call: call, site: site})
			}
		case flow.CallInterface:
			owner, _ := flow.SplitID(call.Target)
			if mocked[owner] {
				continue
			}
			for _, implementation := range f.graph.ImplementationsOf(call) {
				targets = append(targets, callTarget{target: implementation, call: call, site: site})
			}
		}
	}
	return targets
}

// callTarget is a function a call reaches, with the call.
type callTarget struct {
	target string
	call   flow.Call
	site   string // where the call is written, to tell calls apart
}

// dynamicTargets resolves a call through a function value under the
// bindings of the path; without bindings it is every function the value
// can hold.
func (f *testFinder) dynamicTargets(from reached, call flow.Call) []string {
	fn, found := f.graph.Func(from.id)
	if !found {
		return nil
	}
	var targets []string
	for _, target := range f.graph.Values().FuncsIn(fn.Pkg, call.Node.Fun, from.bindings) {
		if target != from.id {
			targets = append(targets, target)
		}
	}
	return targets
}

// bind gives the parameters of a helper the arguments of the call.
func (f *testFinder) bind(from reached, call callTarget) flow.Bindings {
	caller, found := f.graph.Func(from.id)
	target, foundTarget := f.graph.Func(call.target)
	if !found || !foundTarget || call.call.Node == nil {
		return nil
	}
	return flow.Bind(target, call.call.Node, caller.Pkg, from.bindings)
}

// isPassThrough is true for code that is walked without counting as a
// level: test code (test files and test helper packages like
// internal/httptest or common/tests) and generated code (gRPC clients,
// protobuf getters).
func (f *testFinder) isPassThrough(id string) bool {
	fn, found := f.graph.Func(id)
	if !found {
		return false
	}
	return fn.Test || fn.Generated || fn.Helper
}
