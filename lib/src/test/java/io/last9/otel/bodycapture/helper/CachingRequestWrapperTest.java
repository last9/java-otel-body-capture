package io.last9.otel.bodycapture.helper;

import io.last9.otel.bodycapture.support.TestServletInputStream;
import org.junit.jupiter.api.Test;

import javax.servlet.http.HttpServletRequest;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CachingRequestWrapperTest {

    private static HttpServletRequest mockRequest(String body, String contentType) {
        HttpServletRequest req = mock(HttpServletRequest.class);
        try {
            when(req.getInputStream()).thenReturn(new TestServletInputStream(body));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        when(req.getContentType()).thenReturn(contentType);
        when(req.getCharacterEncoding()).thenReturn("UTF-8");
        return req;
    }

    @Test
    void capturesBodyAndAllowsReplay() throws IOException {
        String body = "{\"user\":\"alice\"}";
        HttpServletRequest req = mockRequest(body, "application/json");

        CachingRequestWrapper wrapper = new CachingRequestWrapper(req, 8192);

        assertEquals(body, wrapper.getCapturedBody());

        // InputStream must be replayable — second read returns same content
        byte[] reread = wrapper.getInputStream().readAllBytes();
        assertEquals(body, new String(reread, StandardCharsets.UTF_8));
    }

    @Test
    void truncatesBodyExceedingMaxBytes() throws IOException {
        String body = "A".repeat(20);
        HttpServletRequest req = mockRequest(body, "text/plain");

        CachingRequestWrapper wrapper = new CachingRequestWrapper(req, 10);

        String captured = wrapper.getCapturedBody();
        assertNotNull(captured);
        assertTrue(captured.endsWith("...[TRUNCATED]"));
        assertTrue(captured.startsWith("AAAAAAAAAA"));
    }

    @Test
    void emptyBodyReturnsNull() throws IOException {
        HttpServletRequest req = mockRequest("", "application/json");

        CachingRequestWrapper wrapper = new CachingRequestWrapper(req, 8192);

        assertNull(wrapper.getCapturedBody());
    }

    @Test
    void exactlyMaxBytesIsNotTruncated() throws IOException {
        String body = "A".repeat(10);
        HttpServletRequest req = mockRequest(body, "application/json");

        CachingRequestWrapper wrapper = new CachingRequestWrapper(req, 10);

        String captured = wrapper.getCapturedBody();
        assertEquals(body, captured);
        assertFalse(captured.contains("[TRUNCATED]"));
    }

    @Test
    void getReaderReturnsSameContent() throws IOException {
        String body = "{\"key\":\"value\"}";
        HttpServletRequest req = mockRequest(body, "application/json");

        CachingRequestWrapper wrapper = new CachingRequestWrapper(req, 8192);

        // getCapturedBody reads from internal buffer, getReader replays InputStream
        assertEquals(body, wrapper.getCapturedBody());
        StringBuilder sb = new StringBuilder();
        BufferedReader reader = wrapper.getReader();
        int c;
        while ((c = reader.read()) != -1) sb.append((char) c);
        assertEquals(body, sb.toString());
    }
}
