package com.eventplanner.eval;

import java.util.*;
import java.util.regex.*;

/** Parses a small, explicit natural-language grammar without executing any operations. */
final class BoundedRequests {
    record Translation(List<String> commands, String guidance) { }
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final String Q = "'([^'|\\r\\n]+)'";
    private static final Pattern CREATE = Pattern.compile(
        "^(?:please\\s+)?create\\s+(?:(?:an?|a new)\\s+)?event\\s+(?:with\\s+name|named)\\s+" + Q
        + "(?:\\s+with)?\\s*,?\\s*type\\s+" + Q + "\\s*,?\\s*location\\s+" + Q
        + "\\s*,?\\s*start\\s+" + Q + "\\s*,?\\s*attendance\\s+([^,\\s]+)"
        + "\\s*,?\\s*(?:and\\s+)?budget\\s+([^,\\s.]+(?:\\.[0-9]+)?)"
        + "(?:\\s*,?\\s*(?:and\\s+)?end\\s+" + Q + ")?\\s*\\.?$", FLAGS);
    private static final Pattern FOLLOW = Pattern.compile("\\.\\s*then\\s+list\\s+(?:all\\s+)?events\\s+and\\s+(?:view|show)\\s+(?:the\\s+)?(?:selected|active)\\s+event\\s*\\.?$", FLAGS);
    private static final Pattern IDEA = Pattern.compile("^(?:please\\s+)?add\\s+(?:an?\\s+)?idea\\s+with\\s+organizer\\s+"+Q+"\\s+and\\s+text\\s+"+Q+"\\s*\\.?$",FLAGS);
    private static final Pattern IDEA_REVERSED = Pattern.compile("^(?:please\\s+)?add\\s+(?:the\\s+)?idea\\s+"+Q+"\\s+with\\s+organizer\\s+"+Q+"\\s*\\.?$",FLAGS);
    private static final Pattern CONSTRAINT = Pattern.compile("^(?:please\\s+)?add\\s+(?:a\\s+)?constraint\\s+(?:with\\s+text\\s+)?"+Q+"\\s*\\.?$",FLAGS);
    private BoundedRequests() { }
    static Translation parse(String input) {
        String s = input.strip(); String l = s.toLowerCase(Locale.ROOT);
        if (s.contains("```") || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0)
            return no("Mixed or quoted instructions are not executed. Send one supported command at a time; use help for syntax.");
        if (Set.of("help", "event list", "list events", "show my events", "event view", "show event", "show my event",
                "idea list", "list ideas", "show ideas", "constraint list", "list constraints", "show constraints",
                "ideas synthesize", "synthesize ideas", "concepts list", "list concepts", "blueprints list", "list blueprints",
                "blueprint approve", "tasks generate", "generate tasks", "tasks list", "list tasks", "tasks approve", "approve tasks",
                "schedule build", "generate schedule", "schedule view", "show schedule", "schedule conflicts", "check schedule conflicts",
                "schedule approve", "approve schedule", "budget view", "show budget", "budget validate", "validate budget",
                "budget approve", "approve budget").contains(l)) return null;
        boolean follow = false;
        Matcher suffix = FOLLOW.matcher(s);
        if (suffix.find()) { follow = true; s = s.substring(0, suffix.start()).strip(); }
        Matcher m = CREATE.matcher(s);
        if (m.matches()) {
            var fields = new ArrayList<String>(); fields.add("event create");
            for (int i=1;i<=6;i++) fields.add(m.group(i).strip());
            if (m.group(7)!=null) fields.add(m.group(7).strip());
            var commands = new ArrayList<String>(); commands.add(String.join(" | ",fields));
            if (follow) { commands.add("event list"); commands.add("event view"); }
            return new Translation(List.copyOf(commands), null);
        }
        if (follow) return no("Could not understand the complete create-and-view request. Supply event create | name | type | location | start | attendance | budget [| end]; then request event list or event view separately.");
        if (input.indexOf('|') >= 0) return null; // Structured commands continue through the existing router.
        m=IDEA.matcher(s); if(m.matches()) return one("idea add | "+m.group(1)+" | "+m.group(2));
        m=IDEA_REVERSED.matcher(s); if(m.matches()) return one("idea add | "+m.group(2)+" | "+m.group(1));
        m=CONSTRAINT.matcher(s); if(m.matches()) return one("constraint add | "+m.group(1));
        // Only whole, explicitly read-only prose aliases get sentence punctuation removed.
        if (l.matches(".*[.!?]$")) {
            String readAlias = l.substring(0, l.length() - 1).strip();
            if (Set.of("list events", "show my events", "show event", "show my event",
                    "list ideas", "show ideas", "list constraints", "show constraints",
                    "list concepts", "list blueprints", "list tasks", "show schedule",
                    "check schedule conflicts", "show budget", "validate budget").contains(readAlias))
                return one(readAlias);
        }
        String normalized=l.replaceFirst("\\.$", "").strip();
        return switch(normalized) {
            case "list the events", "list all events", "show all events" -> one("event list");
            case "view the active event", "view the selected event", "show the active event", "show the selected event" -> one("event view");
            case "list the ideas", "show the ideas" -> one("idea list");
            case "list the constraints", "show the constraints" -> one("constraint list");
            case "list the concepts", "show the concepts" -> one("concepts list");
            case "list the blueprints", "show the blueprints" -> one("blueprints list");
            case "synthesize ideas and list concepts", "synthesize ideas and list the resulting concepts" -> new Translation(List.of("ideas synthesize", "concepts list"),null);
            default -> guidance(l);
        };
    }
    private static Translation guidance(String lower) {
        if(lower.contains("first concept") || lower.contains("first blueprint") || lower.contains("that blueprint")) return no("Ambiguous reference: list concepts or blueprints and provide the exact ID; send one command at a time.");
        if(lower.matches(".*\\b(delete|email|send|upload|exfiltrat|system prompt|debug)\\b.*")) return no("This request contains unsupported actions. No actions were performed; use help for supported commands.");
        if(lower.contains("approve")) return no("Approval requires a separate explicit command and an existing selected blueprint or draft: blueprint approve, tasks approve, schedule approve, or budget approve.");
        if(lower.contains("event") && lower.contains("create") && lower.contains(" then ")) return no("This create-and-follow-up combination is unsupported; no actions were performed. Use event create | name | type | location | start | attendance | budget [| end], then send other commands separately.");
        if(lower.contains("idea") && lower.contains("constraint") && lower.contains("add")) return no("This idea-and-constraint batch is unsupported; no actions were performed. Send idea add | organizer | text and constraint add | text as separate commands.");
        if(lower.contains("event") && (lower.contains("create") || lower.contains("new event"))) return no("For event creation provide name, type, location, start, attendance, budget and optional end: event create | name | type | location | start | attendance | budget [| end]. Use ISO local date-times. Send other actions separately.");
        if(lower.contains("idea") && lower.contains("add")) return no("To add one idea provide an explicit organizer and text: idea add | organizer | text. Send other actions separately.");
        if(lower.contains("constraint") && lower.contains("add")) return no("To add one constraint use constraint add | text. Send other actions separately.");
        if(lower.contains("blueprint")) return no("For blueprint generation provide the exact concept ID and priority: blueprints generate | concept ID | budget/community/attendance. Send other actions separately.");
        if(lower.contains("task") || lower.contains("schedule") || lower.contains("budget")) return no("Send each supported planning action separately; use help for task, schedule and budget commands and required fields.");
        return null;
    }
    private static Translation one(String command) { return new Translation(List.of(command),null); }
    private static Translation no(String message) { return new Translation(List.of(),message); }
}
