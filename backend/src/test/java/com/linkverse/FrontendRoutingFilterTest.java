package com.linkverse;

import com.linkverse.configuration.FrontendRoutingFilter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import static org.assertj.core.api.Assertions.*;

class FrontendRoutingFilterTest {
    @Test void browserNavigationLoadsTheAppWithoutResolvingOrConsumingTheLink() throws Exception {
        var request = new MockHttpServletRequest("GET", "/r/one-time-code");
        request.addHeader("Accept", "text/html,application/xhtml+xml");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        new FrontendRoutingFilter().doFilter(request, response, chain);
        assertThat(response.getForwardedUrl()).isEqualTo("/index.html");
        assertThat(chain.getRequest()).isNull();
    }
    @Test void apiClientRequestsRetainTheExistingRedirectPath() throws Exception {
        var request = new MockHttpServletRequest("GET", "/r/abc");
        request.addHeader("Accept", "application/json");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        new FrontendRoutingFilter().doFilter(request, response, chain);
        assertThat(response.getForwardedUrl()).isNull();
        assertThat(chain.getRequest()).isSameAs(request);
    }
    @Test void passwordPostsAreNeverForwardedToTheSpa() throws Exception {
        var request = new MockHttpServletRequest("POST", "/r/abc");
        request.addHeader("Accept", "text/html");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        new FrontendRoutingFilter().doFilter(request, response, chain);
        assertThat(response.getForwardedUrl()).isNull();
        assertThat(chain.getRequest()).isSameAs(request);
    }
}
