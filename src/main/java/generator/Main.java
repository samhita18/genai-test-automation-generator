package generator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Usage: Main &lt;sheet.xlsx|sheet.csv&gt; [--out dir] [--config portal.json] [--planner auto|rules|llm] */
public final class Main {

    private Main() { }

    public static void main(String[] args) throws IOException {
        Path sheet = null, out = Path.of("generated-framework"), config = Path.of("config/portal.json");
        String planner = "auto";
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--out" -> out = Path.of(args[++i]);
                case "--config" -> config = Path.of(args[++i]);
                case "--planner" -> planner = args[++i];
                default -> sheet = Path.of(args[i]);
            }
        }
        if (sheet == null || !List.of("auto", "rules", "llm").contains(planner)) {
            System.err.println("Usage: <sheet.xlsx|sheet.csv> [--out dir] [--config portal.json] [--planner auto|rules|llm]");
            System.exit(2);
        }

        AppMap app = AppMap.load(config);
        List<Plan> plans = plan(TestCaseReader.read(sheet), app, planner, LlmClient.fromEnvironment());
        CodeWriter.save(new CodeWriter(app).write(plans), out);

        Path classes = Files.createTempDirectory("compiled");
        List<String> errors = CompileGate.compile(out, classes);
        System.out.print(report(plans, errors));
        System.out.println("Written to " + out.toAbsolutePath());
        if (!errors.isEmpty()) System.exit(1);
    }

    /** auto: rules first, and the LLM only for the cases they cannot read. */
    public static List<Plan> plan(List<TestCase> cases, AppMap app, String planner, LlmClient llm) {
        RulePlanner rules = new RulePlanner(app);
        LlmPlanner llmPlanner = new LlmPlanner(app, llm);
        PlanValidator validator = new PlanValidator(app);
        List<Plan> plans = new ArrayList<>();
        for (TestCase test : cases) {
            Plan plan = planner.equals("llm") ? llmPlanner.plan(test) : rules.plan(test);
            if (plan.usable()) {
                List<String> problems = validator.check(test, plan.actions());
                if (!problems.isEmpty()) plan = new Plan(test, plan.stages(), plan.source(), problems, plan.notes());
            }
            if (!plan.usable() && planner.equals("auto")) {
                Plan retry = llmPlanner.plan(test);
                List<String> reasons = new ArrayList<>(plan.problems());
                reasons.addAll(retry.problems());
                plan = retry.usable() ? retry : new Plan(test, List.of(), "none", reasons, List.of());
            }
            plans.add(plan);
        }
        return plans;
    }

    static String report(List<Plan> plans, List<String> compileErrors) {
        StringBuilder out = new StringBuilder("\n");
        for (Plan plan : plans) {
            long checks = plan.actions().stream().filter(a -> a.type().isCheck()).count();
            out.append(plan.usable() ? "  generated  " : "  SKIPPED    ").append(plan.testCase().id()).append("  ")
                    .append(plan.testCase().summary());
            if (plan.usable()) out.append("  (").append(checks).append(checks == 1 ? " check, " : " checks, ").append(plan.source()).append(")");
            out.append("\n");
            plan.problems().forEach(p -> out.append("               ").append(p).append("\n"));
            plan.notes().forEach(n -> out.append("               review: ").append(n).append("\n"));
        }
        out.append("\n").append(plans.stream().filter(Plan::usable).count()).append(" of ").append(plans.size())
                .append(" test cases generated. ");
        if (compileErrors.isEmpty()) out.append("The project compiles.\n");
        else out.append("COMPILE ERRORS:\n  ").append(String.join("\n  ", compileErrors)).append("\n");
        return out.toString();
    }
}
