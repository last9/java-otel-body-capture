package io.last9.otel.bodycapture;

import io.last9.otel.bodycapture.helper.BodyCaptureConfig;
import io.last9.otel.bodycapture.helper.CachingRequestWrapper;
import io.last9.otel.bodycapture.helper.CachingResponseWrapper;
import io.opentelemetry.api.trace.Span;
import net.bytebuddy.asm.Advice;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@SuppressWarnings("unused")
public final class HttpServletAdvice {

    @Advice.OnMethodEnter(suppress = Throwable.class)
    public static void onEnter(
            @Advice.Argument(value = 0, readOnly = false) HttpServletRequest request,
            @Advice.Argument(value = 1, readOnly = false) HttpServletResponse response,
            @Advice.Local("cachedRequest") CachingRequestWrapper cachedRequest,
            @Advice.Local("cachedResponse") CachingResponseWrapper cachedResponse
    ) {
        BodyCaptureConfig config = BodyCaptureConfig.get();
        if (!config.isEnabled()) return;
        if (!config.shouldCapturePath(request.getRequestURI())) return;

        int maxBytes = config.getMaxBodySizeBytes();
        try {
            if (config.isCaptureRequestBody() && config.isAllowedContentType(request.getContentType())) {
                cachedRequest = new CachingRequestWrapper(request, maxBytes);
                request = cachedRequest;
            }
            if (config.isCaptureResponseBody()) {
                cachedResponse = new CachingResponseWrapper(response, maxBytes);
                response = cachedResponse;
            }
        } catch (Exception ignored) {
            // If wrapping fails, proceed without capture
        }
    }

    @Advice.OnMethodExit(onThrowable = Throwable.class, suppress = Throwable.class)
    public static void onExit(
            @Advice.Local("cachedRequest") CachingRequestWrapper cachedRequest,
            @Advice.Local("cachedResponse") CachingResponseWrapper cachedResponse
    ) {
        if (cachedRequest == null && cachedResponse == null) return;

        BodyCaptureConfig config = BodyCaptureConfig.get();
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
}
