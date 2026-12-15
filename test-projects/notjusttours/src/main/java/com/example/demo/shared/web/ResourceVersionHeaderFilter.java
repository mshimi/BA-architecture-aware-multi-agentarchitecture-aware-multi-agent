package com.example.demo.shared.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Stamps each {@link ResourceVersionSource}'s current version onto the response, so a client learns that its cached
 * content is stale from <em>any</em> call it happens to make rather than having to ask.
 *
 * <p><strong>The headers are set before the chain runs, not after</strong>, and that ordering is the whole trick.
 * {@code ShallowEtagHeaderFilter} (see {@link PublicReadEtagConfig}) already wraps the storefront's read surface and
 * answers a matching {@code If-None-Match} with {@code 304} and no body. A header written after the chain returns
 * would be lost on exactly those responses — the repeat visits that matter most. Written first, it is already on the
 * response object whichever way the chain resolves. The ETag hashes the body only, so these headers neither change
 * it nor break conditional requests.
 *
 * <p>Nothing here touches the database or blocks: each source returns a field that was computed when the underlying
 * data last changed. A source with no value yet omits its header rather than computing one inline — see the contract
 * on {@link ResourceVersionSource}.
 */
class ResourceVersionHeaderFilter extends OncePerRequestFilter {

    private final List<ResourceVersionSource> sources;

    ResourceVersionHeaderFilter(List<ResourceVersionSource> sources) {
        this.sources = List.copyOf(sources);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        // Indexed rather than enhanced-for: this runs on every API response, and the list never changes.
        for (int i = 0; i < sources.size(); i++) {
            ResourceVersionSource source = sources.get(i);
            String version = source.version();
            if (version != null) {
                response.setHeader(source.headerName(), version);
            }
        }

        chain.doFilter(request, response);
    }
}
