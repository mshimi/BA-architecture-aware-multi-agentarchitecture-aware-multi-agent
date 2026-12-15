package discovery

import (
	"context"
	"slices"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/sources"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/config"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/fixtures"
	"multi_agent/internal/repositoryintelligence/internal/testsupport"
)

func TestFindModules(t *testing.T) {
	files := fixtures.Parse(map[string]string{
		"ShopApplication.java":        "package com.shop; class ShopApplication {}",
		"order/OrderService.java":     "package com.shop.order; class OrderService {}",
		"order/internal/Repo.java":    "package com.shop.order.internal; class Repo {}",
		"payment/PaymentService.java": "package com.shop.payment; class PaymentService {}",
		"shared/package-info.java": `@ApplicationModule(type = ApplicationModule.Type.OPEN)
package com.shop.shared;
import org.springframework.modulith.ApplicationModule;`,
		"shared/Money.java": "package com.shop.shared; record Money(long cents) {}",
		"channel/package-info.java": `@org.springframework.modulith.ApplicationModule(
    displayName = "Sales Channel",
    allowedDependencies = {"shared", "order::api"})
package com.shop.channel;`,
		"other/Outside.java": "package org.other; class Outside {}",
	})

	modules := findModules("com.shop", config.StrategyDirectSubPackages, files)

	var names []string
	for _, m := range modules {
		names = append(names, m.Name)
	}
	if !slices.Equal(names, []string{"channel", "order", "payment", "shared"}) {
		t.Fatalf("modules = %v", names)
	}

	channel := modules[0]
	if channel.DisplayName != "Sales Channel" || channel.BasePackage != "com.shop.channel" {
		t.Errorf("channel = %+v", channel)
	}
	if !channel.DependenciesRestricted || !slices.Equal(channel.AllowedDependencies, []string{"shared", "order::api"}) {
		t.Errorf("channel allowed = %v (restricted %v)", channel.AllowedDependencies, channel.DependenciesRestricted)
	}

	order := modules[1]
	if order.DisplayName != "Order" || order.Open || order.DependenciesRestricted {
		t.Errorf("order should have default settings: %+v", order)
	}
	if len(order.Files) != 2 {
		t.Errorf("order files = %v, want the service and the internal repo", order.Files)
	}

	shared := modules[3]
	if !shared.Open {
		t.Error("shared should be open")
	}
}

func TestFindModulesSampleProject(t *testing.T) {
	sample := testsupport.SamplePath(t, "notjusttours")

	project, err := config.Detect(context.Background(), sample)
	if err != nil {
		t.Fatal(err)
	}
	files, err := sources.Read(project.Java)
	if err != nil {
		t.Fatal(err)
	}
	modules := findModules(project.BasePackage, config.StrategyDirectSubPackages, files)

	// The 31 modules Spring Modulith itself reports for this project.
	want := []string{
		"admin", "adminnotification", "analytics", "cart", "catalog", "content",
		"credit", "currency", "customer", "email", "excursionref", "excursionseats",
		"favorites", "finance", "fulfilment", "geography", "getyourguide", "iam",
		"language", "markup", "media", "payment", "promocode", "pushnotification",
		"review", "security", "shared", "supplier", "support", "transferref", "transfers",
	}
	var names []string
	for _, m := range modules {
		names = append(names, m.Name)
		if m.Open || m.DependenciesRestricted {
			t.Logf("%-14s open=%v restricted=%v allowed=%v", m.Name, m.Open, m.DependenciesRestricted, m.AllowedDependencies)
		}
	}
	if !slices.Equal(names, want) {
		t.Errorf("modules = %v\nwant      %v", names, want)
	}
}

func TestEndpointsBelongToTheirModule(t *testing.T) {
	files := fixtures.Parse(map[string]string{
		"web/HomeController.java": `package com.shop;
@RestController class HomeController { @GetMapping("/") String home() { return ""; } }`,
		"order/web/OrderController.java": `package com.shop.order.web;
@RestController @RequestMapping("/orders")
class OrderController { @GetMapping List<Order> list() { return null; } }`,
	})

	modules := Read("com.shop", config.StrategyDirectSubPackages, files)
	if len(modules) != 1 || len(modules[0].Endpoints) != 1 {
		t.Fatalf("modules = %+v", modules)
	}
	if e := modules[0].Endpoints[0]; e.HTTPMethod != "GET" || e.Path != "/orders" {
		t.Errorf("endpoint = %+v", e)
	}
	// The home controller in the base package belongs to no module.
}

func TestFindModulesExplicitlyAnnotated(t *testing.T) {
	files := fixtures.Parse(map[string]string{
		"sales/order/package-info.java": `@ApplicationModule package com.shop.sales.order;`,
		"sales/order/Order.java":        "package com.shop.sales.order; public class Order {}",
		"sales/order/internal/R.java":   "package com.shop.sales.order.internal; class R {}",
		"billing/package-info.java": `@Module package com.shop.billing;
import org.jmolecules.ddd.annotation.Module;`,
		"billing/Bill.java": "package com.shop.billing; public class Bill {}",
		// Not annotated: no module with this strategy.
		"payment/Payment.java": "package com.shop.payment; public class Payment {}",
		// "Module" from another library is not a module annotation.
		"other/package-info.java": `@Module package com.shop.other;
import com.acme.Module;`,
	})

	modules := findModules("com.shop", config.StrategyExplicitlyAnnotated, files)

	var names []string
	for _, m := range modules {
		names = append(names, m.Name)
	}
	// Like Spring Modulith, a nested package is named by its path below the base.
	if !slices.Equal(names, []string{"billing", "sales.order"}) {
		t.Fatalf("modules = %v, want [billing sales.order]", names)
	}
	order := modules[1]
	if order.DisplayName != "Order" || len(order.Files) != 3 {
		t.Errorf("sales.order = %+v", order)
	}
}
