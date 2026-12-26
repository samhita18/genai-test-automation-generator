package generator;

import demo.DemoPortal;
import demo.DemoPortal.Bug;
import org.testng.Assert;
import org.testng.ITestResult;
import org.testng.TestListenerAdapter;
import org.testng.TestNG;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.xml.XmlClass;
import org.testng.xml.XmlSuite;
import org.testng.xml.XmlTest;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Generates, compiles and runs the tests in Chrome: first on a working portal, then on portals with one bug each. */
public class EndToEndTest {

    private Path extended, hackathon;

    @BeforeClass
    public void generateAndCompile() throws IOException {
        hackathon = build(GeneratorTest.HACKATHON);
        extended = build(GeneratorTest.EXTENDED);
    }

    private static Path build(Path sheet) throws IOException {
        AppMap app = AppMap.load(Path.of("config/portal.json"));
        Path dir = Files.createTempDirectory("generated"), classes = Files.createTempDirectory("classes");
        CodeWriter.save(new CodeWriter(app).write(Main.plan(TestCaseReader.read(sheet), app, "rules",
                new LlmClient("http://localhost:1", "none", null))), dir);
        Assert.assertEquals(CompileGate.compile(dir, classes), List.of());
        return classes;
    }

    private record Result(Set<String> passed, Set<String> failed, Set<String> skipped, List<String> reasons) { }

    private static Result run(Path classes, Bug bug) throws IOException {
        try (DemoPortal portal = new DemoPortal(0, bug);
             URLClassLoader loader = new URLClassLoader(new URL[]{classes.toUri().toURL()}, EndToEndTest.class.getClassLoader());
             Stream<Path> files = Files.list(classes.resolve("tests"))) {
            System.setProperty("baseUrl", portal.url());
            System.setProperty("timeoutMillis", "5000");
            XmlSuite suite = new XmlSuite();
            XmlTest test = new XmlTest(suite);
            for (String name : files.map(f -> f.getFileName().toString().replace(".class", "")).filter(n -> !n.equals("BaseTest")).sorted().toList()) {
                test.getXmlClasses().add(new XmlClass(loader.loadClass("tests." + name)));
            }
            TestListenerAdapter results = new TestListenerAdapter();
            TestNG testng = new TestNG(false);
            testng.setXmlSuites(List.of(suite));
            testng.addListener(results);
            testng.setVerbose(0);
            testng.run();
            return new Result(ids(results.getPassedTests()), ids(results.getFailedTests()), ids(results.getSkippedTests()),
                    results.getFailedTests().stream().map(r -> r.getName() + ": " + String.valueOf(r.getThrowable()).lines().findFirst().orElse("")).toList());
        } catch (ClassNotFoundException e) {
            throw new IOException(e);
        }
    }

    private static Set<String> ids(List<ITestResult> results) {
        return results.stream().map(r -> r.getName().replaceAll(".*_(\\d+)$", "$1")).collect(Collectors.toCollection(TreeSet::new));
    }

    @Test
    public void hackathonSheetPassesOnAWorkingPortal() throws IOException {
        Result result = run(hackathon, Bug.NONE);
        Assert.assertEquals(result.passed(), Set.of("01", "02", "03", "04", "05", "06"), result.toString());
    }

    @Test
    public void extendedSheetPassesOnAWorkingPortalAndReportsTheVagueCase() throws IOException {
        Result result = run(extended, Bug.NONE);
        Assert.assertEquals(result.failed(), Set.of(), result.toString());
        Assert.assertEquals(result.passed().size(), 12);
        Assert.assertEquals(result.skipped(), Set.of("08"));
    }

    @DataProvider
    public Object[][] bugs() {
        return new Object[][]{
                {Bug.SEARCH_IGNORES_TEXT, Set.of("05")}, {Bug.SEARCH_FINDS_NOTHING, Set.of("05")},
                {Bug.LOGIN_ACCEPTS_ANYONE, Set.of("02")}, {Bug.NO_EMPTY_FIELD_ERROR, Set.of("03")},
                {Bug.MESSAGES_LINK_WRONG_PAGE, Set.of("10")}, {Bug.DASHBOARD_EMPTY, Set.of("11", "12")},
                {Bug.LOGOUT_DOES_NOTHING, Set.of("13")}, {Bug.MENU_LINK_MISSING, Set.of("01", "11", "12")},
                {Bug.SPECIAL_CHARACTERS_CRASH, Set.of("07")},
                {Bug.LOGIN_ALWAYS_FAILS, Set.of("01", "05", "06", "07", "09", "10", "11", "12", "13")}};
    }

    @Test(dataProvider = "bugs")
    public void exactlyTheAffectedTestsFailWhenThePortalHasABug(Bug bug, Set<String> expected) throws IOException {
        Result result = run(extended, bug);
        Assert.assertEquals(result.failed(), expected, result.toString());
    }
}
