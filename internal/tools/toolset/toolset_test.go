package toolset

import (
	"reflect"
	"sort"
	"strings"
	"testing"

	"multi_agent/internal/tools"
	"multi_agent/internal/tools/toolstest"
)

func TestCatalogContainsGeneralTools(t *testing.T) {
	want := map[string]tools.Capability{
		"list_files": tools.CapabilityRead, "read_file": tools.CapabilityRead,
		"search_code": tools.CapabilityRead, "git_status": tools.CapabilityRead,
		"git_diff":    tools.CapabilityRead,
		"apply_patch": tools.CapabilityWrite, "move_file": tools.CapabilityWrite,
		"delete_file":    tools.CapabilityWrite,
		"build_validate": tools.CapabilityExecute, "run_tests": tools.CapabilityExecute,
		"run_command": tools.CapabilityExecute,
	}
	catalog := ForProject(toolstest.Workspace(t, nil), nil)
	definitions := Definitions()
	var names []string
	general := 0
	for _, definition := range definitions {
		got, registered := catalog.Capability(definition.Name)
		if definition.Description == "" || definition.InputSchema.Type != "object" {
			t.Errorf("incomplete definition: %+v", definition)
		}
		names = append(names, definition.Name)
		if strings.HasPrefix(definition.Name, "ri_") {
			// a Repository Intelligence question
			if !registered || (got != tools.CapabilityRepositoryIntelligence && got != tools.CapabilityArchitecture) {
				t.Errorf("%s: capability %q, registered=%v", definition.Name, got, registered)
			}
			continue
		}
		general++
		capability, expected := want[definition.Name]
		if !expected || !registered || got != capability {
			t.Errorf("%s: capability %q, registered=%v", definition.Name, got, registered)
		}
	}
	if general != len(want) {
		t.Errorf("got %d general tools, want %d", general, len(want))
	}
	if !sort.StringsAreSorted(names) {
		t.Errorf("definitions not sorted: %v", names)
	}
	if !reflect.DeepEqual(definitions, catalog.Definitions()) {
		t.Error("standalone definitions differ from the project catalog")
	}
	if !reflect.DeepEqual(Limits(), catalog.Limits()) {
		t.Error("standalone limits differ from the project catalog")
	}
	if Limits()["run_tests"].MaxBytes != 0 || Limits()["build_validate"].MaxBytes != 0 {
		t.Error("build and test reports must retain their own limits")
	}
}

func TestCatalogSharesWorkspaceAcrossTools(t *testing.T) {
	workspace := toolstest.Workspace(t, map[string]string{"note.txt": "before\n"})
	catalog := ForProject(workspace, nil)
	patch := toolstest.Call(t, catalog, "apply_patch",
		`{"edits":[{"path":"note.txt","old_text":"before","new_text":"after"}]}`)
	if patch.IsError {
		t.Fatal(patch.Content)
	}
	read := toolstest.Call(t, catalog, "read_file", `{"path":"note.txt"}`)
	search := toolstest.Call(t, catalog, "search_code", `{"query":"after"}`)
	if read.IsError || !strings.Contains(read.Content, "after") || strings.Contains(read.Content, "before") {
		t.Errorf("read after patch: %+v", read)
	}
	if search.IsError || !strings.Contains(search.Content, "note.txt") {
		t.Errorf("search after patch: %+v", search)
	}
	stats := catalog.Stats()
	if stats.TotalCalls != 3 || len(stats.FilesWritten) != 1 || stats.FileReads != 1 {
		t.Errorf("unexpected stats: %+v", stats)
	}
	if fresh := ForProject(workspace, nil).Stats(); fresh.TotalCalls != 0 {
		t.Errorf("catalogs share statistics: %+v", fresh)
	}
}
