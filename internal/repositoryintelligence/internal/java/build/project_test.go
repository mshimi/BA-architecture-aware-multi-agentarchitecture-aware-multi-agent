package build

import (
	"os"
	"path/filepath"
	"slices"
	"testing"
)

// writeFiles creates the given files (relative path -> content) under dir.
func writeFiles(t *testing.T, dir string, files map[string]string) {
	t.Helper()
	for name, content := range files {
		path := filepath.Join(dir, name)
		if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(path, []byte(content), 0o644); err != nil {
			t.Fatal(err)
		}
	}
}

const mavenPom = `<?xml version="1.0" encoding="UTF-8"?>
<project>
    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>4.0.6</version>
    </parent>
    <groupId>com.shop</groupId>
    <artifactId>shop</artifactId>
    <version>1.0.0</version>
    <properties>
        <java.version>25</java.version>
        <spring-modulith.version>2.0.6</spring-modulith.version>
    </properties>
    <dependencies>
        <dependency>
            <groupId>org.springframework.modulith</groupId>
            <artifactId>spring-modulith-starter-core</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.modulith</groupId>
            <artifactId>spring-modulith-starter-test</artifactId>
            <scope>test</scope>
        </dependency>
    </dependencies>
    <dependencyManagement>
        <dependencies>
            <dependency>
                <groupId>org.springframework.modulith</groupId>
                <artifactId>spring-modulith-bom</artifactId>
                <version>${spring-modulith.version}</version>
                <type>pom</type>
                <scope>import</scope>
            </dependency>
        </dependencies>
    </dependencyManagement>
</project>
`

func TestReadMavenProject(t *testing.T) {
	dir := t.TempDir()
	writeFiles(t, dir, map[string]string{
		"pom.xml":                         mavenPom,
		"mvnw":                            "",
		"src/main/java/shop/App.java":     "package shop;",
		"src/main/java/shop/Repo.java":    "package shop;",
		"src/test/java/shop/AppTest.java": "package shop;",
	})

	project, err := ReadProject(dir)
	if err != nil {
		t.Fatal(err)
	}

	if project.BuildTool != "maven" || !project.HasWrapper {
		t.Errorf("build tool = %q, wrapper = %v", project.BuildTool, project.HasWrapper)
	}
	if project.GroupID != "com.shop" || project.ArtifactID != "shop" || project.Version != "1.0.0" {
		t.Errorf("coordinates = %s:%s:%s", project.GroupID, project.ArtifactID, project.Version)
	}
	if project.JavaVersion != "25" {
		t.Errorf("java version = %q", project.JavaVersion)
	}
	if project.Parent.Artifact != "spring-boot-starter-parent" || project.Parent.Version != "4.0.6" {
		t.Errorf("parent = %+v", project.Parent)
	}

	wantDependencies := []Dependency{
		{Group: "org.springframework.modulith", Artifact: "spring-modulith-starter-core", Scope: "compile"},
		{Group: "org.springframework.modulith", Artifact: "spring-modulith-starter-test", Scope: "test"},
	}
	if !slices.Equal(project.Dependencies, wantDependencies) {
		t.Errorf("dependencies = %+v", project.Dependencies)
	}

	// The ${spring-modulith.version} placeholder must be resolved.
	wantManaged := []Dependency{
		{Group: "org.springframework.modulith", Artifact: "spring-modulith-bom", Version: "2.0.6", Scope: "import"},
	}
	if !slices.Equal(project.ManagedDependencies, wantManaged) {
		t.Errorf("managed = %+v", project.ManagedDependencies)
	}

	if !slices.Equal(project.SourceRoots, []string{"src/main/java"}) || project.SourceFiles != 2 {
		t.Errorf("source roots = %v, files = %d", project.SourceRoots, project.SourceFiles)
	}
	if !slices.Equal(project.TestRoots, []string{"src/test/java"}) || project.TestFiles != 1 {
		t.Errorf("test roots = %v, files = %d", project.TestRoots, project.TestFiles)
	}
}

func TestReadGradleProject(t *testing.T) {
	dir := t.TempDir()
	writeFiles(t, dir, map[string]string{
		"settings.gradle.kts": `rootProject.name = "shop"
include(":app", ":lib:core")
`,
		"build.gradle.kts": `plugins {
    java
    id("org.springframework.boot") version "3.3.0"
    id("io.spring.dependency-management") version "1.1.5"
}

group = "com.shop"
version = "0.1.0"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

dependencyManagement {
    imports {
        mavenBom("org.springframework.modulith:spring-modulith-bom:1.2.0")
    }
}

dependencies {
    implementation("org.springframework.modulith:spring-modulith-starter-core")
    implementation(platform("com.acme:acme-bom:2.0"))
    implementation(project(":lib:core"))
    testImplementation("org.springframework.boot:spring-boot-starter-test")
}
`,
		"app/src/main/java/shop/App.java":       "package shop;",
		"lib/core/src/main/java/shop/Core.java": "package shop;",
	})

	project, err := ReadProject(dir)
	if err != nil {
		t.Fatal(err)
	}

	if project.BuildTool != "gradle" || project.BuildFile != "build.gradle.kts" {
		t.Errorf("build tool = %q, file = %q", project.BuildTool, project.BuildFile)
	}
	if project.GroupID != "com.shop" || project.ArtifactID != "shop" || project.Version != "0.1.0" {
		t.Errorf("coordinates = %s:%s:%s", project.GroupID, project.ArtifactID, project.Version)
	}
	if project.JavaVersion != "21" {
		t.Errorf("java version = %q", project.JavaVersion)
	}
	if !slices.Equal(project.Modules, []string{"app", "lib/core"}) {
		t.Errorf("modules = %v", project.Modules)
	}

	wantPlugins := []Dependency{
		{Artifact: "org.springframework.boot", Version: "3.3.0"},
		{Artifact: "io.spring.dependency-management", Version: "1.1.5"},
	}
	if !slices.Equal(project.Plugins, wantPlugins) {
		t.Errorf("plugins = %+v", project.Plugins)
	}

	// project(...) dependencies are not libraries and are skipped.
	wantDependencies := []Dependency{
		{Group: "org.springframework.modulith", Artifact: "spring-modulith-starter-core", Scope: "implementation"},
		{Group: "org.springframework.boot", Artifact: "spring-boot-starter-test", Scope: "testImplementation"},
	}
	if !slices.Equal(project.Dependencies, wantDependencies) {
		t.Errorf("dependencies = %+v", project.Dependencies)
	}

	wantManaged := []Dependency{
		{Group: "org.springframework.modulith", Artifact: "spring-modulith-bom", Version: "1.2.0", Scope: "import"},
		{Group: "com.acme", Artifact: "acme-bom", Version: "2.0", Scope: "implementation"},
	}
	if !slices.Equal(project.ManagedDependencies, wantManaged) {
		t.Errorf("managed = %+v", project.ManagedDependencies)
	}

	wantRoots := []string{"app/src/main/java", "lib/core/src/main/java"}
	if !slices.Equal(project.SourceRoots, wantRoots) || project.SourceFiles != 2 {
		t.Errorf("source roots = %v, files = %d", project.SourceRoots, project.SourceFiles)
	}
}

func TestReadProjectWithoutBuildFile(t *testing.T) {
	dir := t.TempDir()
	writeFiles(t, dir, map[string]string{"src/main/java/A.java": "class A {}"})

	project, err := ReadProject(dir)
	if err != nil {
		t.Fatal(err)
	}
	if project.BuildTool != "" || project.SourceFiles != 1 {
		t.Errorf("build tool = %q, files = %d", project.BuildTool, project.SourceFiles)
	}
	if project.ArtifactID != filepath.Base(dir) {
		t.Errorf("artifact should fall back to the directory name, got %q", project.ArtifactID)
	}
}

func TestResolveProperties(t *testing.T) {
	properties := map[string]string{"a": "${b}-x", "b": "1"}
	cases := map[string]string{
		"${a}":       "1-x",
		" plain ":    "plain",
		"${unknown}": "${unknown}",
		"v${b}.${b}": "v1.1",
	}
	for input, want := range cases {
		if got := resolveProperties(input, properties); got != want {
			t.Errorf("resolveProperties(%q) = %q, want %q", input, got, want)
		}
	}
}
