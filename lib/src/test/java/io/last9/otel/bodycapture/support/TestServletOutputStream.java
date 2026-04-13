package io.last9.otel.bodycapture.support;

import javax.servlet.ServletOutputStream;
import javax.servlet.WriteListener;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class TestServletOutputStream extends ServletOutputStream {
    private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();

    @Override public void write(int b) throws IOException { buffer.write(b); }
    @Override public void write(byte[] b, int off, int len) throws IOException { buffer.write(b, off, len); }
    @Override public boolean isReady() { return true; }
    @Override public void setWriteListener(WriteListener listener) {}

    public String getContent() {
        return buffer.toString(StandardCharsets.UTF_8);
    }

    public byte[] getBytes() {
        return buffer.toByteArray();
    }
}
