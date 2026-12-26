package generator;

/**
 * One thing a test does. Steps are first turned into these, and only then into Java, so neither the rules
 * nor the LLM can produce anything outside this list.
 */
public record Action(Type type, String page, String element, String value) {

    public enum Type {
        LOGIN, OPEN, FILL, CLICK, NAVIGATE, LOGOUT,
        CHECK_PAGE, CHECK_TITLE, CHECK_VISIBLE, CHECK_NOT_VISIBLE, CHECK_PAGE_ELEMENTS, CHECK_NAVIGATION,
        CHECK_RESULTS_CONTAIN, CHECK_RESULTS_MATCH;

        public boolean isCheck() { return name().startsWith("CHECK"); }
    }

    static Action of(Type type) { return new Action(type, null, null, null); }
    static Action page(Type type, String page) { return new Action(type, page, null, null); }
    static Action element(Type type, String page, String element) { return new Action(type, page, element, null); }
    static Action fill(String page, String element, String value) { return new Action(Type.FILL, page, element, value); }
    static Action results(Type type, String value) { return new Action(type, "patients", "results", value); }
}
