package io.last9.otel.bodycapture.helper;

import io.last9.otel.bodycapture.support.TestServletOutputStream;
import org.junit.jupiter.api.Test;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CachingResponseWrapperTest {

    private static HttpServletResponse mockResponse(TestServletOutputStream output) {
        HttpServletResponse res = mock(HttpServletResponse.class);
        try {
            when(res.getOutputStream()).thenReturn(output);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        when(res.getCharacterEncoding()).thenReturn("UTF-8");
        when(res.getStatus()).thenReturn(200);
        return res;
    }

    @Test
    void teesWritesToBothOriginalAndCapture() throws IOException {
        TestServletOutputStream original = new TestServletOutputStream();
        HttpServletResponse res = mockResponse(original);

        CachingResponseWrapper wrapper = new CachingResponseWrapper(res, 8192);
        String body = "{\"result\":\"ok\"}";
        wrapper.getOutputStream().write(body.getBytes());

        // Data goes to the original stream
        assertEquals(body, original.getContent());
        // And is also captured
        assertEquals(body, wrapper.getCapturedBody());
    }

    @Test
    void truncatesCaptureAtMaxBytes() throws IOException {
        TestServletOutputStream original = new TestServletOutputStream();
        HttpServletResponse res = mockResponse(original);

        CachingResponseWrapper wrapper = new CachingResponseWrapper(res, 10);
        byte[] bigBody = "B".repeat(20).getBytes();
        wrapper.getOutputStream().write(bigBody);

        // Original gets all bytes
        assertEquals(20, original.getBytes().length);
        // Capture is truncated
        String captured = wrapper.getCapturedBody();
        assertNotNull(captured);
        assertTrue(captured.endsWith("...[TRUNCATED]"));
        assertTrue(captured.startsWith("BBBBBBBBBB"));
    }

    @Test
    void emptyResponseBodyReturnsNull() throws IOException {
        TestServletOutputStream original = new TestServletOutputStream();
        HttpServletResponse res = mockResponse(original);

        CachingResponseWrapper wrapper = new CachingResponseWrapper(res, 8192);
        // nothing written

        assertNull(wrapper.getCapturedBody());
    }

    @Test
    void printWriterFlushesBeforeCapture() throws IOException {
        TestServletOutputStream original = new TestServletOutputStream();
        HttpServletResponse res = mockResponse(original);

        CachingResponseWrapper wrapper = new CachingResponseWrapper(res, 8192);
        wrapper.getWriter().print("hello world");
        // do NOT flush manually — getCapturedBody() should flush the writer

        String captured = wrapper.getCapturedBody();
        assertEquals("hello world", captured);
    }

    @Test
    void exactlyMaxBytesIsNotTruncated() throws IOException {
        TestServletOutputStream original = new TestServletOutputStream();
        HttpServletResponse res = mockResponse(original);

        CachingResponseWrapper wrapper = new CachingResponseWrapper(res, 10);
        wrapper.getOutputStream().write("C".repeat(10).getBytes());

        String captured = wrapper.getCapturedBody();
        assertEquals("CCCCCCCCCC", captured);
        assertFalse(captured.contains("[TRUNCATED]"));
    }

    @Test
    void statusCodeDelegatestoOriginal() throws IOException {
        TestServletOutputStream original = new TestServletOutputStream();
        HttpServletResponse res = mockResponse(original);
        when(res.getStatus()).thenReturn(404);

        CachingResponseWrapper wrapper = new CachingResponseWrapper(res, 8192);
        assertEquals(404, wrapper.getStatus());
    }
}
