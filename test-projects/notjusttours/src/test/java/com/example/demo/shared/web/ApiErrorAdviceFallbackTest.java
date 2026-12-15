package com.example.demo.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.server.ResponseStatusException;

/**
 * The catch-all's contract, tested directly because parts of it are unreachable over HTTP: every controller
 * that throws {@link AccessDeniedException} is already behind a URL rule that rejects the same case earlier,
 * so an integration test would prove nothing. What must hold: the security exceptions are <em>declined</em>
 * (the filter chain renders the app's 401/403), Spring MVC's own failures are decorated with the
 * {@code code}/{@code message} pair on API routes (one error shape — book audit tier 3 #2) but declined on
 * non-API routes (server-rendered pages keep default handling), and anything else is a non-disclosing 500.
 */
class ApiErrorAdviceFallbackTest {

    private final ApiErrorAdvice advice = new ApiErrorAdvice();

    private static MockHttpServletRequest apiRequest() {
        return new MockHttpServletRequest("GET", "/api/public/anything");
    }

    @Test
    void declinesAccessDeniedSoTheSecurityChainCanRenderIts403() {
        AccessDeniedException denied = new AccessDeniedException("only guests and customers have a cart");

        assertThatThrownBy(() -> advice.onUnexpected(denied, apiRequest())).isSameAs(denied);
    }

    @Test
    void declinesAuthenticationFailuresSoTheSecurityChainCanRenderIts401() {
        BadCredentialsException invalid = new BadCredentialsException("bad token");

        assertThatThrownBy(() -> advice.onUnexpected(invalid, apiRequest())).isSameAs(invalid);
    }

    @Test
    void decoratesSpringsOwnFailuresWithTheCodeMessagePairOnApiRoutes() throws Exception {
        ResponseStatusException notFound = new ResponseStatusException(HttpStatus.NOT_FOUND);

        ResponseEntity<ProblemDetail> response = advice.onUnexpected(notFound, apiRequest());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        ProblemDetail problem = response.getBody();
        assertThat(problem).isNotNull();
        assertThat(problem.getProperties()).containsEntry(ApiProblem.CODE, "NOT_FOUND");
        assertThat(problem.getProperties()).containsKey(ApiProblem.MESSAGE);
    }

    @Test
    void declinesSpringsOwnFailuresOnNonApiRoutes() {
        ResponseStatusException notFound = new ResponseStatusException(HttpStatus.NOT_FOUND);
        MockHttpServletRequest page = new MockHttpServletRequest("GET", "/admin/some-page");

        assertThatThrownBy(() -> advice.onUnexpected(notFound, page)).isSameAs(notFound);
    }

    @Test
    void mapsAnythingElseToA500ThatDisclosesNothing() throws Exception {
        ResponseEntity<ProblemDetail> response = advice.onUnexpected(
                new IllegalStateException("driver=postgres user=admin password=hunter2"), apiRequest());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        ProblemDetail problem = response.getBody();
        assertThat(problem).isNotNull();
        assertThat(problem.getProperties()).containsEntry(ApiProblem.CODE, "INTERNAL_ERROR");
        assertThat(problem.getDetail()).doesNotContain("hunter2");
    }
}
