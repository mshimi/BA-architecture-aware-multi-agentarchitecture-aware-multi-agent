package com.example.demo.getyourguide.internal.external;

import com.example.demo.getyourguide.internal.config.GygProperties;
import tools.jackson.databind.json.JsonMapper;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class GygSandboxTestSenderTest {
    @Test void productionConfigurationStillSendsExactlyThePreviewToSandbox() throws Exception {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var sender = new GygSandboxTestSender(properties("user", "pass"), builder);
        var slots = List.of(new GygSupplierApiClient.SlotVacancies(OffsetDateTime.parse("2026-10-01T01:00:00+03:00"), 10));
        var preview = JsonMapper.builder().build().writeValueAsString(GygSandboxTestSender.payload("gyg-test", slots));
        server.expect(requestTo("https://supplier-api.getyourguide.com/sandbox/1/notify-availability-update"))
                .andExpect(header("Authorization", "Basic dXNlcjpwYXNz"))
                .andExpect(content().json(preview, true))
                .andRespond(withStatus(HttpStatus.ACCEPTED));
        sender.send("gyg-test", slots);
        server.verify();
    }

    @Test void missingCredentialsNeverSendAndNon202IsNotSuccess() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var missing = new GygSandboxTestSender(properties(null, null), builder);
        assertThatThrownBy(() -> missing.send("p1", List.of())).isInstanceOf(GygSupplierApiClient.GygClientException.class);
        server.verify();
        var sender = new GygSandboxTestSender(properties("user", "pass"), builder);
        server.expect(requestTo(GygSandboxTestSender.ENDPOINT)).andRespond(withStatus(HttpStatus.OK));
        assertThatThrownBy(() -> sender.send("p1", List.of())).isInstanceOfSatisfying(GygSupplierApiClient.GygClientException.class,
                failure -> assertThat(failure.status()).isEqualTo(200));
        server.verify();
    }

    private static GygProperties properties(String user, String pass) {
        return new GygProperties(null, null, null, null,
                new GygProperties.Outbound("https://supplier-api.getyourguide.com", user, pass), null, null, null, null, null);
    }
}
