package com.example.demo.getyourguide.internal.external;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Component;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.*;

/** Authenticated source transport; all wire DTOs belong to GYG. No foreign Java contracts or reflection. */
@Component
class CatalogSourceHttpClient {
    private final RestClient http;
    private final String serviceKey;
    CatalogSourceHttpClient(GygProperties properties) {
        serviceKey=properties.catalog().serviceKey();
        var factory=new SimpleClientHttpRequestFactory(); factory.setConnectTimeout(Duration.ofSeconds(3)); factory.setReadTimeout(Duration.ofSeconds(8));
        http=RestClient.builder().baseUrl(properties.catalog().baseUrl()).requestFactory(factory).build();
    }
    <T> Optional<T> get(UUID id,String suffix,Class<T> type) {
        try { return Optional.ofNullable(http.get().uri("/api/admin/catalog/channel-sources/"+id+suffix).headers(this::authenticate).retrieve().body(type)); }
        catch(HttpClientErrorException.NotFound missing) { return Optional.empty(); }
    }
    QuoteResponse quote(Object request) {
        return http.post().uri("/api/admin/catalog/channel-sources/net-preview").headers(this::authenticate).contentType(MediaType.APPLICATION_JSON).body(request).retrieve().body(QuoteResponse.class);
    }
    private void authenticate(HttpHeaders headers) {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(auth instanceof JwtAuthenticationToken jwt && jwt.isAuthenticated() && jwt.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_ADMIN")))
            headers.setBearerAuth(jwt.getToken().getTokenValue());
        else if(serviceKey!=null && !serviceKey.isBlank())headers.set("X-Internal-Key",serviceKey);
        else throw new org.springframework.security.access.AccessDeniedException("Source preparation requires an administrator or configured internal service credential");
    }
    record Source(UUID excursionId,Translated<String> title,Translated<String> description,List<UUID> mediaIds,
                  String pickupRequirement,String meetingPointAddress,List<Transfer> transfers,String destinationCity,String destinationCountry) {}
    record Transfer(UUID ruleId,UUID areaId,UUID cityId,com.example.demo.shared.domain.money.Currency currency,BigDecimal amount,int earliestMinutes,int latestMinutes) {}
    record QuoteRequest(UUID excursionId,LocalDate date,LocalTime time,int adults,List<Integer> childAges,UUID pickupAreaId,Money pickupUnitOverride) {}
    record QuoteResponse(Quote quote,Failure failure) {}
    record Failure(String code,String message) {}
    record Quote(UUID excursionId,String zoneId,boolean onRequest,UUID scheduleId,UUID priceRuleId,Money excursionNet,Money transferNet,List<Unit> units) {}
    record Unit(String label,int quantity,Money excursionNet,Money transferNet) {}
}
