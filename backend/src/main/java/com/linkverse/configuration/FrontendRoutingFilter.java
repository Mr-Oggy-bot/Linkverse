package com.linkverse.configuration;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.Locale;

/** Browser short-link pages use React's password/error flow; API clients retain HTTP redirects. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 30)
@ConditionalOnProperty(name = "app.frontend-enabled", havingValue = "true")
public class FrontendRoutingFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String accept = request.getHeader("Accept");
        boolean browserNavigation = "GET".equals(request.getMethod()) && accept != null
                && accept.toLowerCase(Locale.ROOT).contains("text/html");
        if (browserNavigation && request.getRequestURI().matches("/r/[A-Za-z0-9_-]{1,40}/?")) {
            request.getRequestDispatcher("/index.html").forward(request, response);
            return;
        }
        chain.doFilter(request, response);
    }
}
