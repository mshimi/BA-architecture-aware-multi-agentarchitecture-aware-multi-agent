/**
 * Isolated GetYourGuide channel. No Java dependencies on other business modules in either direction.
 * Shared technical values remain reused. GYG-owned transport gateways provide external facts;
 * source seat integration is explicitly simulated until real coordination is implemented.
 */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {"shared"})
package com.example.demo.getyourguide;
