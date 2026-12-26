package generator;

import java.util.List;

/** What a test case will do, or why it could not be planned. */
public record Plan(TestCase testCase, List<Stage> stages, String source, List<String> problems, List<String> notes) {

    /** The actions for one line of the sheet; the line itself becomes a comment in the generated test. */
    public record Stage(String text, List<Action> actions) { }

    public boolean usable() { return problems.isEmpty(); }

    public List<Action> actions() {
        return stages.stream().flatMap(s -> s.actions().stream()).toList();
    }
}
