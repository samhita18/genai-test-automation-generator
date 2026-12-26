package generator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Asks an LLM to plan a case the rules could not read. The model picks from a fixed list of actions and never writes
 * code. Its answer is validated; if it fails, the errors are sent back once, and after that the case is reported.
 */
public final class LlmPlanner {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final AppMap app;
    private final LlmClient llm;
    private final PlanValidator validator;

    public LlmPlanner(AppMap app, LlmClient llm) {
        this.app = app;
        this.llm = llm;
        this.validator = new PlanValidator(app);
    }

    public Plan plan(TestCase test) {
        String request = describe(test);
        List<String> problems = List.of();
        for (int attempt = 0; attempt < 2; attempt++) {
            String prompt = problems.isEmpty() ? request
                    : request + "\n\nYour last answer was rejected: " + String.join("; ", problems) + ". Fix it.";
            try {
                List<Plan.Stage> stages = parse(llm.chat(systemPrompt(), prompt));
                problems = validator.check(test, stages.stream().flatMap(s -> s.actions().stream()).toList());
                if (problems.isEmpty()) {
                    return new Plan(test, stages, "llm:" + llm.model(), List.of(),
                            List.of("Planned by an LLM: review it before relying on it."));
                }
            } catch (IOException e) {
                return failed(test, List.of("LLM not available: " + e.getMessage()));
            } catch (IllegalArgumentException e) {
                problems = List.of(String.valueOf(e.getMessage()));
            }
        }
        return failed(test, problems.stream().map(p -> "LLM plan rejected: " + p).toList());
    }

    private Plan failed(TestCase test, List<String> problems) {
        return new Plan(test, List.of(), "llm:" + llm.model(), problems, List.of());
    }

    String systemPrompt() {
        StringBuilder pages = new StringBuilder();
        app.pages().forEach((name, page) -> {
            pages.append("- ").append(name).append(" (").append(String.join(", ", page.names())).append("): ");
            page.elements().forEach((element, e) -> pages.append(element).append(" [").append(e.kind()).append("] "));
            pages.append("\n");
        });
        return """
                You turn a manual test case into a list of actions for a browser test.
                Return only JSON: {"stages":[{"text":"<the step>","actions":[{"type":"...","page":"...","element":"...","value":"..."}]}]}

                Action types:
                LOGIN (signs in with the case's own username and password)
                OPEN, NAVIGATE, CHECK_PAGE, CHECK_TITLE, CHECK_PAGE_ELEMENTS: need page
                FILL: needs page, element [input], value
                CLICK: needs page, element [button]
                CHECK_VISIBLE, CHECK_NOT_VISIBLE: need page, element
                CHECK_RESULTS_CONTAIN, CHECK_RESULTS_MATCH: need page, element [list], value
                LOGOUT, CHECK_NAVIGATION: need nothing else

                Pages and elements (use only these):
                %s
                Rules:
                - Every value must be copied from the test case. Never invent data.
                - If the precondition says the user is logged in, start with LOGIN.
                - The last stage must check the expected result.
                """.formatted(pages);
    }

    private static String describe(TestCase t) {
        return "Precondition: %s\nScenario: %s\nTest data: %s\nSteps:\n- %s\nExpected: %s".formatted(
                t.preConditions(), t.summary(), t.data(), String.join("\n- ", t.steps()), t.expected());
    }

    private static List<Plan.Stage> parse(String answer) {
        List<Plan.Stage> stages = new ArrayList<>();
        try {
            for (JsonNode stage : JSON.readTree(answer).path("stages")) {
                List<Action> actions = new ArrayList<>();
                for (JsonNode a : stage.path("actions")) {
                    actions.add(new Action(type(a.path("type").asText()), text(a, "page"), text(a, "element"), text(a, "value")));
                }
                stages.add(new Plan.Stage(stage.path("text").asText(), actions));
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("the answer was not valid JSON");
        }
        return stages;
    }

    private static Action.Type type(String name) {
        return Arrays.stream(Action.Type.values()).filter(t -> t.name().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("unknown action type: " + name));
    }

    private static String text(JsonNode node, String field) {
        return node.hasNonNull(field) ? node.get(field).asText() : null;
    }
}
