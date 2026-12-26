package generator;

import generator.Action.Type;

import java.util.ArrayList;
import java.util.List;

/** Checks every plan, whoever made it. An LLM plan that fails here never becomes code. */
public final class PlanValidator {

    private final AppMap app;

    public PlanValidator(AppMap app) { this.app = app; }

    public List<String> check(TestCase test, List<Action> actions) {
        List<String> problems = new ArrayList<>();
        for (Action a : actions) {
            switch (a.type()) {
                case OPEN, NAVIGATE, CHECK_PAGE, CHECK_TITLE, CHECK_PAGE_ELEMENTS -> {
                    if (app.page(a.page()) == null) problems.add("unknown page: " + a.page());
                    else if (a.type() == Type.NAVIGATE && app.page(a.page()).navLink() == null)
                        problems.add("page has no menu link: " + a.page());
                }
                case FILL, CLICK, CHECK_VISIBLE, CHECK_NOT_VISIBLE, CHECK_RESULTS_CONTAIN, CHECK_RESULTS_MATCH -> {
                    AppMap.Element e = app.element(a.page(), a.element());
                    if (e == null) problems.add("unknown element: " + a.page() + "." + a.element());
                    else if (a.type() == Type.FILL && !e.kind().equals("input")) problems.add("cannot type into " + a.element());
                    else if (a.type() == Type.CLICK && !e.kind().equals("button")) problems.add("cannot click " + a.element());
                    else if (a.type() == Type.CHECK_NOT_VISIBLE && (e.required() || !e.kind().equals("message"))) problems.add("always on the page: " + a.element());
                    else if (a.type().name().startsWith("CHECK_RESULTS") && !e.kind().equals("list")) problems.add("not a list: " + a.element());
                }
                default -> { }
            }
            boolean needsValue = a.type() == Type.FILL || a.type().name().startsWith("CHECK_RESULTS");
            if (needsValue && a.value() == null) problems.add(a.type() + " has no value");
            if (needsValue && a.value() != null && !test.allText().contains(a.value()))
                problems.add("value is not in the sheet: \"" + a.value() + "\"");
        }
        if (actions.stream().noneMatch(a -> a.type().isCheck())) problems.add("the test would not check anything");
        return problems;
    }
}
