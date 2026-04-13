package io.last9.otel.bodycapture;

import io.last9.otel.bodycapture.helper.BodyCaptureConfig;
import io.last9.otel.bodycapture.helper.CachingRequestWrapper;
import io.last9.otel.bodycapture.helper.CachingResponseWrapper;
import io.last9.otel.bodycapture.support.TestServletInputStream;
import io.last9.otel.bodycapture.support.TestServletOutputStream;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Simulates the full body capture flow — what HttpServletAdvice does at runtime
 * via ByteBuddy — without needing the OTel agent in tests.
 */
class BodyCaptureFlowTest {

    private InMemorySpanExporter spanExporter;
    private OpenTelemetrySdk otel;
    private Tracer tracer;

    @BeforeEach
    void setUp() {
        spanExporter = InMemorySpanExporter.create();
        SdkTracerProvider tracerProvider = SdkTracerProvider.builder()
                .addSpanProcessor(SimpleSpanProcessor.create(spanExporter))
                .build();
        // Do not register globally — Span.current() works via Context.current() regardless
        otel = OpenTelemetrySdk.builder().setTracerProvider(tracerProvider).build();
        tracer = otel.getTracer("test");
    }

    @AfterEach
    void tearDown() {
        otel.close();
    }

    private static BodyCaptureConfig defaultConfig() {
        return new BodyCaptureConfig(true, true, true, 8192, false,
                Arrays.asList("/health", "/ready", "/metrics"),
                Collections.emptyList(),
                Arrays.asList("application/json", "application/xml", "text/plain"));
    }

    private static HttpServletRequest mockRequest(String uri, String body, String contentType) throws IOException {
        HttpServletRequest req = mock(HttpServletRequest.class);
        when(req.getInputStream()).thenReturn(new TestServletInputStream(body));
        when(req.getContentType()).thenReturn(contentType);
        when(req.getCharacterEncoding()).thenReturn("UTF-8");
        when(req.getRequestURI()).thenReturn(uri);
        return req;
    }

    private static HttpServletResponse mockResponse(TestServletOutputStream output, int status, String contentType) throws IOException {
        HttpServletResponse res = mock(HttpServletResponse.class);
        when(res.getOutputStream()).thenReturn(output);
        when(res.getStatus()).thenReturn(status);
        when(res.getContentType()).thenReturn(contentType);
        when(res.getCharacterEncoding()).thenReturn("UTF-8");
        return res;
    }

    /**
     * Simulates what HttpServletAdvice does: wrap, process, set span attributes.
     */
    private void runWithCapture(BodyCaptureConfig config,
                                HttpServletRequest request, HttpServletResponse response,
                                String responseBody) throws IOException {
        if (!config.isEnabled() || !config.shouldCapturePath(request.getRequestURI())) {
            return;
        }

        CachingRequestWrapper cachedRequest = null;
        CachingResponseWrapper cachedResponse = null;

        if (config.isCaptureRequestBody() && config.isAllowedContentType(request.getContentType())) {
            cachedRequest = new CachingRequestWrapper(request, config.getMaxBodySizeBytes());
        }
        if (config.isCaptureResponseBody()) {
            cachedResponse = new CachingResponseWrapper(response, config.getMaxBodySizeBytes());
        }

        // Simulate servlet writing the response
        if (cachedResponse != null && responseBody != null) {
            cachedResponse.getOutputStream().write(responseBody.getBytes());
        }

        // Exit logic (mirrors HttpServletAdvice.onExit)
        if (cachedRequest == null && cachedResponse == null) return;

        if (config.isCaptureOnErrorOnly()) {
            int status = cachedResponse != null ? cachedResponse.getStatus() : 200;
            if (status < 400) return;
        }

        Span span = Span.current();
        if (!span.isRecording()) return;

        if (cachedRequest != null) {
            String body = cachedRequest.getCapturedBody();
            if (body != null) span.setAttribute("http.request.body", body);
        }

        if (cachedResponse != null && config.isAllowedContentType(cachedResponse.getContentType())) {
            String body = cachedResponse.getCapturedBody();
            if (body != null) span.setAttribute("http.response.body", body);
        }
    }

    @Test
    void setsRequestAndResponseBodyOnSpan() throws IOException {
        String reqBody = "{\"user\":\"alice\"}";
        String resBody = "{\"id\":1,\"user\":\"alice\"}";

        TestServletOutputStream output = new TestServletOutputStream();
        HttpServletRequest req = mockRequest("/api/users", reqBody, "application/json");
        HttpServletResponse res = mockResponse(output, 200, "application/json");

        Span span = tracer.spanBuilder("POST /api/users").startSpan();
        try (var scope = span.makeCurrent()) {
            runWithCapture(defaultConfig(), req, res, resBody);
        } finally {
            span.end();
        }

        List<SpanData> spans = spanExporter.getFinishedSpanItems();
        assertEquals(1, spans.size());

        SpanData spanData = spans.get(0);
        assertEquals(reqBody, spanData.getAttributes().get(
                io.opentelemetry.api.common.AttributeKey.stringKey("http.request.body")));
        assertEquals(resBody, spanData.getAttributes().get(
                io.opentelemetry.api.common.AttributeKey.stringKey("http.response.body")));
    }

    @Test
    void excludedPathProducesNoBodyAttributes() throws IOException {
        TestServletOutputStream output = new TestServletOutputStream();
        HttpServletRequest req = mockRequest("/health", "{}", "application/json");
        HttpServletResponse res = mockResponse(output, 200, "application/json");

        Span span = tracer.spanBuilder("GET /health").startSpan();
        try (var scope = span.makeCurrent()) {
            runWithCapture(defaultConfig(), req, res, "ok");
        } finally {
            span.end();
        }

        SpanData spanData = spanExporter.getFinishedSpanItems().get(0);
        assertNull(spanData.getAttributes().get(
                io.opentelemetry.api.common.AttributeKey.stringKey("http.request.body")));
        assertNull(spanData.getAttributes().get(
                io.opentelemetry.api.common.AttributeKey.stringKey("http.response.body")));
    }

    @Test
    void captureOnErrorOnlySkips2xxRequests() throws IOException {
        BodyCaptureConfig config = new BodyCaptureConfig(true, true, true, 8192, true,
                Collections.emptyList(), Collections.emptyList(),
                Arrays.asList("application/json"));

        TestServletOutputStream output = new TestServletOutputStream();
        HttpServletRequest req = mockRequest("/api/users", "{}", "application/json");
        HttpServletResponse res = mockResponse(output, 200, "application/json");

        Span span = tracer.spanBuilder("GET /api/users").startSpan();
        try (var scope = span.makeCurrent()) {
            runWithCapture(config, req, res, "{\"users\":[]}");
        } finally {
            span.end();
        }

        SpanData spanData = spanExporter.getFinishedSpanItems().get(0);
        assertNull(spanData.getAttributes().get(
                io.opentelemetry.api.common.AttributeKey.stringKey("http.request.body")));
    }

    @Test
    void captureOnErrorOnlyCaptures4xxRequests() throws IOException {
        BodyCaptureConfig config = new BodyCaptureConfig(true, true, true, 8192, true,
                Collections.emptyList(), Collections.emptyList(),
                Arrays.asList("application/json"));

        TestServletOutputStream output = new TestServletOutputStream();
        HttpServletRequest req = mockRequest("/api/users", "{\"bad\":\"payload\"}", "application/json");
        HttpServletResponse res = mockResponse(output, 400, "application/json");

        Span span = tracer.spanBuilder("POST /api/users").startSpan();
        try (var scope = span.makeCurrent()) {
            runWithCapture(config, req, res, "{\"error\":\"invalid\"}");
        } finally {
            span.end();
        }

        SpanData spanData = spanExporter.getFinishedSpanItems().get(0);
        assertNotNull(spanData.getAttributes().get(
                io.opentelemetry.api.common.AttributeKey.stringKey("http.request.body")));
        assertNotNull(spanData.getAttributes().get(
                io.opentelemetry.api.common.AttributeKey.stringKey("http.response.body")));
    }

    @Test
    void disallowedContentTypeProducesNoBodyAttribute() throws IOException {
        TestServletOutputStream output = new TestServletOutputStream();
        HttpServletRequest req = mockRequest("/api/upload", "binary data", "application/octet-stream");
        HttpServletResponse res = mockResponse(output, 200, "application/octet-stream");

        Span span = tracer.spanBuilder("POST /api/upload").startSpan();
        try (var scope = span.makeCurrent()) {
            runWithCapture(defaultConfig(), req, res, "binary response");
        } finally {
            span.end();
        }

        SpanData spanData = spanExporter.getFinishedSpanItems().get(0);
        assertNull(spanData.getAttributes().get(
                io.opentelemetry.api.common.AttributeKey.stringKey("http.request.body")));
    }

    @Test
    void bodyTruncationAppearsInSpan() throws IOException {
        BodyCaptureConfig config = new BodyCaptureConfig(true, true, true, 10, false,
                Collections.emptyList(), Collections.emptyList(),
                Arrays.asList("application/json"));

        TestServletOutputStream output = new TestServletOutputStream();
        String longReqBody = "{\"data\":\"" + "x".repeat(100) + "\"}";
        HttpServletRequest req = mockRequest("/api/data", longReqBody, "application/json");
        HttpServletResponse res = mockResponse(output, 200, "application/json");

        Span span = tracer.spanBuilder("POST /api/data").startSpan();
        try (var scope = span.makeCurrent()) {
            runWithCapture(config, req, res, "{\"ok\":true}");
        } finally {
            span.end();
        }

        SpanData spanData = spanExporter.getFinishedSpanItems().get(0);
        String captured = spanData.getAttributes().get(
                io.opentelemetry.api.common.AttributeKey.stringKey("http.request.body"));
        assertNotNull(captured);
        assertTrue(captured.endsWith("...[TRUNCATED]"));
    }
}
