package com.example.demo.security;
import com.example.demo.iam.*;
import com.example.demo.shared.inputs.Email;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(properties="app.internal.service-secret=channel-test-secret") @AutoConfigureMockMvc
class ChannelSourceSecurityTest {
    @Autowired MockMvc mvc;@Autowired TokenService tokens;
    String token(){return tokens.issue(new AuthenticatedUser(UUID.randomUUID(),new Email("admin@example.com"),"Admin",Role.ADMIN,null,false));}
    final String path="/api/admin/catalog/channel-sources/net-preview";
    @Test void explicitBearerReachesSourceHandlerWithoutCsrf()throws Exception{mvc.perform(post(path).header("Authorization","Bearer "+token()).contentType("application/json").content("{}"))
        .andExpect(result->org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus()).isNotIn(401,403));}
    @Test void cookieAloneStillNeedsCsrf()throws Exception{mvc.perform(post(path).cookie(new Cookie("access_token",token())).contentType("application/json").content("{}" )).andExpect(status().isForbidden());}
    @Test void cookieAndCsrfReachSourceHandler()throws Exception{mvc.perform(post(path).cookie(new Cookie("access_token",token())).cookie(new Cookie("XSRF-TOKEN","test-csrf")).header("X-XSRF-TOKEN","test-csrf").contentType("application/json").content("{}"))
        .andExpect(result->org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus()).isNotIn(401,403));}
    @Test void unrelatedAdminBearerStillNeedsCsrf()throws Exception{mvc.perform(post("/api/admin/getyourguide/anything").header("Authorization","Bearer "+token())).andExpect(status().isForbidden());}
    @Test void serviceKeyIsConfinedToSourceContract()throws Exception{
        mvc.perform(get("/api/admin/catalog/channel-sources/"+UUID.randomUUID()).header("X-Internal-Key","channel-test-secret")).andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/getyourguide/anything").header("X-Internal-Key","channel-test-secret")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/catalog/channel-sources/"+UUID.randomUUID()).header("X-Internal-Key","wrong")).andExpect(status().isUnauthorized());
    }
}
