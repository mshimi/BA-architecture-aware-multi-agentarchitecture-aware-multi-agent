package com.example.demo.getyourguide;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.test.context.TestPropertySource;

/**
 * The module's test configuration, kept INSIDE the module (the sandbox rule covers test wiring too): the
 * certification-style base path, a known inbound Basic-auth pair, the sandbox outbound URL with no
 * credentials, a dead loopback target (no HTTP in these tests — the gateway port is faked), and the push
 * timers parked. Identical on every class so Spring caches ONE extra context for the whole module.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@TestPropertySource(properties = {
        "app.getyourguide.base-path=/gygtest",
        "app.getyourguide.supplier-id=notjusttours",
        "app.getyourguide.supplier-name=NotJustTours",
        "app.getyourguide.inbound.username=gyg-test",
        "app.getyourguide.inbound.password=gyg-test-secret",
        "app.getyourguide.outbound.base-url=https://supplier-api.getyourguide.com/sandbox",
        "app.getyourguide.outbound.username=",
        "app.getyourguide.outbound.password=",
        "app.getyourguide.catalog.base-url=http://127.0.0.1:1",
        "app.getyourguide.push.enabled=false",
        "app.getyourguide.push.send-every=PT1H",
        "app.getyourguide.push.reevaluate-every=PT1H",
})
public @interface GygTestProperties {
}
