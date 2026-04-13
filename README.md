# java-otel-body-capture

Captures HTTP request and response bodies as span attributes. No changes to your application code. No recompilation. No new dependencies in your project.

Drop it next to the OTel Java agent and it instruments every servlet-based Java app — Spring Boot 2 and 3, Dropwizard, Tomcat, Jetty, anything running on `javax.servlet` or `jakarta.servlet`.

## Usage

```bash
java -javaagent:opentelemetry-javaagent.jar \
     -Dotel.javaagent.extensions=last9-otel-body-capture.jar \
     -jar your-app.jar
```

Every HTTP span now carries `http.request.body` and `http.response.body` as attributes. That's the whole trick.

## Getting the JAR

Download the latest release from [GitHub Releases](../../releases) or build it yourself:

```bash
gradle shadowJar
# output: lib/build/libs/lib-0.1.0.jar
```

## Configuration

All options are system properties with sensible defaults. You likely don't need to touch any of them.

| Property | Default | What it does |
|---|---|---|
| `otel.bodycapture.enabled` | `true` | Master switch |
| `otel.bodycapture.capture_request_body` | `true` | Capture request bodies |
| `otel.bodycapture.capture_response_body` | `true` | Capture response bodies |
| `otel.bodycapture.max_body_size_bytes` | `8192` | Truncates larger bodies with `...[TRUNCATED]` |
| `otel.bodycapture.capture_on_error_only` | `false` | Only attach bodies on 4xx/5xx — cuts noise in high-traffic production |
| `otel.bodycapture.exclude_paths` | `/health,/ready,/metrics` | Skip these path prefixes |
| `otel.bodycapture.include_paths` | *(all)* | Restrict to these path prefixes only |
| `otel.bodycapture.content_types` | `application/json,application/xml,text/plain` | Only capture these content types |

The most useful production setting is `capture_on_error_only=true`. You get full request and response bodies on every failure, zero overhead on happy paths.

```bash
java -javaagent:opentelemetry-javaagent.jar \
     -Dotel.javaagent.extensions=last9-otel-body-capture.jar \
     -Dotel.bodycapture.capture_on_error_only=true \
     -Dotel.bodycapture.include_paths=/api/ \
     -jar your-app.jar
```

## PII and PHI

Bodies land on spans as plain text. Redact at the collector — the pattern lives in one place and you don't need to touch application deployments to update it.

```yaml
processors:
  transform/redact-pii:
    trace_statements:
      - context: span
        statements:
          - replace_pattern(attributes["http.request.body"], "\\b\\d{3}-\\d{2}-\\d{4}\\b", "***-**-****")
          - replace_pattern(attributes["http.response.body"], "\\b\\d{3}-\\d{2}-\\d{4}\\b", "***-**-****")
```

## How it works

A ByteBuddy `TypeInstrumentation` intercepts `HttpServlet.service()` — the single dispatch point for every HTTP request in the servlet stack. On entry, the request is wrapped with a buffering stream so the application reads normally from a replay; the response is teed so bytes go to both the client and a capture buffer. On exit, both buffers are attached to the current OTel span.

There are two separate instrumentations — one for `javax.servlet`, one for `jakarta.servlet` — registered in the same extension JAR so Spring Boot 2.x and 3.x both work without configuration.

The JAR is ~50KB. Servlet API and OTel API classes are provided by the agent at runtime; nothing extra is bundled.

## Compatibility

- Java 11+
- OTel Java agent 2.x
- `javax.servlet` — Spring Boot 2.x, Tomcat 9, Jetty 9, Dropwizard
- `jakarta.servlet` — Spring Boot 3.x, Tomcat 10, Jetty 11

## License

Apache-2.0
