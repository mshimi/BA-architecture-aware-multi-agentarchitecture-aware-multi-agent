package com.example.demo.shared.web;

import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;

/** Credential cooldowns, implemented by security and installed in each integration's chain. */
public interface IntegrationIpCooldown {

    String REJECTED_ATTRIBUTE = IntegrationIpCooldown.class.getName() + ".rejected";

    enum Channel { STRIPE, GYG, GYG_TEST }

    /** An unconfigured integration must not turn server configuration failures into IP blocks. */
    Filter filter(Channel channel, boolean credentialsConfigured);

    /** Called only where the integration explicitly rejects its authentication credentials. */
    static void rejected(HttpServletRequest request) {
        request.setAttribute(REJECTED_ATTRIBUTE, Boolean.TRUE);
    }

    static boolean wasRejected(HttpServletRequest request) {
        return Boolean.TRUE.equals(request.getAttribute(REJECTED_ATTRIBUTE));
    }
}
