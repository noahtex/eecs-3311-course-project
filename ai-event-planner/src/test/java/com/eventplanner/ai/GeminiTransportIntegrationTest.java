package com.eventplanner.ai;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises the real SDK and HTTP transport against loopback only, with no real credentials. */
class GeminiTransportIntegrationTest {
    private static final String RESPONSE = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"ok\"}],\"role\":\"model\"},\"finishReason\":\"STOP\"}]}";
    private static final class Fixture implements AutoCloseable {
        final ServerSocket server;
        final AtomicInteger requests = new AtomicInteger();
        final Thread worker;
        Fixture(int failures, long delayMillis) throws IOException {
            server = new ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"));
            worker = new Thread(() -> {
                while (!server.isClosed()) {
                    try (var socket = server.accept()) {
                        socket.setSoTimeout(3000);
                        var in = new BufferedInputStream(socket.getInputStream());
                        var header = new ByteArrayOutputStream();
                        int state = 0, b;
                        while (state < 4 && (b = in.read()) != -1) {
                            header.write(b);
                            state = switch (state) { case 0, 2 -> b == '\r' ? state + 1 : 0; default -> b == '\n' ? state + 1 : 0; };
                        }
                        String headers = header.toString(StandardCharsets.US_ASCII);
                        int length = 0;
                        for (String line : headers.split("\\r\\n")) if (line.toLowerCase(java.util.Locale.ROOT).startsWith("content-length:")) length = Integer.parseInt(line.substring(line.indexOf(':') + 1).strip());
                        in.readNBytes(length);
                        int count = requests.incrementAndGet();
                        if (delayMillis > 0) Thread.sleep(delayMillis);
                        boolean fail = count <= failures;
                        byte[] body = (fail ? "{\"error\":{\"code\":503,\"message\":\"fixture\",\"status\":\"UNAVAILABLE\"}}" : RESPONSE).getBytes(StandardCharsets.UTF_8);
                        var out = socket.getOutputStream();
                        out.write(("HTTP/1.1 " + (fail ? "503 Service Unavailable" : "200 OK") + "\r\nContent-Type: application/json\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                        out.write(body); out.flush();
                    } catch (SocketException ex) { if (!server.isClosed()) throw new RuntimeException(ex); }
                      catch (InterruptedException ex) { Thread.currentThread().interrupt(); return; }
                      catch (IOException ex) { if (!server.isClosed()) { /* timed-out client may close first */ } }
                }
            }, "gemini-local-fixture");
            worker.start();
        }
        String baseUrl() { return "http://127.0.0.1:" + server.getLocalPort(); }
        public void close() throws Exception { server.close(); worker.interrupt(); worker.join(5000); assertFalse(worker.isAlive()); }
    }
    private Client client(Fixture fixture, int timeout, double delay) {
        var options = delay == 0.1 ? GeminiAPIClient.evaluationHttpOptions(timeout)
                : HttpOptions.builder().timeout(timeout).retryOptions(HttpRetryOptions.builder().attempts(2).initialDelay(delay).maxDelay(delay).jitter(0.0).build());
        return Client.builder().apiKey("local-fixture-only").httpOptions(options.baseUrl(fixture.baseUrl()).build()).build();
    }
    @Test void successAndTransient503() throws Exception {
        for (int failures : new int[]{0, 1}) try (var server = new Fixture(failures, 0); var client = client(server, 3000, 0.1)) {
            long start = System.nanoTime();
            assertEquals("ok", client.models.generateContent("fixture-model", "hello", null).text());
            long millis = java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            assertEquals(failures + 1, server.requests.get());
            assertTrue(millis < 3000, "SDK call elapsed " + millis + "ms");
            System.out.println("Local SDK " + (failures == 0 ? "success" : "503 then success") + ": " + millis + "ms; attempts=" + server.requests.get());
        }
    }
    @Test void repeated503StopsAtTwoAttempts() throws Exception {
        try (var server = new Fixture(2, 0); var client = client(server, 3000, 0.1)) {
            long start = System.nanoTime();
            var failure = assertThrows(RuntimeException.class, () -> client.models.generateContent("fixture-model", "hello", null));
            assertTrue(GeminiAPIClient.safeMessage(failure).contains("unavailable"));
            long millis = java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            assertEquals(2, server.requests.get());
            assertTrue(millis < 3000, "SDK call elapsed " + millis + "ms");
            System.out.println("Local SDK repeated 503: " + millis + "ms; attempts=" + server.requests.get());
            assertEquals("ok", client.models.generateContent("fixture-model", "later request", null).text());
            assertEquals(3, server.requests.get());
        }
    }
    @Test void timeoutMayBeExceededByRetryDelayAndSlowResponseTimesOut() throws Exception {
        try (var server = new Fixture(1, 0); var client = client(server, 350, 1.0)) {
            long start = System.nanoTime();
            assertThrows(RuntimeException.class, () -> client.models.generateContent("fixture-model", "hello", null));
            long millis = java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            System.out.println("Local SDK retry-delay deadline: " + millis + "ms; attempts=" + server.requests.get());
            assertTrue(millis >= 800, "Fixture should demonstrate retry sleep can exceed SDK deadline");
            assertTrue(millis < 1800, "SDK call elapsed " + millis + "ms");
        }
        try (var server = new Fixture(0, 1200); var client = client(server, 350, 0.1)) {
            long start = System.nanoTime();
            assertThrows(RuntimeException.class, () -> client.models.generateContent("fixture-model", "hello", null));
            long millis = java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            System.out.println("Local SDK slow-response deadline: " + millis + "ms; attempts=" + server.requests.get());
            assertTrue(millis < 1800, "SDK call elapsed " + millis + "ms");
        }
    }
}
