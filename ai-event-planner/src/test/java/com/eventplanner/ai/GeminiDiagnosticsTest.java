package com.eventplanner.ai;

import com.google.genai.errors.ApiException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GeminiDiagnosticsTest {
    @Test void classifiesFailuresWithoutEchoingPrivateMessages() {
        assertTrue(GeminiAPIClient.safeMessage(new ApiException(503, "secret", "secret")).contains("unavailable"));
        assertTrue(GeminiAPIClient.safeMessage(new ApiException(401, "secret", "secret")).contains("credentials"));
        assertTrue(GeminiAPIClient.safeMessage(new ApiException(404, "secret", "secret")).contains("model"));
        assertTrue(GeminiAPIClient.safeMessage(new RuntimeException(new java.net.SocketTimeoutException("secret"))).contains("timed out"));
        String interrupted = GeminiAPIClient.safeMessage(new RuntimeException(new java.io.InterruptedIOException("secret")));
        assertTrue(interrupted.contains("I/O"));
        assertFalse(interrupted.contains("timed out"));
        for (var failure : java.util.List.of(new ApiException(503,"secret","secret"), new RuntimeException(new java.io.IOException("secret"))))
            assertFalse(GeminiAPIClient.safeMessage(failure).contains("secret"));
    }
    @Test
    void reportsHttpStatusWithoutAnyServerControlledText() {
        var error = new ApiException(429, "secret-status", "Authorization: secret-key; private event data");
        String diagnostic = GeminiAPIClient.diagnostic(new RuntimeException("secret-wrapper", error));
        assertTrue(diagnostic.contains("java.lang.RuntimeException"));
        assertTrue(diagnostic.contains("ApiException"));
        assertTrue(diagnostic.contains("httpStatus=429"));
        assertTrue(diagnostic.contains("quota or rate limit"));
        assertFalse(diagnostic.contains("secret"));
        assertFalse(diagnostic.contains("Authorization"));
        assertFalse(diagnostic.contains("private event"));
    }

    @Test
    void identifiesNetworkCauseWithoutLoggingHostOrRequest() {
        String diagnostic = GeminiAPIClient.diagnostic(new RuntimeException("private prompt",
                new java.net.UnknownHostException("private-host?key=secret")));
        assertTrue(diagnostic.contains("DNS lookup failed"));
        assertFalse(diagnostic.contains("private"));
        assertFalse(diagnostic.contains("secret"));
    }

    @Test
    void boundsCyclicCauseChains() {
        var first = new RuntimeException("secret");
        var second = new RuntimeException("secret", first);
        first.initCause(second);
        assertTrue(GeminiAPIClient.diagnostic(first).length() < 300);
    }
}
