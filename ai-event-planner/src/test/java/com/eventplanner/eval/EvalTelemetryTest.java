package com.eventplanner.eval;

import com.eventplanner.ai.PlanningException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.net.ServerSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EvalTelemetryTest {
    @Test void rejectedExportDoesNotClaimDeliveryOrChangeModelResult() throws Exception {
        try (var server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            var worker = new Thread(() -> {
                try (var socket = server.accept()) {
                    socket.setSoTimeout(5000);
                    var in = socket.getInputStream();
                    int state = 0, value;
                    while ((value = in.read()) >= 0 && state < 4)
                        state = switch (state) { case 0, 2 -> value == '\r' ? state + 1 : 0; default -> value == '\n' ? state + 1 : 0; };
                    socket.getOutputStream().write("HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                    socket.getOutputStream().flush();
                } catch (Exception ex) { throw new RuntimeException(ex); }
            });
            worker.start();
            var settings = new ObjectMapper().createObjectNode();
            settings.put("OTEL_EXPORTER_OTLP_TRACES_ENDPOINT", "http://127.0.0.1:" + server.getLocalPort() + "/v1/traces");
            settings.put("OTEL_EXPORTER_OTLP_TRACES_PROTOCOL", "http/protobuf");
            settings.put("OTEL_EXPORTER_OTLP_TRACES_HEADERS", "Authorization=Bearer local-test");
            var trace = new EvalTelemetry();
            try {
                trace.begin(settings);
                assertEquals("actual answer", trace.model(prompt -> "actual answer").generate("request"));
                assertFalse(trace.finish());
            } finally { trace.close(); worker.join(5000); }
            assertFalse(worker.isAlive());
        }
    }
    @Test void deliveryIsConfirmedOnlyAfterSuccessfulExport() throws Exception {
        try (var server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            var worker = new Thread(() -> {
                try (var socket = server.accept()) {
                    socket.setSoTimeout(5000);
                    var in = socket.getInputStream();
                    int state = 0, value;
                    while ((value = in.read()) >= 0 && state < 4) {
                        state = switch (state) { case 0, 2 -> value == '\r' ? state + 1 : 0; default -> value == '\n' ? state + 1 : 0; };
                    }
                    socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                    socket.getOutputStream().flush();
                } catch (Exception ex) { throw new RuntimeException(ex); }
            });
            worker.start();
            var settings = new ObjectMapper().createObjectNode();
            settings.put("OTEL_EXPORTER_OTLP_TRACES_ENDPOINT", "http://127.0.0.1:" + server.getLocalPort() + "/v1/traces");
            settings.put("OTEL_EXPORTER_OTLP_TRACES_PROTOCOL", "http/protobuf");
            settings.put("OTEL_EXPORTER_OTLP_TRACES_HEADERS", "Authorization=Bearer local-test");
            var trace = new EvalTelemetry();
            trace.begin(settings);
            assertEquals("ok", trace.model(prompt -> "ok").generate("not exported"));
            assertTrue(trace.finish());
            trace.close();
            worker.join(5000);
            assertFalse(worker.isAlive());
        }
    }
    @Test void delegatesRealResultsAndRecoversFromFailure() {
        var clock = new AtomicLong();
        var trace = new EvalTelemetry(clock::get);
        trace.begin(new ObjectMapper().createObjectNode());
        var calls = new AtomicInteger();
        var model = trace.model(prompt -> { if (calls.getAndIncrement() == 0) throw new PlanningException("test failure"); return "real response"; });
        assertThrows(PlanningException.class, () -> model.generate("first"));
        assertEquals("real response", model.generate("second"));
        assertEquals(2, calls.get());
        assertFalse(trace.finish());
        trace.close();
    }
    @Test void retryCannotStartWithoutReservedTimeAndNextInputGetsFreshBudget() {
        var clock = new AtomicLong();
        var trace = new EvalTelemetry(clock::get);
        var calls = new AtomicInteger();
        var model = trace.model(prompt -> { calls.incrementAndGet(); return "ok"; });
        trace.begin(new ObjectMapper().createObjectNode());
        assertEquals("ok", model.generate("first"));
        clock.addAndGet(TimeUnit.SECONDS.toNanos(43));
        assertThrows(PlanningException.class, () -> model.generate("retry"));
        assertEquals(1, calls.get());
        trace.close();
        trace.begin(new ObjectMapper().createObjectNode());
        assertEquals("ok", model.generate("next input"));
        assertEquals(2, calls.get());
        trace.close();
    }
    @Test void precedingToolTimeReducesAvailableModelBudget() {
        var clock = new AtomicLong();
        var trace = new EvalTelemetry(clock::get);
        var calls = new AtomicInteger();
        var tool = trace.tool("fixture", query -> { clock.addAndGet(TimeUnit.SECONDS.toNanos(43)); return new com.eventplanner.model.ToolResult("fixture", java.util.List.of(), java.util.List.of()); });
        var model = trace.model(prompt -> { calls.incrementAndGet(); return "ok"; });
        trace.begin(new ObjectMapper().createObjectNode());
        tool.execute("query");
        assertThrows(PlanningException.class, () -> model.generate("request"));
        assertEquals(0, calls.get());
        trace.close();
    }
}
