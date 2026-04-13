package io.last9.otel.bodycapture;

import io.opentelemetry.javaagent.extension.instrumentation.TypeInstrumentation;
import io.opentelemetry.javaagent.extension.instrumentation.TypeTransformer;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.matcher.ElementMatcher;

import static net.bytebuddy.matcher.ElementMatchers.*;

public final class JakartaHttpServletInstrumentation implements TypeInstrumentation {

    @Override
    public ElementMatcher<TypeDescription> typeMatcher() {
        return hasSuperType(named("jakarta.servlet.http.HttpServlet"));
    }

    @Override
    public void transform(TypeTransformer transformer) {
        transformer.applyAdviceToMethod(
                named("service")
                        .and(takesArguments(2))
                        .and(takesArgument(0, named("jakarta.servlet.http.HttpServletRequest")))
                        .and(takesArgument(1, named("jakarta.servlet.http.HttpServletResponse"))),
                JakartaHttpServletAdvice.class.getName()
        );
    }
}
