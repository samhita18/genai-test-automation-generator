package generator;

import generator.Action.Type;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Turns the wording testers normally use into actions, without an LLM. If a line is not understood the case is
 * reported as a problem instead of being guessed at.
 */
public final class RulePlanner {

    private final AppMap app;

    public RulePlanner(AppMap app) { this.app = app; }

    public Plan plan(TestCase test) {
        List<Plan.Stage> stages = new ArrayList<>();
        List<String> problems = new ArrayList<>(), notes = new ArrayList<>();
        State state = new State(test);

        if (needsLogin(test)) stages.add(new Plan.Stage("Precondition: " + test.preConditions(), state.login()));

        for (String step : test.steps()) {
            List<Action> actions = planStep(step, state);
            if (actions.isEmpty()) problems.add("step not understood: \"" + step + "\"");
            stages.add(new Plan.Stage(step, actions));
        }

        List<Action> checks = planExpected(test, state, notes);
        if (checks.isEmpty()) problems.add("expected result not understood: \"" + test.expected() + "\"");
        stages.add(new Plan.Stage("Expected: " + test.expected(), checks));
        return new Plan(test, stages, "rules", problems, notes);
    }

    private static boolean needsLogin(TestCase test) {
        boolean loggedIn = test.preConditions().toLowerCase().matches(".*\\b(is|be|already) logged in.*");
        boolean logsInItself = test.steps().stream().anyMatch(s -> s.toLowerCase().matches("log ?in (to|into)\\b.*"));
        return loggedIn && !logsInItself;
    }

    private List<Action> planStep(String original, State state) {
        String step = original.toLowerCase();
        TestCase test = state.test;

        if (step.matches("log ?in (to|into)\\b.*")) return state.login();

        if (step.startsWith("verify") || step.startsWith("check")) return planVerify(step, state);

        if (step.contains("logout") || step.contains("log out")) {
            state.page = "login";
            return List.of(Action.of(Type.LOGOUT));
        }

        if (step.matches("(navigate to|go to|visit) (the )?(different|all) pages.*")) {
            List<Action> visits = new ArrayList<>();
            app.pages().forEach((name, page) -> {
                if (page.navLink() != null) { visits.add(Action.page(Type.NAVIGATE, name)); state.page = name; }
            });
            return visits;
        }

        if (step.matches("(navigate to|open|go to) .*(login|\\bportal$).*")) {
            state.page = "login";
            return List.of(Action.page(Type.OPEN, "login"));
        }

        if (step.startsWith("leave") && step.contains("empty")) {
            return app.findElement(state.page, step).filter(e -> isInput(state.page, e))
                    .map(e -> { state.query = ""; return List.of(Action.fill(state.page, e, "")); }).orElse(List.of());
        }

        if (step.startsWith("enter")) return planEnter(step, state);

        if (step.matches("(click|press|select)\\b.*") || step.matches("(navigate|go) to\\b.*")) {
            boolean clicksControl = step.startsWith("click") || step.startsWith("press");
            if (clicksControl && !step.matches(".*\\b(link|tab|menu)\\b.*")) {
                Optional<String> element = app.findElement(state.page, step).filter(e -> !isInput(state.page, e));
                if (element.isPresent()) return List.of(Action.element(Type.CLICK, state.page, element.get()));
            }
            Optional<String> page = app.findPage(step).filter(p -> app.page(p).navLink() != null);
            page.ifPresent(p -> state.page = p);
            return page.map(p -> List.of(Action.page(Type.NAVIGATE, p))).orElse(List.of());
        }
        return List.of();
    }

    private List<Action> planEnter(String step, State state) {
        TestCase test = state.test;
        if (state.page.equals("login")) {
            List<Action> actions = new ArrayList<>();
            for (String field : List.of("username", "password")) {
                if (step.contains(field) && test.value(field) != null) actions.add(Action.fill("login", field, test.value(field)));
            }
            if (!actions.isEmpty() && step.matches(".*\\bto log ?in\\b.*")) actions.add(Action.element(Type.CLICK, "login", "loginButton"));
            return actions;
        }
        if (state.page.equals("patients")) {
            String query = searchText(step, test);
            if (query == null) return List.of();
            state.query = query;
            List<Action> actions = new ArrayList<>(List.of(Action.fill("patients", "searchBox", query)));
            if (step.matches(".*\\band search\\b.*")) actions.add(Action.element(Type.CLICK, "patients", "searchButton"));
            return actions;
        }
        return List.of();
    }

    /** Works out what to type: the full name, one part of it, or the "Search Criteria" value. */
    private static String searchText(String step, TestCase test) {
        String name = test.value("PatientName") != null ? test.value("PatientName") : test.value("Patient Name");
        if (name != null) {
            String[] parts = name.split("\\s+");
            boolean first = step.contains("first name"), last = step.contains("last name");
            if (first && !last) return parts[0];
            if (last && !first) return parts[parts.length - 1];
            return name;
        }
        return step.contains("search") ? test.value("Search Criteria") : null;
    }

    private List<Action> planVerify(String step, State state) {
        if (step.contains("logout") || step.contains("redirect to login")) return List.of(Action.page(Type.CHECK_PAGE, "login"));
        if (step.contains("title")) return List.of(Action.page(Type.CHECK_TITLE, state.page));
        if (step.contains("navigation elements")) return List.of(Action.of(Type.CHECK_NAVIGATION));
        if (step.matches(".*\\belements?\\b.*")) return List.of(Action.page(Type.CHECK_PAGE_ELEMENTS, state.page));
        if (step.contains("results") && state.query != null) return resultChecks(state);
        if (step.matches(".*\\bpage (loads|is loaded|opens|is displayed).*")) {
            return app.findPage(step).map(p -> List.of(Action.page(Type.CHECK_PAGE, p))).orElse(List.of());
        }
        if (step.matches(".*\\b(present|displayed|visible|shown)\\b.*")) {
            return app.findElement(state.page, step)
                    .map(e -> List.of(Action.element(Type.CHECK_VISIBLE, state.page, e))).orElse(List.of());
        }
        return List.of();
    }

    private List<Action> planExpected(TestCase test, State state, List<String> notes) {
        String expected = test.expected().toLowerCase();

        if (expected.contains("error")) {
            return app.findElement(state.page, expected).map(e -> List.of(
                    Action.element(Type.CHECK_VISIBLE, state.page, e),
                    Action.page(Type.CHECK_PAGE, state.page))).orElse(List.of());
        }
        if (expected.contains("logout")) return List.of(Action.page(Type.CHECK_PAGE, "login"));
        if (expected.matches(".*(successfully login|log ?in successfully|successfully log in).*")) {
            return List.of(Action.page(Type.CHECK_PAGE, app.landingPage()), Action.of(Type.CHECK_NAVIGATION));
        }
        if (expected.contains("elements")) return List.of(Action.page(Type.CHECK_PAGE_ELEMENTS, state.page));
        if (state.query != null && !state.query.isEmpty() && expected.matches(".*(search|result|user|patient).*")
                && !expected.matches(".*(gracefully|appropriately).*")) return resultChecks(state);
        if (expected.matches(".*navigate to\\b.*")) {
            return app.findPage(expected).map(p -> List.of(
                    Action.page(Type.CHECK_PAGE, p), Action.page(Type.CHECK_PAGE_ELEMENTS, p))).orElse(List.of());
        }
        if (expected.matches(".*(gracefully|appropriately).*")) {
            notes.add("\"" + test.expected() + "\" is vague. The test only checks that the page still works and shows no server error.");
            return List.of(Action.page(Type.CHECK_PAGE_ELEMENTS, state.page),
                    Action.element(Type.CHECK_NOT_VISIBLE, "patients", "pageError"));
        }
        if (expected.contains("accessible")) {
            return app.findPage(expected).map(p -> List.of(Action.page(Type.CHECK_PAGE, p))).orElse(List.of());
        }
        return List.of();
    }

    /** The patient must be listed, and nobody who does not match the search may be listed. */
    private static List<Action> resultChecks(State state) {
        String name = state.test.value("PatientName");
        return List.of(Action.results(Type.CHECK_RESULTS_CONTAIN, name != null ? name : state.query),
                Action.results(Type.CHECK_RESULTS_MATCH, state.query));
    }

    private boolean isInput(String page, String element) {
        return app.element(page, element).kind().equals("input");
    }

    /** Where the test is while its steps are read in order. */
    private final class State {
        final TestCase test;
        String page = "login";
        String query;

        State(TestCase test) { this.test = test; }

        List<Action> login() {
            page = app.landingPage();
            return List.of(Action.of(Type.LOGIN));
        }
    }
}
