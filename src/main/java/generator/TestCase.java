package generator;

import java.util.List;
import java.util.Map;

/** One row of the test-case sheet. */
public record TestCase(String id, String className, String methodName, String preConditions, String summary,
                       Map<String, String> data, List<String> steps, String expected) {

    /** A value from the Test Data column, looked up by its (case-insensitive) label. */
    public String value(String label) {
        return data.get(label.toLowerCase());
    }

    /** Everything the author wrote, used to check that an LLM did not invent a value. */
    public String allText() {
        return String.join("\n", summary, preConditions, String.join("\n", steps), expected, String.join("\n", data.values()));
    }
}
