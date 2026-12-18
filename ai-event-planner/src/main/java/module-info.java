module com.eventplanner {
    requires java.net.http;
    requires javafx.controls;
    requires javafx.fxml;
    requires transitive javafx.graphics;
    requires com.google.genai;
    requires com.fasterxml.jackson.databind;
    requires io.opentelemetry.api;
    requires io.opentelemetry.context;
    requires io.opentelemetry.sdk.common;
    requires io.opentelemetry.sdk.trace;
    requires io.opentelemetry.exporter.otlp;

    opens com.eventplanner to javafx.fxml;
    opens com.eventplanner.model to com.fasterxml.jackson.databind;
    opens com.eventplanner.storage to com.fasterxml.jackson.databind;
    exports com.eventplanner;
}
