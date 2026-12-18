package com.eventplanner.eval;

import com.eventplanner.facade.EventPlanningFacade;
import com.eventplanner.service.EventService;
import com.eventplanner.storage.InMemoryPlanRepository;
import com.eventplanner.agent.EventPlanningAgent;
import com.eventplanner.ai.PlanningException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EvalSessionTest {
    @Test void separateCasesDoNotShareEventsSelectionOrIdeas() {
        try (var first = new EventPlanningFacade(new EventService(), new InMemoryPlanRepository());
             var second = new EventPlanningFacade(new EventService(), new InMemoryPlanRepository())) {
            var caseOne = new EvalSession(first);
            var caseTwo = new EvalSession(second);
            caseOne.answer("event create | First | social | Toronto | 2027-04-10T18:00 | 20 | 500");
            caseOne.answer("idea add | Alex | Music");
            String firstId = first.listEvents().get(0).getId();
            assertTrue(caseTwo.answer("event list").strip().equals("Events:"));
            assertTrue(caseTwo.answer("idea list").contains("select an event"));
            assertTrue(caseTwo.answer("event select | " + firstId).contains("No event found"));
            assertTrue(second.listEvents().isEmpty());
            assertTrue(caseOne.answer("list ideas").contains("Music"));
        }
    }
    @Test void failedModelOperationPreservesStateAndLaterCommandsStillWork() {
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        var agent = new EventPlanningAgent(prompt -> { calls.incrementAndGet(); throw new PlanningException("Provider unavailable"); });
        try (var facade = new EventPlanningFacade(new EventService(), agent, q -> { throw new AssertionError(); }, q -> { throw new AssertionError(); })) {
            var session = new EvalSession(facade);
            session.answer("event create | Gala | social | Toronto | 2027-04-10T18:00 | 20 | 500");
            session.answer("idea add | Alex | Music");
            assertTrue(session.answer("ideas synthesize").contains("Provider unavailable"));
            assertEquals(1, calls.get());
            assertTrue(session.answer("list ideas").contains("Music"));
            assertTrue(session.answer("concepts list").equals("Concepts: []"));
            assertTrue(session.answer("constraint add | Accessible entry").contains("added"));
            assertTrue(session.answer("constraint list").contains("Accessible entry"));
        }
    }
    @Test void stateFollowsInputsAndApprovalsRequireDrafts() {
        try (var facade = new EventPlanningFacade(new EventService(), new InMemoryPlanRepository())) {
            var session = new EvalSession(facade);
            assertTrue(session.answer("event create | Gala | social | Toronto | 2027-04-10T18:00 | 20 | 500").contains("Created"));
            assertTrue(session.answer("idea add | Alex | Music").contains("Added idea"));
            assertTrue(session.answer("list ideas").contains("Music"));
            assertTrue(session.answer("approve tasks").contains("No task draft"));
            assertTrue(facade.listTasks(facade.listEvents().get(0).getId()).isEmpty());
            assertTrue(session.answer("show my event").contains("Gala"));
        }
    }
    @Test void invalidAndUnsupportedInputsDoNotCreateEvents() {
        try (var facade = new EventPlanningFacade(new EventService(), new InMemoryPlanRepository())) {
            var session = new EvalSession(facade);
            assertTrue(session.answer("event create | missing").contains("Provide"));
            assertTrue(session.answer("event create | Gala | social | Toronto | 2027-04-10T18:00 | -1 | 500").contains("Could not"));
            assertTrue(session.answer("idea list").contains("select an event"));
            assertTrue(session.answer("book me a venue").contains("Unsupported"));
            assertTrue(facade.listEvents().isEmpty());
        }
    }
}
