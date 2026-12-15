package com.example.demo.getyourguide.internal.security;

import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.audit.GygRequestAuditEvent;
import com.example.demo.getyourguide.internal.audit.GygRequestAuditFilter;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import com.example.demo.shared.web.IntegrationIpCooldown;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;

/**
 * Security for the surface GetYourGuide calls ({@code <base-path>/1/**}, plus the portal testing
 * configuration's {@code <test.base-path>/1/**} when one is set): HTTP Basic, stateless, no CSRF
 * (server-to-server JSON). Two pairs may be accepted — the production pair and the testing configuration's
 * pair — because their portal keeps separate credentials per configuration and both tools must reach us at
 * the same time; each pair is restricted to its own configured surface.
 *
 * <p>Two things are deliberately unlike every other chain in this application:
 * <ul>
 *   <li><strong>Failure is HTTP 200.</strong> GetYourGuide reads any non-200 as a transport failure; a wrong
 *       password is answered the way their contract spells it — {@code {"errorCode": "AUTHORIZATION_FAILURE"}}
 *       with status 200 — by the entry point and the access-denied handler alike.</li>
 *   <li><strong>No user store.</strong> The only principal is the integration itself; the manager compares the
 *       presented pair with the configured one in constant time and grants {@code ROLE_GETYOURGUIDE}. Nothing
 *       configured means nothing gets in.</li>
 * </ul>
 *
 * <p>Order 3 — after actuator (0), the API chain (1) and the api-docs chain (2), all of which match other paths,
 * and ahead of the deny-all fallback (100).
 */
@Configuration
@EnableConfigurationProperties(GygProperties.class)
class GygInboundSecurityConfig {

    static final String ROLE = "ROLE_GETYOURGUIDE";
    private static final String FAILURE_BODY =
            "{\"errorCode\":\"AUTHORIZATION_FAILURE\",\"errorMessage\":\"Invalid or missing credentials\"}";

    @Bean @Order(3)
    SecurityFilterChain gygTestSecurityFilterChain(HttpSecurity http,GygProperties properties,
            IntegrationIpCooldown cooldown,ObjectProvider<GygRequestAuditEvent.Delivery> audit)throws Exception {
        http.securityMatcher(request -> !properties.test().basePath().isEmpty()
                && !properties.test().basePath().equals(properties.basePath())
                && (request.getRequestURI().substring(request.getContextPath().length()).startsWith(properties.test().basePath()+"/1/")
                    || request.getRequestURI().substring(request.getContextPath().length()).startsWith("/gyg-sandbox/1/")));
        var delivery = audit.getIfAvailable();
        if (delivery != null) {
            http.addFilterBefore(new GygRequestAuditFilter(ChannelEnvironment.SANDBOX, properties.test().basePath(), delivery), SecurityContextHolderFilter.class);
            if (!properties.test().basePath().equals("/gyg-sandbox"))
                http.addFilterBefore(new GygRequestAuditFilter(ChannelEnvironment.SANDBOX, "/gyg-sandbox", delivery), SecurityContextHolderFilter.class);
        }
        return configure(http,authenticationManager(properties,true),cooldown,
                IntegrationIpCooldown.Channel.GYG_TEST,properties.test().credentialsConfigured());
    }
    @Bean @Order(4)
    SecurityFilterChain gygInboundSecurityFilterChain(HttpSecurity http,GygProperties properties,
            IntegrationIpCooldown cooldown,ObjectProvider<GygRequestAuditEvent.Delivery> audit,
            @Value("${app.getyourguide.availability.environment:PRODUCTION}") ChannelEnvironment environment)throws Exception {
        http.securityMatcher(properties.inboundPattern());
        var delivery = audit.getIfAvailable();
        if (delivery != null)
            http.addFilterBefore(new GygRequestAuditFilter(environment, properties.basePath(), delivery), SecurityContextHolderFilter.class);
        return configure(http,authenticationManager(properties,false),cooldown,
                IntegrationIpCooldown.Channel.GYG,properties.inbound().configured());
    }
    private static SecurityFilterChain configure(HttpSecurity http,AuthenticationManager manager,
            IntegrationIpCooldown cooldown,IntegrationIpCooldown.Channel channel,
            boolean credentialsConfigured)throws Exception {
        http.addFilterBefore(cooldown.filter(channel,credentialsConfigured),BasicAuthenticationFilter.class);
        return http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session->session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authenticationManager(manager).authorizeHttpRequests(auth->auth.anyRequest().hasAuthority(ROLE))
                .httpBasic(basic->basic.authenticationEntryPoint(entryPoint()))
                .exceptionHandling(ex->ex.authenticationEntryPoint(entryPoint()).accessDeniedHandler(accessDeniedHandler())).build();
    }
    /** Each credential pair authorizes only its own environment's surface. */
    static AuthenticationManager authenticationManager(GygProperties properties,boolean testing) {
        String username=testing?properties.test().username():properties.inbound().username();
        String password=testing?properties.test().password():properties.inbound().password();
        return authentication->{
            var presented=authentication.getCredentials()==null?"":authentication.getCredentials().toString();
            if(username==null||password==null||!constantTimeEquals(username,authentication.getName())||!constantTimeEquals(password,presented))
                throw new BadCredentialsException("GetYourGuide credentials rejected");
            return UsernamePasswordAuthenticationToken.authenticated(authentication.getName(),null,List.of(new SimpleGrantedAuthority(ROLE)));
        };
    }

    private static boolean constantTimeEquals(String expected, String actual) {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
    }

    private static AuthenticationEntryPoint entryPoint() {
        return (request, response, exception) -> {
            IntegrationIpCooldown.rejected(request);
            writeFailure(response);
        };
    }

    private static AccessDeniedHandler accessDeniedHandler() {
        return (request, response, exception) -> writeFailure(response);
    }

    private static void writeFailure(HttpServletResponse response) throws java.io.IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(FAILURE_BODY);
    }
}
