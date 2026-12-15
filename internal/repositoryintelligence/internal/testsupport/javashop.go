package testsupport

// JavaShop is a small Spring Modulith project: three modules, an event
// with a listener, a controller, a test, a cycle and an access to an
// internal type.
var JavaShop = map[string]string{
	"pom.xml": `<project>
    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>4.0.6</version>
    </parent>
    <dependencies>
        <dependency>
            <groupId>org.springframework.modulith</groupId>
            <artifactId>spring-modulith-starter-core</artifactId>
        </dependency>
    </dependencies>
</project>`,
	"src/main/resources/application.properties": "api.base=/api\n",
	"src/main/java/com/shop/ShopApplication.java": `package com.shop;
import org.springframework.boot.autoconfigure.SpringBootApplication;
@SpringBootApplication
public class ShopApplication {
}`,
	"src/main/java/com/shop/order/OrderController.java": `package com.shop.order;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("${api.base}/orders")
public class OrderController {
    private final OrderService service;
    public OrderController(OrderService service) { this.service = service; }
    @PostMapping
    public String place(@RequestBody String item) { return service.place(item); }
    @GetMapping("/{id}")
    public String find(@PathVariable String id) { return service.find(id); }
}`,
	"src/main/java/com/shop/order/OrderService.java": `package com.shop.order;
import com.shop.payment.PaymentService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
@Service
public class OrderService {
    private final PaymentService payments;
    private final ApplicationEventPublisher events;
    public OrderService(PaymentService payments, ApplicationEventPublisher events) {
        this.payments = payments;
        this.events = events;
    }
    public String place(String item) {
        payments.charge(item);
        events.publishEvent(new OrderPlaced(item));
        return item;
    }
    public String find(String id) { return id; }
}`,
	"src/main/java/com/shop/order/OrderPlaced.java": `package com.shop.order;
public record OrderPlaced(String item) {}`,
	"src/main/java/com/shop/order/internal/OrderStore.java": `package com.shop.order.internal;
public class OrderStore {
    public void save(String item) {}
}`,
	"src/main/java/com/shop/payment/PaymentService.java": `package com.shop.payment;
import com.shop.order.OrderService;
import com.shop.order.internal.OrderStore;
import org.springframework.stereotype.Service;
@Service
public class PaymentService {
    private final OrderStore store = new OrderStore();
    public void charge(String item) { store.save(item); }
    public void refund(OrderService orders, String id) { orders.find(id); }
}`,
	"src/main/java/com/shop/inventory/StockListener.java": `package com.shop.inventory;
import com.shop.order.OrderPlaced;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
@Component
public class StockListener {
    @ApplicationModuleListener
    void on(OrderPlaced event) { reserve(event.item()); }
    void reserve(String item) {}
}`,
	"src/test/java/com/shop/order/OrderServiceTest.java": `package com.shop.order;
import org.junit.jupiter.api.Test;
class OrderServiceTest {
    @Test
    void placesAnOrder() {
        new OrderService(null, null).place("book");
    }
}`,
}
