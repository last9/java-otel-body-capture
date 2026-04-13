package io.last9.otel.bodycapture.helper;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

public final class JakartaCachingResponseWrapper extends HttpServletResponseWrapper {
    private final ByteArrayOutputStream capture = new ByteArrayOutputStream();
    private final int maxBytes;
    private TeeServletOutputStream teeStream;
    private PrintWriter teeWriter;

    public JakartaCachingResponseWrapper(HttpServletResponse response, int maxBytes) {
        super(response);
        this.maxBytes = maxBytes;
    }

    @Override
    public ServletOutputStream getOutputStream() throws IOException {
        if (teeStream == null) {
            teeStream = new TeeServletOutputStream(super.getOutputStream(), capture, maxBytes);
        }
        return teeStream;
    }

    @Override
    public PrintWriter getWriter() throws IOException {
        if (teeWriter == null) {
            teeWriter = new PrintWriter(new OutputStreamWriter(getOutputStream(), resolveCharset()));
        }
        return teeWriter;
    }

    @Override
    public void flushBuffer() throws IOException {
        if (teeWriter != null) teeWriter.flush();
        if (teeStream != null) teeStream.flush();
        super.flushBuffer();
    }

    public String getCapturedBody() {
        if (teeWriter != null) teeWriter.flush();
        if (capture.size() == 0) return null;
        String result = new String(capture.toByteArray(), resolveCharset());
        boolean wasTruncated = teeStream != null && teeStream.wasTruncated();
        return wasTruncated ? result + "...[TRUNCATED]" : result;
    }

    private Charset resolveCharset() {
        String encoding = getCharacterEncoding();
        return encoding != null ? Charset.forName(encoding) : StandardCharsets.UTF_8;
    }

    private static final class TeeServletOutputStream extends ServletOutputStream {
        private final ServletOutputStream original;
        private final ByteArrayOutputStream capture;
        private final int maxBytes;
        private int written = 0;
        private boolean truncated = false;

        TeeServletOutputStream(ServletOutputStream original, ByteArrayOutputStream capture, int maxBytes) {
            this.original = original;
            this.capture = capture;
            this.maxBytes = maxBytes;
        }

        @Override
        public void write(int b) throws IOException {
            original.write(b);
            if (written < maxBytes) {
                capture.write(b);
                written++;
            } else {
                truncated = true;
            }
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            original.write(b, off, len);
            int remaining = maxBytes - written;
            if (remaining > 0) {
                int toCapture = Math.min(remaining, len);
                capture.write(b, off, toCapture);
                written += toCapture;
                if (toCapture < len) truncated = true;
            } else {
                truncated = true;
            }
        }

        @Override public void flush() throws IOException { original.flush(); }
        @Override public boolean isReady() { return original.isReady(); }
        @Override public void setWriteListener(WriteListener listener) { original.setWriteListener(listener); }

        boolean wasTruncated() { return truncated; }
    }
}
