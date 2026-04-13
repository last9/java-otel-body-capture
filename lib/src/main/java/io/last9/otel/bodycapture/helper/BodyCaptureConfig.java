package io.last9.otel.bodycapture.helper;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class BodyCaptureConfig {
    private static final BodyCaptureConfig INSTANCE = new BodyCaptureConfig();

    private final boolean enabled;
    private final boolean captureRequestBody;
    private final boolean captureResponseBody;
    private final int maxBodySizeBytes;
    private final boolean captureOnErrorOnly;
    private final List<String> excludePaths;
    private final List<String> includePaths;
    private final List<String> contentTypes;

    private BodyCaptureConfig() {
        this(
            Boolean.parseBoolean(System.getProperty("otel.bodycapture.enabled", "true")),
            Boolean.parseBoolean(System.getProperty("otel.bodycapture.capture_request_body", "true")),
            Boolean.parseBoolean(System.getProperty("otel.bodycapture.capture_response_body", "true")),
            Integer.parseInt(System.getProperty("otel.bodycapture.max_body_size_bytes", "8192")),
            Boolean.parseBoolean(System.getProperty("otel.bodycapture.capture_on_error_only", "false")),
            splitList(System.getProperty("otel.bodycapture.exclude_paths", "/health,/ready,/metrics")),
            splitList(System.getProperty("otel.bodycapture.include_paths", "")),
            splitList(System.getProperty("otel.bodycapture.content_types", "application/json,application/xml,text/plain"))
        );
    }

    // Visible for tests
    public BodyCaptureConfig(boolean enabled, boolean captureRequestBody, boolean captureResponseBody,
                      int maxBodySizeBytes, boolean captureOnErrorOnly,
                      List<String> excludePaths, List<String> includePaths, List<String> contentTypes) {
        this.enabled = enabled;
        this.captureRequestBody = captureRequestBody;
        this.captureResponseBody = captureResponseBody;
        this.maxBodySizeBytes = maxBodySizeBytes;
        this.captureOnErrorOnly = captureOnErrorOnly;
        this.excludePaths = excludePaths;
        this.includePaths = includePaths;
        this.contentTypes = contentTypes;
    }

    public static BodyCaptureConfig get() {
        return INSTANCE;
    }

    private static List<String> splitList(String value) {
        if (value == null || value.trim().isEmpty()) return Collections.emptyList();
        return Arrays.asList(value.split(","));
    }

    public boolean isEnabled() { return enabled; }
    public boolean isCaptureRequestBody() { return captureRequestBody; }
    public boolean isCaptureResponseBody() { return captureResponseBody; }
    public int getMaxBodySizeBytes() { return maxBodySizeBytes; }
    public boolean isCaptureOnErrorOnly() { return captureOnErrorOnly; }

    public boolean shouldCapturePath(String uri) {
        if (uri == null) return true;
        for (String excluded : excludePaths) {
            if (uri.startsWith(excluded)) return false;
        }
        if (includePaths.isEmpty()) return true;
        for (String included : includePaths) {
            if (uri.startsWith(included)) return true;
        }
        return false;
    }

    public boolean isAllowedContentType(String contentType) {
        if (contentType == null || contentType.isEmpty()) return false;
        if (contentTypes.isEmpty()) return true;
        for (String allowed : contentTypes) {
            if (contentType.contains(allowed)) return true;
        }
        return false;
    }
}
