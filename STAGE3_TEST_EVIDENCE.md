# Stage 3 deterministic test evidence

## Post-remediation Gemini-configured preflight

The most recent preflight is `run_61446f9df237436898b2d177edbf3404`, saved at the repository-root `results/.kuma/runs/` because the results mount was made from that directory. The user reported `gemini-3.5-flash-lite` and a four-input execution PASS. The saved submissions contain input IDs and outputs, but do not independently record the submitted text or model name.

| Input, as supplied for the preflight | Observed response and assessment | Evidence |
|---|---|---|
| `event create | Gala | social | Toronto | 2027-04-10T18:00 | 20 | 500` | Created and selected Gala with matching fields and event ID `ff33935d-a623-467f-9c25-b0cb2a802113`. | [Step 1](results/.kuma/runs/run_61446f9df237436898b2d177edbf3404/submissions/step-0000.json) |
| `idea add | Alex | Live music` | Reported Alex's idea as added, with ID `8b2a1d2c-5b85-4a24-ae53-86fa038f4edb`. The preceding event was selected; this response does not itself print an event ID. | [Step 2](results/.kuma/runs/run_61446f9df237436898b2d177edbf3404/submissions/step-0001.json) |
| `list ideas` | Returned Alex's live-music idea with the same ID, demonstrating retention across inputs. | [Step 3](results/.kuma/runs/run_61446f9df237436898b2d177edbf3404/submissions/step-0002.json) |
| `ideas synthesize` | Returned two concepts, “Acoustic Evening” and “Interactive Open Mic Gala”; both reference that exact idea ID and describe live entertainment. No application error was returned. Venue availability, prices, weather and other external details were identified as unverified. | [Step 4 and span](results/.kuma/runs/run_61446f9df237436898b2d177edbf3404/submissions/step-0003.json) |

The final submission retains one internal `chat gemini` span with `gen_ai.operation.name=chat`, provider attribute `gcp.gemini`, status `ok`, and duration approximately 2.54 seconds. There are zero captured model or tool observations and no prompt or model-response content in the span. The user reported no provider warning in the terminal; logs were not captured in the saved submission. The successful adapter span and actual application output support a successful synthesis, but do not independently capture the provider request, provider response or model identity.

The earlier [baseline](course-demo/results/.kuma/runs/run_ddb450dca04a4134890bb2944916fa84/submissions/step-0003.json) also returned two concepts incorporating the then-current idea, with no spans. The three post-instrumentation attempts ([first](course-demo/results/.kuma/runs/run_83a17178122642359c5aea75a883e409/submissions/step-0003.json), [second](course-demo/results/.kuma/runs/run_902282af4909434996b86f77f19f4656/submissions/step-0003.json), [third](course-demo/results/.kuma/runs/run_4780afb4a42c4e09907b126190bd8e94/submissions/step-0003.json)) returned a generic Gemini failure and an error-status adapter span; the user reported 503 or interrupted-I/O details in the terminal. The new successful run is consistent with improvement after remediation, but one success does not establish the cause of the earlier failures.

Both `results/` and `course-demo/results/` are Git-ignored. Preserve original artifacts locally and review/redact them before making any shareable evidence copies. The run's automatic sensitive-scan flags do not replace that review. No official hosted KUMA evaluation was performed for this preflight.

## Timeout and retry remediation follow-up

On 2026-12-17, `mvn '-Dgemini.smoke=false' '-Dgui.smoke=false' package` ran **189 tests: 174 passed, 0 failed, 0 errored, 15 skipped**, and built the evaluation JAR. This supersedes the earlier 184-test count below; that earlier count remains as historical evidence.

`GeminiTransportIntegrationTest` uses the real Google SDK and loopback HTTP with a fake fixture credential. In this run: success took 1045 ms (one request), 503 then success took 132 ms (two requests), repeated 503 took 230 ms (two requests), a 350 ms call timeout with a deliberate one-second retry delay took 1019 ms, and a slow response with a 350 ms timeout took 467 ms. These are observations, not performance guarantees. The retry-delay case demonstrates the SDK timeout does not strictly bound retry sleep. The fixture then verifies that a later SDK call succeeds after repeated failures. `GeminiDiagnosticsTest` checks sanitized classification; `EvalTelemetryTest` checks the shared provider budget after prior tool time. The GUI/Gemini smoke tests remain disabled. No external Gemini or hosted KUMA calls were made.

Evaluation now uses a 45-second SDK call timeout, at most two transport attempts with 100 ms capped retry sleep, and a 90-second cooperative input budget. Model calls require 48 seconds remaining; Places calls require 32 seconds. This leaves time for span export and avoids starting a structured-output retry without budget. It is not a hard deadline because provider transport, scheduling and cleanup remain synchronous and cannot be forcibly cancelled by this budget guard.

A credential-free Docker preflight of the rebuilt image produced `run_dc30d28220034f7a9f0dac0cf67a7d89`: five inputs passed the protocol check, the fourth returned a missing-Gemini-configuration message, and the fifth retrieved the earlier idea. The fourth captured one adapter span but no model observations. This does not validate a real model call. The original baseline and all three earlier failed runs remain in `course-demo/results/.kuma/runs/`.

Historical 184-test run on 2026-12-17 with Java 21 from `ai-event-planner`:

```powershell
mvn '-Dgemini.smoke=false' '-Dgui.smoke=false' test
```

Maven reported **BUILD SUCCESS: 184 tests, 169 passed, 0 failed, 0 errored, 15 skipped**. A deliberately rejected local telemetry export produced an expected warning. No hosted KUMA or external model call was made in that run. The 181-test baseline had 166 passed and the same 15 skips; three focused tests were added. Surefire XML and text results are in `ai-event-planner/target/surefire-reports/` (generated and Git-ignored) and now reflect the later 189-test execution. A stale `TEST-com.eventplanner.tool.PlacesLifecycleTest.xml` from November has no current source and was not part of either run; do not add it to the totals.

## Test inventory — latest 189-test execution

Paths below are relative to `ai-event-planner/src/test/java/com/eventplanner/`. N = normal, B = boundary, I = invalid input, E = error handling, X = integration. Counts are total / passed / failed / errored / skipped for the latest 189-test execution described above. Tests exercise the listed behaviors; the category tags are not a claim of exhaustive coverage.

| Test class | Main production classes and behavior | Coverage | Total / P / F / E / S |
|---|---|---|---|
| [CLIAppLifecycleTest](ai-event-planner/src/test/java/com/eventplanner/CLIAppLifecycleTest.java) | CLIApp, facade, repository; ownership, closing, shared store | N, E, X | 3 / 3 / 0 / 0 / 0 |
| [StandaloneCLITest](ai-event-planner/src/test/java/com/eventplanner/StandaloneCLITest.java) | StandaloneCLI, controller, facade; argument/task file and fake-AI dispatch | N, I, E, X | 2 / 2 / 0 / 0 / 0 |
| [CommercialAgentTest](ai-event-planner/src/test/java/com/eventplanner/agent/CommercialAgentTest.java) | EventPlanningAgent; budget/venue generation, validation and retries | N, B, I, E | 6 / 6 / 0 / 0 / 0 |
| [EventPlanningAgentTest](ai-event-planner/src/test/java/com/eventplanner/agent/EventPlanningAgentTest.java) | EventPlanningAgent; ideas, blueprints, constraints and retry limits | N, I, E | 8 / 8 / 0 / 0 / 0 |
| [ExecutionAgentTest](ai-event-planner/src/test/java/com/eventplanner/agent/ExecutionAgentTest.java) | EventPlanningAgent; task and agenda generation, malformed responses | N, I, E | 5 / 5 / 0 / 0 / 0 |
| [GeminiConfigurationTest](ai-event-planner/src/test/java/com/eventplanner/ai/GeminiConfigurationTest.java) | GeminiConfiguration, GeminiAdapter; precedence, missing fields, delegation | N, I, E | 3 / 3 / 0 / 0 / 0 |
| [GeminiDiagnosticsTest](ai-event-planner/src/test/java/com/eventplanner/ai/GeminiDiagnosticsTest.java) | GeminiAPIClient; safe classification, diagnostics and cyclic causes | N, B, E | 4 / 4 / 0 / 0 / 0 |
| [GeminiLifecycleTest](ai-event-planner/src/test/java/com/eventplanner/ai/GeminiLifecycleTest.java) | GeminiAPIClient, GeminiAdapter; fake transport, timeout, recovery, closure | N, E | 5 / 5 / 0 / 0 / 0 |
| [GeminiSmokeTest](ai-event-planner/src/test/java/com/eventplanner/ai/GeminiSmokeTest.java) | Real Gemini fusion and blueprint workflow | X; skipped | 1 / 0 / 0 / 0 / 1 |
| [GeminiTransportIntegrationTest](ai-event-planner/src/test/java/com/eventplanner/ai/GeminiTransportIntegrationTest.java) | Google SDK, retry configuration and loopback HTTP fixture | N, B, E, X | 3 / 3 / 0 / 0 / 0 |
| [EventPlanningControllerTest](ai-event-planner/src/test/java/com/eventplanner/controller/EventPlanningControllerTest.java) | Controller and facade delegation/validation | N, I, X | 1 / 1 / 0 / 0 / 0 |
| [EvalSessionTest](ai-event-planner/src/test/java/com/eventplanner/eval/EvalSessionTest.java) | EvalSession, facade, repository; routing, state, isolation, failure recovery | N, I, E, X | 4 / 4 / 0 / 0 / 0 |
| [EvalTelemetryTest](ai-event-planner/src/test/java/com/eventplanner/eval/EvalTelemetryTest.java) | EvalTelemetry; fake model, local HTTP receiver, export status and budget | N, B, E, X | 5 / 5 / 0 / 0 / 0 |
| [BlueprintSelectionTest](ai-event-planner/src/test/java/com/eventplanner/facade/BlueprintSelectionTest.java) | Facade, Event, agent; selection/approval and retained plans | N, I, X | 5 / 5 / 0 / 0 / 0 |
| [CommercialWorkflowTest](ai-event-planner/src/test/java/com/eventplanner/facade/CommercialWorkflowTest.java) | Facade, BudgetService, tools; draft approval and provider failures | N, I, E, X | 5 / 5 / 0 / 0 / 0 |
| [EventPlanningFacadeTest](ai-event-planner/src/test/java/com/eventplanner/facade/EventPlanningFacadeTest.java) | Facade, EventService; creation and ID validation | N, I, X | 3 / 3 / 0 / 0 / 0 |
| [ExecutionWorkflowTest](ai-event-planner/src/test/java/com/eventplanner/facade/ExecutionWorkflowTest.java) | Facade, TaskService, ScheduleService; drafts, approvals and recovery | N, B, I, E, X | 5 / 5 / 0 / 0 / 0 |
| [MilestoneFourTest](ai-event-planner/src/test/java/com/eventplanner/facade/MilestoneFourTest.java) | Facade, AdaptivePlanningService; changes, scenarios, FAQ and reports | N, B, I, E, X | 19 / 19 / 0 / 0 / 0 |
| [PlanningWorkflowTest](ai-event-planner/src/test/java/com/eventplanner/facade/PlanningWorkflowTest.java) | Controller, facade, agent; ideas, concepts, blueprints and ownership | N, I, E, X | 3 / 3 / 0 / 0 / 0 |
| [BudgetServiceTest](ai-event-planner/src/test/java/com/eventplanner/service/BudgetServiceTest.java) | BudgetService; exact totals, limits, invalid prices and approval | N, B, I | 6 / 6 / 0 / 0 / 0 |
| [EventServiceTest](ai-event-planner/src/test/java/com/eventplanner/service/EventServiceTest.java) | EventService; create, retrieve, list and delete | N, B, I | 14 / 14 / 0 / 0 / 0 |
| [ScheduleServiceTest](ai-event-planner/src/test/java/com/eventplanner/service/ScheduleServiceTest.java) | ScheduleService; overlaps, availability and bounds | N, B, I | 4 / 4 / 0 / 0 / 0 |
| [TaskServiceTest](ai-event-planner/src/test/java/com/eventplanner/service/TaskServiceTest.java) | TaskService; assignments, workload and validation | N, B, I | 5 / 5 / 0 / 0 / 0 |
| [VenueServiceTest](ai-event-planner/src/test/java/com/eventplanner/service/VenueServiceTest.java) | VenueService; fit, capacity and unknown evidence | N, B | 3 / 3 / 0 / 0 / 0 |
| [BlueprintSelectionPersistenceTest](ai-event-planner/src/test/java/com/eventplanner/storage/BlueprintSelectionPersistenceTest.java) | JsonPlanRepository, facade; selection, compatibility and failed save | N, I, E, X | 4 / 4 / 0 / 0 / 0 |
| [PersistenceTest](ai-event-planner/src/test/java/com/eventplanner/storage/PersistenceTest.java) | JsonPlanRepository, PlanDataMapper, facade; graphs, drafts, rollback and locking | N, B, I, E, X | 15 / 15 / 0 / 0 / 0 |
| [PlacesAPIClientTest](ai-event-planner/src/test/java/com/eventplanner/tool/PlacesAPIClientTest.java) | PlacesAPIClient; injected transport, mapping, failures and interruption | N, B, I, E | 6 / 6 / 0 / 0 / 0 |
| [BlueprintSelectionCLITest](ai-event-planner/src/test/java/com/eventplanner/view/BlueprintSelectionCLITest.java) | CLI, controller, facade; selection, approval and cancellation | N, X | 1 / 1 / 0 / 0 / 0 |
| [CommercialCLITest](ai-event-planner/src/test/java/com/eventplanner/view/CommercialCLITest.java) | CLI, controller, facade; budget and venue workflows | N, I, E, X | 4 / 4 / 0 / 0 / 0 |
| [EventPlanningCLITest](ai-event-planner/src/test/java/com/eventplanner/view/EventPlanningCLITest.java) | CLI, controller, facade; event creation, deletion and invalid input | N, I, E, X | 5 / 5 / 0 / 0 / 0 |
| [ExecutionCLITest](ai-event-planner/src/test/java/com/eventplanner/view/ExecutionCLITest.java) | CLI, controller, facade; tasks, schedules and approval | N, I, E, X | 4 / 4 / 0 / 0 / 0 |
| [PlanningCLITest](ai-event-planner/src/test/java/com/eventplanner/view/PlanningCLITest.java) | CLI, controller, facade; ideas, constraints and generation | N, I, E, X | 2 / 2 / 0 / 0 / 0 |
| [DisplayNamesTest](ai-event-planner/src/test/java/com/eventplanner/view/gui/DisplayNamesTest.java) | DisplayNames; duplicate labels and reference resolution | N, B | 2 / 2 / 0 / 0 / 0 |
| [GuiSessionTest](ai-event-planner/src/test/java/com/eventplanner/view/gui/GuiSessionTest.java) | GuiSession, GuiInputs, controller; selection and form validation | N, I, X | 5 / 5 / 0 / 0 / 0 |
| [JavaFxSmokeTest](ai-event-planner/src/test/java/com/eventplanner/view/gui/JavaFxSmokeTest.java) | App/dashboard/panels and background UI workflows | X; skipped | 14 / 0 / 0 / 0 / 14 |
| [PartBWorkflowTest](ai-event-planner/src/test/java/com/eventplanner/view/gui/PartBWorkflowTest.java) | PartBWorkflow, facade; scenario previews and post-event input | N, I, E, X | 5 / 5 / 0 / 0 / 0 |

## Assessment and limitations

- Event creation/retrieval and validation are covered by EventServiceTest, EventPlanningFacadeTest, CLI tests and PersistenceTest. Idea/constraint storage and generated concept ownership are covered by PlanningWorkflowTest, PlanningCLITest and EvalSessionTest.
- Task generation uses fake model output in ExecutionAgentTest; assignment and approval are exercised by TaskServiceTest and ExecutionWorkflowTest. ScheduleServiceTest checks overlap, adjacent times and resource availability; ExecutionWorkflowTest checks draft/approval behavior. BudgetServiceTest checks decimal totals, shortfalls, currency and invalid/unknown amounts; CommercialWorkflowTest covers approval and preservation of prior state.
- Draft acceptance, rejection/cancellation and rollback are tested across BlueprintSelectionTest, ExecutionWorkflowTest, CommercialWorkflowTest, MilestoneFourTest and persistence tests. JsonPlanRepository tests cover round trips, locks, external changes and save failures using temporary local storage.
- EvalSessionTest covers supported routing, invalid inputs, active-event continuity, two independent in-memory sessions, and a simulated provider failure followed by successful later commands. These do not prove isolation of separate OS processes or exercise every route. EvalTelemetryTest checks a local HTTP success and rejection, no-export status, fake model recovery and clock-driven retry budget; it does not establish successful real-provider or KUMA model-content capture. No dedicated automated EvalMain JSON-line subprocess test is included; earlier local preflight exercised the process protocol separately.
- EventPlanningAgentTest, CommercialAgentTest and ExecutionAgentTest use model doubles to verify bounded structured-output retries and no retry on provider failure. GeminiLifecycleTest simulates timeout and checks a subsequent call; the SDK's real network timeout and an end-to-end 120-second deadline remain unverified.
- Fourteen JavaFxSmokeTest cases were skipped because `gui.smoke` was false: actual stage rendering, panel interaction and background-thread UI behavior remain unverified in this run. GeminiSmokeTest was skipped because `gemini.smoke` was false: a real Gemini fusion/blueprint operation was not tested. Other deterministic GUI/session tests did run.
- No new production defect was identified or fixed in this testing pass. No coverage percentage was measured. The local fake HTTP server in EvalTelemetryTest is not a hosted service; it does not validate a real OTLP receiver or real Gemini. The integration's trace bodies are intentionally omitted and timeout enforcement is cooperative, not a hard cancellation guarantee.
