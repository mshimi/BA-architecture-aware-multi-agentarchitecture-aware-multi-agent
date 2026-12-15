package com.example.demo.security.internal.config;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
/** A least-privilege server credential, accepted only on the neutral catalog channel-source contract. */
@Component
class InternalServiceKeyFilter extends OncePerRequestFilter {
    static final String HEADER="X-Internal-Key";
    private final String secret;
    InternalServiceKeyFilter(@Value("${app.internal.service-secret:}")String secret){this.secret=secret;}
    static boolean scoped(HttpServletRequest request){return request.getRequestURI().substring(request.getContextPath().length()).startsWith("/api/admin/catalog/channel-sources/");}
    protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)throws IOException,ServletException {
        String provided=request.getHeader(HEADER);
        if(scoped(request)&&!secret.isBlank()&&provided!=null&&SecurityContextHolder.getContext().getAuthentication()==null
                && MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8),provided.getBytes(StandardCharsets.UTF_8)))
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("channel-service",null,List.of(new SimpleGrantedAuthority("ROLE_SERVICE"))));
        chain.doFilter(request,response);
    }
}
