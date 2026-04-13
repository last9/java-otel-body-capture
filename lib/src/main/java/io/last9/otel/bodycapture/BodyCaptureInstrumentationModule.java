package io.last9.otel.bodycapture;

import io.opentelemetry.javaagent.extension.instrumentation.InstrumentationModule;
import io.opentelemetry.javaagent.extension.instrumentation.TypeInstrumentation;

import java.util.Arrays;
import java.util.List;

public final class BodyCaptureInstrumentationModule extends InstrumentationModule {

    public BodyCaptureInstrumentationModule() {
        super("http-body-capture", "http-body-capture-1.0");
    }

    @Override
    public List<TypeInstrumentation> typeInstrumentations() {
        return Arrays.asList(
            new HttpServletInstrumentation(),
            new JakartaHttpServletInstrumentation()
        );
    }

    /**
     * Explicitly lists helper classes for injection into the target classloader.
     * Must include all referenced non-JDK, non-OTel classes used in advice,
     * including inner/anonymous classes ($ suffix).
     */
    @Override
    public List<String> getAdditionalHelperClassNames() {
        return Arrays.asList(
            "io.last9.otel.bodycapture.helper.BodyCaptureConfig",
            "io.last9.otel.bodycapture.helper.CachingRequestWrapper",
            "io.last9.otel.bodycapture.helper.CachingRequestWrapper$ReplayServletInputStream",
            "io.last9.otel.bodycapture.helper.CachingResponseWrapper",
            "io.last9.otel.bodycapture.helper.CachingResponseWrapper$TeeServletOutputStream",
            "io.last9.otel.bodycapture.helper.JakartaCachingRequestWrapper",
            "io.last9.otel.bodycapture.helper.JakartaCachingRequestWrapper$ReplayServletInputStream",
            "io.last9.otel.bodycapture.helper.JakartaCachingResponseWrapper",
            "io.last9.otel.bodycapture.helper.JakartaCachingResponseWrapper$TeeServletOutputStream"
        );
    }

    @Override
    public boolean isHelperClass(String className) {
        return className.startsWith("io.last9.otel.bodycapture.helper.");
    }
}
