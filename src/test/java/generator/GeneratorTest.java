package generator;

import com.sun.net.httpserver.HttpServer;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Reading, planning, validation and code writing. No browser needed. */
public class GeneratorTest {

    static final Path HACKATHON = Path.of("input/hackathon-test-cases.csv"), EXTENDED = Path.of("input/extended-test-cases.csv");
    private final AppMap app = AppMap.load(Path.of("config/portal.json"));

    public GeneratorTest() throws IOException { }

    private static final LlmClient NO_LLM = new LlmClient("http://localhost:1", "none", null);

    private static TestCase testCase(String step, String expected) {
        return new TestCase("T1", "SomeTest", "someMethod", "User is logged in", "Summary",
                Map.of("patientname", "Asha Rao"), List.of(step), expected);
    }

    @Test
    public void excelAndCsvGiveTheSameCases() throws IOException {
        List<TestCase> fromCsv = TestCaseReader.read(HACKATHON);
        Path xlsx = Files.createTempFile("sheet", ".xlsx");
        try (var book = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(xlsx); var in = Files.newBufferedReader(HACKATHON)) {
            var sheet = book.createSheet();
            int r = 0;
            for (var record : org.apache.commons.csv.CSVFormat.DEFAULT.parse(in)) {
                var row = sheet.createRow(r++);
                for (int c = 0; c < record.size(); c++) row.createCell(c).setCellValue(record.get(c));
            }
            book.write(out);
        }
        Assert.assertEquals(TestCaseReader.read(xlsx), fromCsv);
        Assert.assertEquals(fromCsv.size(), 6);
    }

    @Test
    public void everyHackathonCaseIsGeneratedWithoutAnLlm() throws IOException {
        List<Plan> plans = Main.plan(TestCaseReader.read(HACKATHON), app, "rules", NO_LLM);
        plans.forEach(p -> Assert.assertTrue(p.usable(), p.testCase().id() + " " + p.problems()));
    }

    @Test
    public void searchTypesOnlyThePartOfTheNameTheStepAsksFor() {
        RulePlanner rules = new RulePlanner(app);
        Assert.assertEquals(typed(rules.plan(testCase("Enter patient's valid first name and search", "System should allow to search user"))), "Asha");
        Assert.assertEquals(typed(rules.plan(testCase("Enter patient's valid last name and search", "System should allow to search user"))), "Rao");
        Assert.assertEquals(typed(rules.plan(testCase("Enter both first name and last name and search", "System should allow to search user"))), "Asha Rao");
    }

    private static String typed(Plan plan) {
        return plan.actions().stream().filter(a -> a.type() == Action.Type.FILL).findFirst().orElseThrow().value();
    }

    @Test
    public void aStepItCannotReadIsSkippedNotPassed() throws IOException {
        List<Plan> plans = Main.plan(List.of(testCase("Do the usual things", "It should be nice")), app, "rules", NO_LLM);
        Assert.assertFalse(plans.get(0).usable());
        String code = new CodeWriter(app).write(plans).get("src/test/java/tests/SomeTest.java");
        Assert.assertTrue(code.contains("throw new SkipException(\"Not generated: step not understood: \\\"Do the usual things\\\""), code);
    }

    @Test
    public void everyGeneratedTestChecksSomethingReal() throws IOException {
        for (Path sheet : List.of(HACKATHON, EXTENDED)) {
            var files = new CodeWriter(app).write(Main.plan(TestCaseReader.read(sheet), app, "rules", NO_LLM));
            files.forEach((name, code) -> {
                Assert.assertFalse(code.contains("assertTrue(true"), name);
                Assert.assertFalse(code.contains("Thread.sleep"), name);
                if (!name.contains("/tests/") || name.endsWith("BaseTest.java")) return;
                for (String method : code.split("@Test\\(")) {
                    if (method.startsWith("description")) Assert.assertTrue(method.contains("Assert.assert") || method.contains("SkipException"), method);
                }
            });
        }
    }

    @Test
    public void hostileSheetTextStillCompiles() throws IOException {
        TestCase nasty = new TestCase("T-1 */", "1 Bad;Class", "do \"it\"", "User is logged in", "Quote \" and \\u0022 slash \\",
                Map.of("patientname", "O\"Brien \\"), List.of("Enter patient's valid last name and search\\u000a}"), "System should allow to search user");
        Path dir = Files.createTempDirectory("hostile");
        CodeWriter.save(new CodeWriter(app).write(Main.plan(List.of(nasty), app, "rules", NO_LLM)), dir);
        Assert.assertEquals(CompileGate.compile(dir, Files.createTempDirectory("classes")), List.of());
    }

    @Test
    public void committedExampleIsUpToDate() throws IOException {
        var files = new CodeWriter(app).write(Main.plan(TestCaseReader.read(HACKATHON), app, "rules", NO_LLM));
        for (var file : files.entrySet()) {
            Assert.assertEquals(Files.readString(Path.of("generated-framework").resolve(file.getKey())).replace("\r\n", "\n"),
                    file.getValue(), file.getKey() + " is old: run the generator again");
        }
    }

    // ---------------------------------------------------------------- LLM planning, against a fake model

    private static final String GOOD = """
            {"stages":[{"text":"look up the person","actions":[{"type":"LOGIN"},
              {"type":"FILL","page":"patients","element":"searchBox","value":"Asha"},{"type":"CLICK","page":"patients","element":"searchButton"}]},
             {"text":"Expected","actions":[{"type":"CHECK_RESULTS_CONTAIN","page":"patients","element":"results","value":"Asha Rao"}]}]}""";

    private record FakeLlm(HttpServer server, List<String> requests) {
        LlmClient client() { return new LlmClient("http://localhost:" + server.getAddress().getPort() + "/v1", "fake", "key"); }
    }

    private static FakeLlm fakeLlm(String... answers) throws IOException {
        List<String> requests = new ArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String answer = answers[Math.min(requests.size(), answers.length) - 1];
            byte[] body = new ObjectMapper().writeValueAsBytes(Map.of("choices", List.of(Map.of("message", Map.of("content", answer)))));
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        return new FakeLlm(server, requests);
    }

    @Test
    public void theLlmIsAskedOnlyForCasesTheRulesCannotRead() throws IOException {
        FakeLlm llm = fakeLlm(GOOD);
        List<TestCase> cases = new ArrayList<>(TestCaseReader.read(HACKATHON));
        cases.add(testCase("Look up the person by given name", "Their record comes up"));
        List<Plan> plans = Main.plan(cases, app, "auto", llm.client());
        llm.server().stop(0);
        Assert.assertEquals(llm.requests().size(), 1);
        Assert.assertTrue(plans.get(6).usable());
        Assert.assertEquals(plans.get(6).source(), "llm:fake");
    }

    @Test
    public void inventedDataUnknownElementsAndCheckFreePlansAreRejected() throws IOException {
        Map<String, String> bad = Map.of(
                GOOD.replace("\"Asha\"", "\"Rahul\""), "value is not in the sheet",
                GOOD.replace("searchButton", "deleteButton"), "unknown element",
                GOOD.replace("CHECK_RESULTS_CONTAIN", "RUN_SCRIPT"), "unknown action type",
                "{\"stages\":[{\"text\":\"x\",\"actions\":[{\"type\":\"LOGIN\"}]}]}", "would not check anything",
                "Sure! Here is the code:", "not valid JSON");
        for (var entry : bad.entrySet()) {
            FakeLlm llm = fakeLlm(entry.getKey());
            Plan plan = new LlmPlanner(app, llm.client()).plan(testCase("Look up the person", "Their record comes up"));
            llm.server().stop(0);
            Assert.assertFalse(plan.usable(), entry.getKey());
            Assert.assertTrue(plan.problems().toString().contains(entry.getValue()), plan.problems().toString());
            Assert.assertEquals(llm.requests().size(), 2, "one retry");
        }
    }

    @Test
    public void aRejectedPlanIsSentBackOnceWithTheReason() throws IOException {
        FakeLlm llm = fakeLlm(GOOD.replace("searchButton", "deleteButton"), GOOD);
        Plan plan = new LlmPlanner(app, llm.client()).plan(testCase("Look up the person", "Their record comes up"));
        llm.server().stop(0);
        Assert.assertTrue(plan.usable());
        Assert.assertTrue(llm.requests().get(1).contains("unknown element: patients.deleteButton"));
    }
}
