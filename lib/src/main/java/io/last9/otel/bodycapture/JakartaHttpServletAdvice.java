package io.last9.otel.bodycapture;

import io.last9.otel.bodycapture.helper.BodyCaptureConfig;
import io.last9.otel.bodycapture.helper.JakartaCachingRequestWrapper;
import io.last9.otel.bodycapture.helper.JakartaCachingResponseWrapper;
import io.opentelemetry.api.trace.Span;
import net.bytebuddy.asm.Advice;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@SuppressWarnings("unused")
public final class JakartaHttpServletAdvice {

    @Advice.OnMethodEnter(suppress = Throwable.class)
    public static void onEnter(
            @Advice.Argument(value = 0, readOnly = false) HttpServletRequest request,
            @Advice.Argument(value = 1, readOnly = false) HttpServletResponse response,
            @Advice.Local("cachedRequest") JakartaCachingRequestWrapper cachedRequest,
            @Advice.Local("cachedResponse") JakartaCachingResponseWrapper cachedResponse
    ) {
        BodyCaptureConfig config = BodyCaptureConfig.get();
        if (!config.isEnabled()) return;
        if (!config.shouldCapturePath(request.getRequestURI())) return;

        int maxBytes = config.getMaxBodySizeBytes();
        try {
            if (config.isCaptureRequestBody() && config.isAllowedContentType(request.getContentType())) {
                cachedRequest = new JakartaCachingRequestWrapper(request, maxBytes);
                request = cachedRequest;
            }
            if (config.isCaptureResponseBody()) {
                cachedResponse = new JakartaCachingResponseWrapper(response, maxBytes);
                response = cachedResponse;
            }
        } catch (Exception ignored) {
            // If wrapping fails, proceed without capture
        }
    }

    @Advice.OnMethodExit(onThrowable = Throwable.class, suppress = Throwable.class)
    public static void onExit(
            @Advice.Local("cachedRequest") JakartaCachingRequestWrapper cachedRequest,
            @Advice.Local("cachedResponse") JakartaCachingResponseWrapper cachedResponse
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
