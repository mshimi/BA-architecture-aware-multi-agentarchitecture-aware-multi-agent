package com.example.demo.getyourguide.internal.external;

import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.springframework.http.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/** Exercises the actual GYG-owned HTTP client, authentication and wire mapping without a running catalog. */
class LiveSourceSeatHttpTest {
    final UUID source=UUID.randomUUID();
    final LocalDate date=LocalDate.of(2026,9,15);
    final Instant now=Instant.parse("2026-09-14T10:00:00Z");
    CatalogSourceHttpClient transport;
    MockRestServiceServer server;
    LiveSourceSeatAvailabilityGateway gateway;

    void setup(String key) {
        SecurityContextHolder.clearContext();
        transport=new CatalogSourceHttpClient(new GygProperties(null,null,null,null,null,new GygProperties.Catalog("https://catalog.test",key),null,null,null,null));
        var builder=RestClient.builder().baseUrl("https://catalog.test");
        server=MockRestServiceServer.bindTo(builder).build();
        ReflectionTestUtils.setField(transport,"http",builder.build());
        gateway=new LiveSourceSeatAvailabilityGateway(transport,Clock.fixed(now,ZoneOffset.UTC));
    }
    @AfterEach void clear(){SecurityContextHolder.clearContext();}
    String url(){return "https://catalog.test/api/admin/catalog/channel-sources/"+source+"/seats?from="+date+"&to="+date;}
    String facts(){return """
        {"schemaVersion":1,"excursionId":"%s","zoneId":"Africa/Cairo","sellable":true,"observedAt":"%s",
         "days":[{"date":"%s","heldOnDay":4,"slots":[{"startTime":"09:00:00","perDepartureCapacity":0,"pooledCapacity":20,"heldOnSlot":2,"stopSale":false}]}]}
        """.formatted(source,now,date);}
    @Test void backgroundRefreshUsesScopedKeyAndMapsWireSeats(){
        setup("internal-test-key");
        server.expect(requestTo(url())).andExpect(method(HttpMethod.GET)).andExpect(header("X-Internal-Key","internal-test-key"))
            .andExpect(headerDoesNotExist("Authorization")).andRespond(withSuccess(facts(),MediaType.APPLICATION_JSON));
        var result=gateway.fetchRange(ChannelEnvironment.PRODUCTION,source,date,date).get(date).snapshot();
        assertThat(result.buckets().get("DAY").capacity()).isEqualTo(20);
        assertThat(result.buckets().get("DAY").otherChannelCommitted()).isEqualTo(4);
        server.verify();
    }
    @Test void interactiveAdminJwtTakesPrecedenceOverServiceKey(){
        setup("internal-test-key");
        var jwt=Jwt.withTokenValue("admin-test-token").header("alg","none").subject("admin").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        server.expect(requestTo(url())).andExpect(header("Authorization","Bearer admin-test-token"))
            .andExpect(headerDoesNotExist("X-Internal-Key")).andRespond(withSuccess(facts(),MediaType.APPLICATION_JSON));
        assertThat(gateway.fetchRange(ChannelEnvironment.PRODUCTION,source,date,date).get(date).snapshot()).isNotNull();server.verify();
    }
    @Test void missingSourceAndHttpFailureCloseEveryRequestedDate(){
        setup("internal-test-key");
        server.expect(requestTo(url())).andRespond(withResourceNotFound());
        assertThat(gateway.fetchRange(ChannelEnvironment.PRODUCTION,source,date,date).get(date).snapshot()).isNull();server.verify();
        server.reset();server.expect(requestTo(url())).andRespond(withServerError());
        assertThat(gateway.fetchRange(ChannelEnvironment.PRODUCTION,source,date,date).get(date).snapshot()).isNull();server.verify();
    }
    @Test void absentCredentialsFailBeforeSendingAnyHttpRequest(){
        setup(null);
        assertThat(gateway.fetchRange(ChannelEnvironment.PRODUCTION,source,date,date).get(date).snapshot()).isNull();server.verify();
    }
    @Test void moreThan120DatesIsRejectedBeforeSending(){
        setup("internal-test-key");
        assertThatThrownBy(()->gateway.fetchRange(ChannelEnvironment.PRODUCTION,source,date,date.plusDays(120))).isInstanceOf(IllegalArgumentException.class);
        server.verify();
    }
}
