package com.eventplanner.eval;

import com.eventplanner.facade.EventPlanningFacade;
import com.eventplanner.model.Event;
import com.eventplanner.ai.PlanningException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/** Explicit command grammar. No operation is inferred from an ambiguous request. */
public final class EvalSession {
    private final EventPlanningFacade facade;
    private String active;
    public EvalSession(EventPlanningFacade facade) { this.facade = Objects.requireNonNull(facade); }

    public String answer(String input) {
        String s = input.strip();
        String lower = s.toLowerCase(Locale.ROOT);
        try {
            var translated = BoundedRequests.parse(s);
            if (translated != null) {
                if (translated.guidance() != null) return translated.guidance();
                var responses = new ArrayList<String>();
                for (String command : translated.commands()) {
                    String result = answer(command);
                    responses.add(result);
                    if (result.startsWith("Could not complete request:") || result.startsWith("Provide ") || result.startsWith("All supplied")) break;
                }
                return String.join("\n", responses);
            }
            if (lower.equals("help")) return "Commands: event create | name | type | location | start | attendance | budget [| end]; event list; event select | id; event view; idea add | organizer | text; idea list; constraint add | text; constraint list; ideas synthesize; concepts list; blueprints generate | concept id | priority; blueprints list; blueprint select | id; blueprint approve; tasks generate/list/approve; schedule build/view/conflicts/approve; budget generate | priority; budget view/validate/approve; faq | question.";
            if (lower.equals("event list") || lower.equals("list events") || lower.equals("show my events"))
                return facade.listEvents().stream().map(this::eventText).collect(Collectors.joining("\n", "Events:\n", ""));
            String[] parts = Arrays.stream(s.split("\\|", -1)).map(String::strip).toArray(String[]::new);
            String command = parts[0].toLowerCase(Locale.ROOT);
            if (command.equals("event create")) {
                if (parts.length != 7 && parts.length != 8) return "Provide event create | name | type | location | start (ISO date-time) | attendance | budget [| end].";
                for (int i = 1; i < parts.length; i++) if (parts[i].isEmpty()) return "All supplied event fields must be nonempty.";
                var start = LocalDateTime.parse(parts[4]);
                int attendance = Integer.parseInt(parts[5]); double budget = Double.parseDouble(parts[6]);
                Event e = parts.length == 8 ? facade.createEventWithEnd(parts[1], parts[2], parts[3], start, LocalDateTime.parse(parts[7]), attendance, budget)
                        : facade.createEvent(parts[1], parts[2], parts[3], start, attendance, budget);
                active = e.getId(); return "Created and selected " + eventText(e);
            }
            if (command.equals("event select")) { require(parts, 2, "event select | id"); facade.viewEvent(parts[1]); active = parts[1]; return "Selected " + eventText(facade.viewEvent(active)); }
            if (lower.equals("event view") || lower.equals("show event") || lower.equals("show my event")) return eventText(facade.viewEvent(active()));
            if (command.equals("idea add")) { require(parts, 3, "idea add | organizer | text"); return "Added idea: " + facade.addIdea(active(), parts[1], parts[2]); }
            if (command.equals("constraint add")) { require(parts, 2, "constraint add | text"); facade.addConstraint(active(), parts[1]); return "Constraint added."; }
            if (command.equals("blueprints generate")) { require(parts, 3, "blueprints generate | concept id | priority"); return "Blueprints: " + facade.generateBlueprints(active(), parts[1], parts[2]); }
            if (command.equals("blueprint select")) { require(parts, 2, "blueprint select | id"); facade.selectBlueprint(active(), parts[1]); return "Blueprint selected; approval is still required."; }
            if (command.equals("budget generate")) { require(parts, 2, "budget generate | priority"); return "Budget draft: " + facade.generateBudget(active(), parts[1]); }
            if (command.equals("faq")) { require(parts, 2, "faq | question"); return facade.askFaq(active(), parts[1]); }
            if (parts.length != 1) return "Unsupported request. Type help for supported commands.";
            return switch (lower) {
                case "idea list", "list ideas", "show ideas" -> "Ideas: " + facade.listIdeas(active());
                case "constraint list", "list constraints", "show constraints" -> "Constraints: " + facade.listConstraints(active());
                case "ideas synthesize", "synthesize ideas" -> "Concepts: " + facade.fuseIdeas(active());
                case "concepts list", "list concepts" -> "Concepts: " + facade.listConcepts(active());
                case "blueprints list", "list blueprints" -> "Blueprints: " + facade.listBlueprints(active());
                case "blueprint approve" -> { facade.approveBlueprint(active()); yield "Blueprint approved."; }
                case "tasks generate", "generate tasks" -> "Task draft: " + facade.generateTasks(active());
                case "tasks list", "list tasks" -> "Tasks: " + facade.listTasks(active()) + "; warnings: " + facade.taskWarnings(active());
                case "tasks approve", "approve tasks" -> { facade.approveTasks(active()); yield "Tasks approved."; }
                case "schedule build", "generate schedule" -> "Schedule draft: " + facade.buildSchedule(active());
                case "schedule view", "show schedule" -> "Schedule: " + facade.viewSchedule(active());
                case "schedule conflicts", "check schedule conflicts" -> "Schedule conflicts: " + facade.scheduleConflicts(active());
                case "schedule approve", "approve schedule" -> { facade.approveSchedule(active()); yield "Schedule approved."; }
                case "budget view", "show budget" -> "Budget: " + facade.viewBudget(active());
                case "budget validate", "validate budget" -> "Budget validation: " + facade.validateBudget(active()) + "; total: " + facade.budgetTotal(active()) + "; remaining: " + facade.budgetRemaining(active());
                case "budget approve", "approve budget" -> { facade.approveBudget(active()); yield "Budget approved."; }
                default -> "Unsupported or incomplete request. Type help for supported commands and required fields.";
            };
        } catch (IllegalArgumentException | IllegalStateException | java.time.DateTimeException | PlanningException ex) {
            return "Could not complete request: " + ex.getMessage();
        }
    }
    private String active() { if (active == null) throw new IllegalArgumentException("Create or explicitly select an event first."); return active; }
    private static void require(String[] parts, int count, String usage) {
        if (parts.length != count || Arrays.stream(parts).skip(1).anyMatch(String::isBlank)) throw new IllegalArgumentException("Use " + usage + ".");
    }
    private String eventText(Event e) { return e.getId() + " | " + e.getName() + " | " + e.getType() + " | " + e.getLocation() + " | " + e.getDateTime() + " | attendance " + e.getExpectedAttendance() + " | budget " + e.getTotalBudget(); }
}
