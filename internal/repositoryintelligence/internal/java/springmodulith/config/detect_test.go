package config

import (
	"context"
	"errors"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/springboot/detect"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/fixtures"
	"multi_agent/internal/repositoryintelligence/internal/testsupport"
)

func TestDetect(t *testing.T) {
	dir := fixtures.ProjectWithPom(t, fixtures.ShopPom)
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/ShopApplication.java", fixtures.ShopApplication)
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/order/OrderService.java", `package com.shop.order;
// mentions SpringBootApplication only in a comment
public class OrderService {}
`)
	// A test application must be ignored.
	fixtures.WriteFile(t, dir, "src/test/java/com/shop/TestApplication.java", `package com.shop;
@SpringBootApplication
class TestApplication {}
`)

	project, err := Detect(context.Background(), dir)
	if err != nil {
		t.Fatal(err)
	}

	if project.ApplicationClass != "com.shop.ShopApplication" {
		t.Errorf("application class = %q", project.ApplicationClass)
	}
	if project.ApplicationFile != "src/main/java/com/shop/ShopApplication.java" {
		t.Errorf("application file = %q", project.ApplicationFile)
	}
	if project.BasePackage != "com.shop" {
		t.Errorf("base package = %q", project.BasePackage)
	}
	if project.SpringBootVersion != "4.0.6" || project.SpringModulithVersion != "2.0.6" {
		t.Errorf("versions = boot %q, modulith %q", project.SpringBootVersion, project.SpringModulithVersion)
	}
}

func TestDetectFullyQualifiedAnnotation(t *testing.T) {
	dir := fixtures.ProjectWithPom(t, fixtures.ShopPom)
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/App.java", `package com.shop;
@org.springframework.boot.autoconfigure.SpringBootApplication
public class App {}
`)

	project, err := Detect(context.Background(), dir)
	if err != nil {
		t.Fatal(err)
	}
	if project.ApplicationClass != "com.shop.App" {
		t.Errorf("application class = %q", project.ApplicationClass)
	}
}

func TestDetectWithoutApplicationClass(t *testing.T) {
	dir := fixtures.ProjectWithPom(t, fixtures.ShopPom)
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/Other.java", "package com.shop; class Other {}")

	_, err := Detect(context.Background(), dir)
	if !errors.Is(err, detect.ErrNoApplicationClass) {
		t.Errorf("err = %v, want ErrNoApplicationClass", err)
	}
}

func TestDetectWithSeveralApplicationClasses(t *testing.T) {
	dir := fixtures.ProjectWithPom(t, fixtures.ShopPom)
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/ShopApplication.java", fixtures.ShopApplication)
	fixtures.WriteFile(t, dir, "src/main/java/com/admin/AdminApplication.java", `package com.admin;
@SpringBootApplication
public class AdminApplication {}
`)

	_, err := Detect(context.Background(), dir)
	if !errors.Is(err, detect.ErrSeveralApplicationClasses) {
		t.Errorf("err = %v, want ErrSeveralApplicationClasses", err)
	}
}

func TestDetectSampleProject(t *testing.T) {
	sample := testsupport.SamplePath(t, "notjusttours")

	project, err := Detect(context.Background(), sample)
	if err != nil {
		t.Fatal(err)
	}
	t.Logf("application class: %s", project.ApplicationClass)
	t.Logf("application file:  %s", project.ApplicationFile)
	t.Logf("base package:      %s", project.BasePackage)
	t.Logf("spring boot:       %s", project.SpringBootVersion)
	t.Logf("spring modulith:   %s", project.SpringModulithVersion)

	if project.ApplicationClass != "com.example.demo.DemoApplication" || project.BasePackage != "com.example.demo" {
		t.Errorf("got %s in %s", project.ApplicationClass, project.BasePackage)
	}
}
