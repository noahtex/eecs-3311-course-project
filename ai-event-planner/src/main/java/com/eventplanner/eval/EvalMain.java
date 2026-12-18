package com.eventplanner.eval;

import com.eventplanner.facade.EventPlanningFacade;
import com.eventplanner.service.EventService;
import com.eventplanner.storage.InMemoryPlanRepository;
import com.eventplanner.agent.EventPlanningAgent;
import com.eventplanner.ai.GeminiAPIClient;
import com.eventplanner.ai.GeminiAdapter;
import com.eventplanner.tool.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Persistent, isolated JSON-lines session; stdout is reserved for protocol responses. */
public final class EvalMain {
    public static void main(String[] args) {
        if (args.length != 1 || !"--eval-session".equals(args[0])) {
            System.err.println("Usage: java -jar my-agent.jar --eval-session");
            System.exit(2);
        }
        var telemetry = new EvalTelemetry();
        try (var facade = new EventPlanningFacade(new EventService(),
                 new EventPlanningAgent(telemetry.model(new GeminiAdapter(GeminiAPIClient.forEvaluation(45_000)))),
                 telemetry.tool("venue_search", new VenueSearchTool(new PlacesAPIClient())),
                 telemetry.tool("catering_search", new CateringSearchTool(new PlacesAPIClient())), new InMemoryPlanRepository());
             var in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
             var out = new PrintWriter(new OutputStreamWriter(System.out, StandardCharsets.UTF_8))) {
            var mapper = new ObjectMapper();
            var session = new EvalSession(facade);
            String line;
            while ((line = in.readLine()) != null) {
                var request = mapper.readTree(line);
                if (request == null || !request.path("id").isTextual() || !request.path("input").isTextual()
                        || !request.path("otlp").isObject()) throw new IllegalArgumentException("Invalid request envelope");
                telemetry.begin(request.get("otlp"));
                String answer;
                boolean delivered;
                try {
                    answer = session.answer(request.get("input").textValue());
                    delivered = telemetry.finish();
                } finally { telemetry.close(); }
                ObjectNode response = mapper.createObjectNode().put("id", request.get("id").textValue())
                        .put("output", answer).put("telemetry_export_ok", delivered);
                out.println(mapper.writeValueAsString(response));
                out.flush();
                if (out.checkError()) throw new IOException("Response pipe closed");
            }
        } catch (Exception ex) {
            System.err.println("Evaluation session failed: " + ex.getClass().getSimpleName());
            System.exit(1);
        }
    }
}
