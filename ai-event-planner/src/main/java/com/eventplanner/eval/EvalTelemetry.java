package com.eventplanner.eval;

import com.eventplanner.ai.AIModel;
import com.eventplanner.ai.PlanningException;
import com.eventplanner.model.ToolResult;
import com.eventplanner.tool.AITool;
import com.fasterxml.jackson.databind.JsonNode;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.exporter.otlp.http.trace.OtlpHttpSpanExporter;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import java.time.Duration;
import java.util.Collection;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/** Per-input, opt-in observation around actual delegates. Content is withheld for credential safety. */
final class EvalTelemetry implements AutoCloseable {
    private final LongSupplier clock;
    private SdkTracerProvider provider;
    private CheckedExporter exporter;
    private Tracer tracer;
    private long deadline;
    EvalTelemetry() { this(System::nanoTime); }
    EvalTelemetry(LongSupplier clock) { this.clock = clock; }
    void begin(JsonNode settings) {
        deadline = clock.getAsLong() + TimeUnit.SECONDS.toNanos(90);
        try {
            String endpoint = settings.path("OTEL_EXPORTER_OTLP_TRACES_ENDPOINT").asText();
            String protocol = settings.path("OTEL_EXPORTER_OTLP_TRACES_PROTOCOL").asText();
            String header = settings.path("OTEL_EXPORTER_OTLP_TRACES_HEADERS").asText();
            if (!protocol.equals("http/protobuf") || !header.startsWith("Authorization=Bearer ")) return;
            exporter = new CheckedExporter(OtlpHttpSpanExporter.builder().setEndpoint(endpoint)
                    .addHeader("Authorization", header.substring("Authorization=".length()))
                    .setTimeout(Duration.ofSeconds(3)).build());
            provider = SdkTracerProvider.builder().addSpanProcessor(SimpleSpanProcessor.create(exporter)).build();
            tracer = provider.get("planit.eval");
        } catch (RuntimeException ex) { System.err.println("Telemetry unavailable; continuing without capture."); close(); }
    }
    private void checkBudget(long reserveSeconds) {
        if (deadline - clock.getAsLong() < TimeUnit.SECONDS.toNanos(reserveSeconds))
            throw new PlanningException("Planning time budget exhausted before the next provider call; no generated results were saved. Please retry.");
    }
    AIModel model(AIModel delegate) {
        return new AIModel() {
            public String generate(String prompt) {
                // Reserve the full SDK call timeout, bounded retry sleep and local overhead.
                checkBudget(48);
                Span span = start("chat gemini", "chat");
                if (span != null) span.setAttribute("gen_ai.provider.name", "gcp.gemini");
                try {
                    String result = delegate.generate(prompt);
                    if (span != null) span.setStatus(StatusCode.OK);
                    return result;
                } catch (RuntimeException ex) { if (span != null) span.setStatus(StatusCode.ERROR); throw ex; }
                finally { if (span != null) span.end(); }
            }
            public void close() { delegate.close(); }
        };
    }
    AITool tool(String name, AITool delegate) {
        return new AITool() {
            public ToolResult execute(String query) {
                checkBudget(32);
                Span span = start("execute_tool " + name, "execute_tool");
                if (span != null) span.setAttribute("gen_ai.tool.name", name);
                try {
                    ToolResult result = delegate.execute(query);
                    if (span != null) span.setStatus(StatusCode.OK);
                    return result;
                } catch (RuntimeException ex) { if (span != null) span.setStatus(StatusCode.ERROR); throw ex; }
                finally { if (span != null) span.end(); }
            }
            public void close() { delegate.close(); }
        };
    }
    private Span start(String name, String operation) {
        if (tracer == null) return null;
        try { Span span = tracer.spanBuilder(name).startSpan(); span.setAttribute("gen_ai.operation.name", operation); return span; }
        catch (RuntimeException ex) { return null; }
    }
    boolean finish() {
        if (provider == null || exporter == null) return false;
        try {
            return provider.forceFlush().join(4, TimeUnit.SECONDS).isSuccess() && !exporter.exports.isEmpty()
                    && CompletableResultCode.ofAll(exporter.exports).join(4, TimeUnit.SECONDS).isSuccess();
        } catch (RuntimeException ex) { return false; }
    }
    public void close() {
        if (provider != null) try { provider.close(); } catch (RuntimeException ignored) { }
        provider = null; exporter = null; tracer = null;
    }
    private static final class CheckedExporter implements SpanExporter {
        private final SpanExporter delegate;
        private final Collection<CompletableResultCode> exports = new ConcurrentLinkedQueue<>();
        CheckedExporter(SpanExporter delegate) { this.delegate = delegate; }
        public CompletableResultCode export(Collection<SpanData> spans) { var result = delegate.export(spans); exports.add(result); return result; }
        public CompletableResultCode flush() { return delegate.flush(); }
        public CompletableResultCode shutdown() { return delegate.shutdown(); }
    }
}
