package springboot

import (
	"context"
	"os"
	"path/filepath"
	"strings"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/testsupport"
)

// writeFile creates a file below dir, including its directories.
func writeFile(t *testing.T, dir, name, content string) {
	t.Helper()
	path := filepath.Join(dir, name)
	if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(path, []byte(content), 0o644); err != nil {
		t.Fatal(err)
	}
}

const bootPom = `<project>
    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>3.4.1</version>
    </parent>
    <dependencies>%s</dependencies>
</project>`

const modulithDependency = `
        <dependency>
            <groupId>org.springframework.modulith</groupId>
            <artifactId>spring-modulith-starter-core</artifactId>
        </dependency>`

// shopProject creates a small Spring Boot project. extraDependencies is
// put into the pom's dependency list.
func shopProject(t *testing.T, extraDependencies string) string {
	t.Helper()
	dir := t.TempDir()
	writeFile(t, dir, "pom.xml", strings.Replace(bootPom, "%s", extraDependencies, 1))
	writeFile(t, dir, "src/main/java/com/shop/ShopApplication.java", `package com.shop;
@SpringBootApplication
public class ShopApplication {}`)
	writeFile(t, dir, "src/main/java/com/shop/web/OrderController.java", `package com.shop.web;
import com.shop.service.OrderService;
@RestController
@RequestMapping("/orders")
class OrderController {
    @GetMapping
    List<Order> list() { return null; }
}`)
	writeFile(t, dir, "src/main/java/com/shop/service/OrderService.java", "package com.shop.service; public class OrderService {}")
	return dir
}

func TestMonolithSupports(t *testing.T) {
	analyzer := New()
	ctx := context.Background()

	if got, _ := analyzer.Supports(ctx, shopProject(t, "")); !got {
		t.Error("a Spring Boot project should be supported")
	}

	plain := t.TempDir()
	writeFile(t, plain, "pom.xml", "<project><groupId>x</groupId><artifactId>y</artifactId></project>")
	if got, _ := analyzer.Supports(ctx, plain); got {
		t.Error("a project without Spring Boot must not be supported")
	}
}

func TestMonolithAnalyze(t *testing.T) {
	dir := shopProject(t, "")
	knowledge, err := New().Analyze(context.Background(), dir)
	if err != nil {
		t.Fatal(err)
	}

	if knowledge.Modules() != nil {
		t.Errorf("a monolith has no modules: %v", knowledge.Modules())
	}
	if violations := knowledge.Violations(); violations == nil || len(violations) != 0 {
		t.Errorf("violations = %v, want an empty list", violations)
	}
	if len(knowledge.Warnings()) != 0 {
		t.Errorf("warnings = %q, want none", knowledge.Warnings())
	}

	// The code facts are still there.
	result := knowledge.(knowledgeResult)
	if len(result.endpoints) != 1 || result.endpoints[0].Path != "/orders" {
		t.Errorf("endpoints = %+v", result.endpoints)
	}
	if len(result.references) != 1 || result.references[0].To != "com.shop.service.OrderService" {
		t.Errorf("references = %+v", result.references)
	}
}

func TestMonolithWarnsAboutUnusedModulith(t *testing.T) {
	dir := shopProject(t, modulithDependency)
	knowledge, err := New().Analyze(context.Background(), dir)
	if err != nil {
		t.Fatal(err)
	}
	if len(knowledge.Warnings()) != 1 || knowledge.Warnings()[0] != monolithWarning {
		t.Errorf("warnings = %q", knowledge.Warnings())
	}
}

// meridian-erp (msiShariful/meridian-erp @ b56d2df): a real ERP application
// that depends on Spring Modulith but defines no modules.
func TestSampleMeridianERPAsMonolith(t *testing.T) {
	path := testsupport.SamplePath(t, "meridian-erp")

	knowledge, err := New().Analyze(context.Background(), path)
	if err != nil {
		t.Fatal(err)
	}
	result := knowledge.(knowledgeResult)
	t.Logf("files=%d endpoints=%d references=%d warnings=%q",
		len(result.files), len(result.endpoints), len(result.references), result.warnings)

	if len(result.files) != 276 || len(result.references) != 755 {
		t.Errorf("files = %d, references = %d, want 276 and 755", len(result.files), len(result.references))
	}
	if len(result.warnings) != 1 {
		t.Errorf("warnings = %q, want the monolith warning", result.warnings)
	}

}
