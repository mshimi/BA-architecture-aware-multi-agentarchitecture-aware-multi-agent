package discovery

import (
	"slices"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/config"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/fixtures"
)

func TestExposedTypes(t *testing.T) {
	files := fixtures.Parse(map[string]string{
		"order/Order.java": `package com.shop.order;
public class Order {
    public record Line(String sku) {}
    record Hidden() {}
}`,
		"order/OrderEvent.java": `package com.shop.order;
public interface OrderEvent {
    record Created(String id) implements OrderEvent {}
}`,
		"order/Helper.java":           "package com.shop.order; class Helper {}",
		"order/internal/Repo.java":    "package com.shop.order.internal; public class Repo {}",
		"order/api/package-info.java": `@NamedInterface("api") package com.shop.order.api;`,
		"order/api/OrderApi.java":     "package com.shop.order.api; public interface OrderApi {}",
		"shared/package-info.java":    "@ApplicationModule(type = Type.OPEN) package com.shop.shared;",
		"shared/web/Page.java":        "package com.shop.shared.web; public record Page(int size) {}",
		"shared/web/Hidden.java":      "package com.shop.shared.web; class Hidden {}",
	})

	modules := Read("com.shop", config.StrategyDirectSubPackages, files)
	order, shared := modules[0], modules[1]

	wantOrder := []string{
		"com.shop.order.Order",
		"com.shop.order.Order.Line", // public nested in public
		"com.shop.order.OrderEvent",
		"com.shop.order.OrderEvent.Created", // nested in interface: public without keyword
		"com.shop.order.api.OrderApi",       // named interface
	}
	if !slices.Equal(order.ExposedTypes, wantOrder) {
		t.Errorf("order exposed = %v\nwant            %v", order.ExposedTypes, wantOrder)
	}

	if len(order.NamedInterfaces) != 1 || order.NamedInterfaces[0].Name != "api" ||
		!slices.Equal(order.NamedInterfaces[0].Types, []string{"com.shop.order.api.OrderApi"}) {
		t.Errorf("order named interfaces = %+v", order.NamedInterfaces)
	}

	// Open module: public types in every package are exposed.
	if !slices.Equal(shared.ExposedTypes, []string{"com.shop.shared.web.Page"}) {
		t.Errorf("shared exposed = %v", shared.ExposedTypes)
	}
}

func TestNamedInterfaceWithoutName(t *testing.T) {
	files := fixtures.Parse(map[string]string{
		"order/spi/package-info.java": "@NamedInterface package com.shop.order.spi;",
		"order/spi/Port.java":         "package com.shop.order.spi; public interface Port {}",
	})

	modules := Read("com.shop", config.StrategyDirectSubPackages, files)
	named := modules[0].NamedInterfaces
	if len(named) != 1 || named[0].Name != "spi" {
		t.Errorf("named interfaces = %+v, want one named after the package: spi", named)
	}
}
