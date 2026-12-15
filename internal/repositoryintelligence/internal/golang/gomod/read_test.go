package gomod

import (
	"errors"
	"os"
	"path/filepath"
	"reflect"
	"testing"
)

// writeFiles creates files below root; the keys are relative paths.
func writeFiles(t *testing.T, root string, files map[string]string) {
	t.Helper()
	for name, content := range files {
		path := filepath.Join(root, filepath.FromSlash(name))
		if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(path, []byte(content), 0o644); err != nil {
			t.Fatal(err)
		}
	}
}

func TestReadWithGoMod(t *testing.T) {
	root := t.TempDir()
	writeFiles(t, root, map[string]string{
		"go.mod": `module github.com/shop/api // the shop

go 1.22

require github.com/gin-gonic/gin v1.10.0

require (
	github.com/google/uuid v1.6.0
	golang.org/x/text v0.14.0 // indirect
)
`,
		"main.go":             "package main",
		"order/order.go":      "package order",
		"order/order_test.go": "package order",
		"vendor/x/x.go":       "package x",
		"order/testdata/t.go": "package t",
		".hidden/h.go":        "package h",
		"_old/o.go":           "package o",
		"tools/go.mod":        "module github.com/shop/tools",
		"tools/tool.go":       "package tools",
		"order/_skipped.go":   "package order",
		"order/README.md":     "not go",
	})

	project, err := Read(root)
	if err != nil {
		t.Fatal(err)
	}
	want := Mod{
		Dir:       ".",
		Path:      "github.com/shop/api",
		GoVersion: "1.22",
		Requires: []Require{
			{Path: "github.com/gin-gonic/gin", Version: "v1.10.0"},
			{Path: "github.com/google/uuid", Version: "v1.6.0"},
			{Path: "golang.org/x/text", Version: "v0.14.0", Indirect: true},
		},
	}
	if project.BuildFile != "go.mod" || len(project.Mods) != 1 || !reflect.DeepEqual(project.Mods[0], want) {
		t.Errorf("project = %+v", project)
	}
	if !reflect.DeepEqual(project.SourceFiles, []string{"main.go", "order/order.go"}) {
		t.Errorf("sources = %v", project.SourceFiles)
	}
	if !reflect.DeepEqual(project.TestFiles, []string{"order/order_test.go"}) {
		t.Errorf("tests = %v", project.TestFiles)
	}
}

func TestReadWithGoWork(t *testing.T) {
	root := t.TempDir()
	writeFiles(t, root, map[string]string{
		"go.work": `go 1.22

use (
	./trainer
	./users
)
`,
		"trainer/go.mod":     "module example.com/trainer\n\ngo 1.22\n",
		"trainer/trainer.go": "package trainer",
		"users/go.mod":       "module example.com/users\n",
		"users/users.go":     "package users",
		"users/api/api.go":   "package api",
		"common/common.go":   "package common", // not used by the workspace
	})

	project, err := Read(root)
	if err != nil {
		t.Fatal(err)
	}
	if project.BuildFile != "go.work" || len(project.Mods) != 2 {
		t.Fatalf("project = %+v", project)
	}
	if project.Mods[0].Path != "example.com/trainer" || project.Mods[1].Dir != "users" {
		t.Errorf("mods = %+v", project.Mods)
	}
	if !reflect.DeepEqual(project.SourceFiles, []string{"trainer/trainer.go", "users/api/api.go", "users/users.go"}) {
		t.Errorf("sources = %v", project.SourceFiles)
	}
	if mod, _ := project.ModOf("users/api/api.go"); mod.Path != "example.com/users" {
		t.Errorf("ModOf = %+v", mod)
	}
}

func TestReadWithoutGoMod(t *testing.T) {
	if _, err := Read(t.TempDir()); !errors.Is(err, ErrNoGoProject) {
		t.Errorf("err = %v, want ErrNoGoProject", err)
	}
}
