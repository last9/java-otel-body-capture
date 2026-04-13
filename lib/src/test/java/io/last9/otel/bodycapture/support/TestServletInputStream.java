package io.last9.otel.bodycapture.support;

import javax.servlet.ReadListener;
import javax.servlet.ServletInputStream;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

public class TestServletInputStream extends ServletInputStream {
    private final ByteArrayInputStream delegate;

    public TestServletInputStream(String body) {
        this.delegate = new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8));
    }

    public TestServletInputStream(byte[] body) {
        this.delegate = new ByteArrayInputStream(body);
    }

    @Override public int read() { return delegate.read(); }
    @Override public int read(byte[] b, int off, int len) { return delegate.read(b, off, len); }
    @Override public boolean isFinished() { return delegate.available() == 0; }
    @Override public boolean isReady() { return true; }
    @Override public void setReadListener(ReadListener listener) {}
}
