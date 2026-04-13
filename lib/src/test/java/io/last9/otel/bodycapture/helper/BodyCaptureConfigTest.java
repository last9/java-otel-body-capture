package io.last9.otel.bodycapture.helper;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BodyCaptureConfigTest {

    private static BodyCaptureConfig config(
            boolean enabled, int maxBytes, boolean captureOnErrorOnly,
            List<String> excludePaths, List<String> includePaths, List<String> contentTypes) {
        return new BodyCaptureConfig(enabled, true, true, maxBytes, captureOnErrorOnly,
                excludePaths, includePaths, contentTypes);
    }

    // ---- shouldCapturePath ----

    @Test
    void excludedPathsAreSkipped() {
        BodyCaptureConfig cfg = config(true, 8192, false,
                Arrays.asList("/health", "/ready", "/metrics"),
                Collections.emptyList(),
                Collections.emptyList());

        assertFalse(cfg.shouldCapturePath("/health"));
        assertFalse(cfg.shouldCapturePath("/health/live"));
        assertFalse(cfg.shouldCapturePath("/ready"));
        assertFalse(cfg.shouldCapturePath("/metrics"));
    }

    @Test
    void nonExcludedPathsAreAllowed() {
        BodyCaptureConfig cfg = config(true, 8192, false,
                Arrays.asList("/health", "/ready"),
                Collections.emptyList(),
                Collections.emptyList());

        assertTrue(cfg.shouldCapturePath("/api/users"));
        assertTrue(cfg.shouldCapturePath("/v1/orders"));
    }

    @Test
    void includePathsRestrictCaptureToThosePathsOnly() {
        BodyCaptureConfig cfg = config(true, 8192, false,
                Collections.emptyList(),
                Arrays.asList("/api/", "/v2/"),
                Collections.emptyList());

        assertTrue(cfg.shouldCapturePath("/api/users"));
        assertTrue(cfg.shouldCapturePath("/v2/orders"));
        assertFalse(cfg.shouldCapturePath("/internal/health"));
        assertFalse(cfg.shouldCapturePath("/metrics"));
    }

    @Test
    void excludeTakesPrecedenceOverInclude() {
        BodyCaptureConfig cfg = config(true, 8192, false,
                Arrays.asList("/api/internal"),
                Arrays.asList("/api/"),
                Collections.emptyList());

        assertFalse(cfg.shouldCapturePath("/api/internal/secret"));
        assertTrue(cfg.shouldCapturePath("/api/users"));
    }

    @Test
    void nullPathIsAllowed() {
        BodyCaptureConfig cfg = config(true, 8192, false,
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
        assertTrue(cfg.shouldCapturePath(null));
    }

    @Test
    void emptyIncludeListMeansAllPathsAllowed() {
        BodyCaptureConfig cfg = config(true, 8192, false,
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
        assertTrue(cfg.shouldCapturePath("/anything/goes"));
    }

    // ---- isAllowedContentType ----

    @Test
    void allowedContentTypesMatch() {
        BodyCaptureConfig cfg = config(true, 8192, false,
                Collections.emptyList(), Collections.emptyList(),
                Arrays.asList("application/json", "text/plain"));

        assertTrue(cfg.isAllowedContentType("application/json"));
        assertTrue(cfg.isAllowedContentType("application/json; charset=utf-8"));
        assertTrue(cfg.isAllowedContentType("text/plain"));
    }

    @Test
    void disallowedContentTypesAreRejected() {
        BodyCaptureConfig cfg = config(true, 8192, false,
                Collections.emptyList(), Collections.emptyList(),
                Arrays.asList("application/json", "text/plain"));

        assertFalse(cfg.isAllowedContentType("multipart/form-data"));
        assertFalse(cfg.isAllowedContentType("application/octet-stream"));
    }

    @Test
    void nullOrEmptyContentTypeIsRejected() {
        BodyCaptureConfig cfg = config(true, 8192, false,
                Collections.emptyList(), Collections.emptyList(),
                Arrays.asList("application/json"));

        assertFalse(cfg.isAllowedContentType(null));
        assertFalse(cfg.isAllowedContentType(""));
    }

    @Test
    void emptyContentTypeListAllowsEverything() {
        BodyCaptureConfig cfg = config(true, 8192, false,
                Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList());

        assertTrue(cfg.isAllowedContentType("multipart/form-data"));
        assertTrue(cfg.isAllowedContentType("application/octet-stream"));
    }
}
