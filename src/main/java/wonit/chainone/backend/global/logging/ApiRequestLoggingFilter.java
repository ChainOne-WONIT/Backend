package wonit.chainone.backend.global.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20) // Wrap Spring Security as well as MVC.
@ConditionalOnProperty(prefix = "chainone.request.logging", name = "enabled", havingValue = "true")
public class ApiRequestLoggingFilter extends OncePerRequestFilter {
    private static final Logger LOG = LoggerFactory.getLogger(ApiRequestLoggingFilter.class);
    private static final Set<String> METHODS =
            Set.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "TRACE", "CONNECT");

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(request.getContextPath() + "/api/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long started = System.nanoTime();
        boolean returnedNormally = false;
        try {
            chain.doFilter(request, response);
            returnedNormally = true;
        } finally {
            String method = METHODS.contains(request.getMethod()) ? request.getMethod() : "OTHER";
            Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            // Never fall back to the raw URI. In particular, Security may reject before MVC routing.
            String route = pattern == null ? "UNMATCHED" : pattern.toString();
            int status = returnedNormally || response.isCommitted()
                    ? response.getStatus() : HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
            long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            LOG.info("http_request method={} route={} status={} duration_ms={}", method, route, status, durationMs);
        }
    }
}
