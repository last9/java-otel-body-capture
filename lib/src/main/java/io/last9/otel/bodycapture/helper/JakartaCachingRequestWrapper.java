package io.last9.otel.bodycapture.helper;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class JakartaCachingRequestWrapper extends HttpServletRequestWrapper {
    private final byte[] body;
    private final boolean truncated;

    public JakartaCachingRequestWrapper(HttpServletRequest request, int maxBytes) throws IOException {
        super(request);
        InputStream is = request.getInputStream();
        byte[] buffer = new byte[maxBytes + 1];
        int read = 0, n;
        while (read < buffer.length && (n = is.read(buffer, read, buffer.length - read)) != -1) {
            read += n;
        }
        this.truncated = (read > maxBytes);
        this.body = Arrays.copyOf(buffer, Math.min(read, maxBytes));
    }

    @Override
    public ServletInputStream getInputStream() {
        return new ReplayServletInputStream(new ByteArrayInputStream(body));
    }

    @Override
    public BufferedReader getReader() {
        Charset charset = resolveCharset();
        return new BufferedReader(new InputStreamReader(getInputStream(), charset));
    }

    public String getCapturedBody() {
        if (body.length == 0) return null;
        String result = new String(body, resolveCharset());
        return truncated ? result + "...[TRUNCATED]" : result;
    }

    private Charset resolveCharset() {
        String encoding = getCharacterEncoding();
        return encoding != null ? Charset.forName(encoding) : StandardCharsets.UTF_8;
    }

    private static final class ReplayServletInputStream extends ServletInputStream {
        private final ByteArrayInputStream delegate;

        ReplayServletInputStream(ByteArrayInputStream delegate) {
            this.delegate = delegate;
        }

        @Override public int read() { return delegate.read(); }
        @Override public int read(byte[] b, int off, int len) { return delegate.read(b, off, len); }
        @Override public boolean isFinished() { return delegate.available() == 0; }
        @Override public boolean isReady() { return true; }
        @Override public void setReadListener(ReadListener listener) {}
    }
}
