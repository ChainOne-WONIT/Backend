package wonit.chainone.backend.global.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;

class ApiRequestLoggingFilterTest {
    private final ApiRequestLoggingFilter filter = new ApiRequestLoggingFilter();
    private final Logger logger = (Logger) LoggerFactory.getLogger(ApiRequestLoggingFilter.class);
    private final ListAppender<ILoggingEvent> events = new ListAppender<>();

    @BeforeEach
    void captureLogs() {
        events.start();
        logger.addAppender(events);
    }

    @AfterEach
    void releaseLogs() {
        logger.detachAppender(events);
        events.stop();
    }

    @Test
    void logsOnlyTheRouteTemplateAndResponseMetadata() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/companies/orders/123456");
        request.setQueryString("token=query-secret");
        request.addHeader("Authorization", "Bearer header-secret");
        request.setContent("body-secret".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> req.setAttribute(
                HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/api/v1/companies/orders/{orderId}"));

        assertThat(events.list).singleElement().satisfies(event -> assertThat(event.getFormattedMessage())
                .matches("http_request method=GET route=/api/v1/companies/orders/\\{orderId\\} status=200 duration_ms=\\d+"));
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403, 404})
    void logsRejectedOrUnmappedRequestsWithoutTheRawPath(int status) throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/private-detail");
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> response.setStatus(status));

        assertThat(events.list).singleElement().satisfies(event -> assertThat(event.getFormattedMessage())
                .matches("http_request method=GET route=UNMATCHED status=" + status + " duration_ms=\\d+"));
    }

    @Test
    void recordsAnUnhandledFailureWithoutSwallowingTheException() {
        var request = new MockHttpServletRequest("POST", "/api/v1/orders");
        var response = new MockHttpServletResponse();
        var failure = new ServletException("internal detail");

        assertThatThrownBy(() -> filter.doFilter(request, response, (req, res) -> { throw failure; }))
                .isSameAs(failure);

        assertThat(events.list).singleElement().satisfies(event -> assertThat(event.getFormattedMessage())
                .matches("http_request method=POST route=UNMATCHED status=500 duration_ms=\\d+"));
    }

    @Test
    void skipsNonApiRequests() throws Exception {
        var request = new MockHttpServletRequest("GET", "/actuator/health");
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> response.setStatus(200));

        assertThat(events.list).isEmpty();
    }
}
