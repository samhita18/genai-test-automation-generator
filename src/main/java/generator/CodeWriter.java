package generator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Writes the Selenium project: page objects, a base test, one test class per class name in the sheet, and the build files. */
public final class CodeWriter {

    private final AppMap app;

    public CodeWriter(AppMap app) { this.app = app; }

    /** File path (relative to the project) to content, in a stable order. */
    public Map<String, String> write(List<Plan> plans) {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("src/test/java/pages/BasePage.java", BASE_PAGE);
        files.put("src/test/java/pages/NavigationBar.java", navigationBar());
        app.pages().forEach((name, page) -> files.put("src/test/java/pages/" + pageClass(name) + ".java", page(name, page)));
        files.put("src/test/java/tests/BaseTest.java", baseTest());

        Map<String, StringBuilder> classes = new TreeMap<>();
        for (Plan plan : plans) {
            classes.computeIfAbsent(identifier(plan.testCase().className()), k -> new StringBuilder()).append(testMethod(plan));
        }
        classes.forEach((name, body) -> files.put("src/test/java/tests/" + name + ".java", """
                package tests;

                import org.testng.Assert;
                import org.testng.SkipException;
                import org.testng.annotations.Test;

                public class %s extends BaseTest {
                %s}
                """.formatted(name, body)));
        files.put("testng.xml", suite(classes.keySet()));
        files.put("pom.xml", POM);
        return files;
    }

    public static void save(Map<String, String> files, Path dir) throws IOException {
        for (var file : files.entrySet()) {
            Path target = dir.resolve(file.getKey());
            Files.createDirectories(target.getParent());
            Files.writeString(target, file.getValue());
        }
    }

    // ------------------------------------------------------------------ tests

    private String testMethod(Plan plan) {
        TestCase t = plan.testCase();
        // Several rows can share a method name, so the case ID keeps every method unique.
        StringBuilder out = new StringBuilder("\n    @Test(description = %s)\n    public void %s() {\n".formatted(
                literal(t.id() + ": " + t.summary()), identifier(t.methodName() + "_" + t.id())));
        if (!plan.usable()) {
            // Never a silent pass: an unplanned case shows up as skipped, with the reason.
            out.append("        throw new SkipException(%s);\n    }\n".formatted(literal("Not generated: " + String.join("; ", plan.problems()))));
            return out.toString();
        }
        for (String note : plan.notes()) out.append("        // REVIEW: ").append(comment(note)).append("\n");
        for (Plan.Stage stage : plan.stages()) {
            out.append("        // ").append(comment(stage.text())).append("\n");
            for (Action action : stage.actions()) out.append("        ").append(statement(action, t)).append("\n");
        }
        return out.append("    }\n").toString();
    }

    private String statement(Action a, TestCase t) {
        String page = a.page() == null ? null : a.page() + "Page";
        String element = a.element() == null ? null : capitalise(a.element());
        String value = a.value() == null ? null : literal(a.value());
        return switch (a.type()) {
            case LOGIN -> "login(%s, %s);".formatted(literal(user(t, "username")), literal(user(t, "password")));
            case OPEN -> page + ".open();";
            case FILL -> "%s.enter%s(%s);".formatted(page, element, value);
            case CLICK -> "%s.click%s();".formatted(page, element);
            case NAVIGATE -> "navigation.open%s();".formatted(capitalise(a.page()));
            case LOGOUT -> "navigation.logout();";
            case CHECK_PAGE -> assertion(page + ".isOpen()", "should be on the " + a.page() + " page");
            case CHECK_TITLE -> assertion(page + ".hasTitle()", "the " + a.page() + " page should have the right title");
            case CHECK_VISIBLE -> assertion("%s.is%sVisible()".formatted(page, element), a.element() + " should be visible");
            case CHECK_NOT_VISIBLE -> "Assert.assertFalse(%s.does%sAppear(), %s);".formatted(page, element, literal(a.element() + " should not be shown"));
            case CHECK_PAGE_ELEMENTS -> assertion(page + ".hasRequiredElements()", "the " + a.page() + " page should show all its elements");
            case CHECK_NAVIGATION -> assertion("navigation.isComplete()", "every menu link should be visible");
            case CHECK_RESULTS_CONTAIN -> assertion("%s.%sContain(%s)".formatted(page, a.element(), value), a.value() + " should be in the results");
            case CHECK_RESULTS_MATCH -> assertion("%s.%sAllMatch(%s)".formatted(page, a.element(), value), "only matches for " + a.value() + " should be listed");
        };
    }

    private String user(TestCase t, String field) {
        String fromSheet = t.value(field);
        return fromSheet != null ? fromSheet : app.defaultUser().get(field);
    }

    private static String assertion(String condition, String message) {
        return "Assert.assertTrue(%s, %s);".formatted(condition, literal(message));
    }

    // ------------------------------------------------------------------ pages

    private static String page(String name, AppMap.Page page) {
        StringBuilder locators = new StringBuilder(), methods = new StringBuilder(), required = new StringBuilder();
        page.elements().forEach((element, e) -> {
            String title = capitalise(element);
            locators.append("    private static final By %s = By.cssSelector(%s);\n".formatted(constant(element), literal(e.css())));
            if (e.required()) required.append(required.isEmpty() ? "" : ", ").append(constant(element));
            switch (e.kind()) {
                case "input" -> methods.append("\n    public void enter%s(String text) {\n        type(%s, text);\n    }\n".formatted(title, constant(element)));
                case "button" -> methods.append("\n    public void click%s() {\n        click(%s);\n    }\n".formatted(title, constant(element)));
                case "list" -> methods.append("""

                            /** True when some row contains every word. */
                            public boolean %1$sContain(String words) {
                                return eventually(() -> texts(%2$s).stream().anyMatch(row -> containsWords(row, words)));
                            }

                            /** True when there is at least one row and every row contains every word. */
                            public boolean %1$sAllMatch(String words) {
                                return eventually(() -> {
                                    var rows = texts(%2$s);
                                    return !rows.isEmpty() && rows.stream().allMatch(row -> containsWords(row, words));
                                });
                            }
                        """.formatted(element, constant(element)));
                default -> { }
            }
            methods.append("\n    public boolean is%1$sVisible() {\n        return isVisible(%2$s);\n    }\n".formatted(title, constant(element)));
            if (e.kind().equals("message") && !e.required()) {
                methods.append("\n    public boolean does%1$sAppear() {\n        return appears(%2$s);\n    }\n".formatted(title, constant(element)));
            }
        });
        return """
                package pages;

                import org.openqa.selenium.By;
                import org.openqa.selenium.WebDriver;

                public class %1$s extends BasePage {

                %2$s
                    public %1$s(WebDriver driver) {
                        super(driver);
                    }

                    public void open() {
                        openPath(%3$s);
                    }

                    public boolean isOpen() {
                        return isAt(%3$s) && hasTitle();
                    }

                    public boolean hasTitle() {
                        return titleContains(%4$s);
                    }

                    public boolean hasRequiredElements() {
                        return areVisible(%5$s);
                    }
                %6$s}
                """.formatted(pageClass(name), locators, literal(page.path()), literal(page.title()), required, methods);
    }

    private String navigationBar() {
        StringBuilder locators = new StringBuilder(), methods = new StringBuilder(), all = new StringBuilder();
        app.pages().forEach((name, page) -> {
            if (page.navLink() == null) return;
            locators.append("    private static final By %s = By.cssSelector(%s);\n".formatted(constant(name), literal(page.navLink())));
            methods.append("\n    public void open%s() {\n        click(%s);\n    }\n".formatted(capitalise(name), constant(name)));
            all.append(constant(name)).append(", ");
        });
        return """
                package pages;

                import org.openqa.selenium.By;
                import org.openqa.selenium.WebDriver;

                public class NavigationBar extends BasePage {

                %s    private static final By LOGOUT = By.cssSelector(%s);

                    public NavigationBar(WebDriver driver) {
                        super(driver);
                    }

                    public boolean isComplete() {
                        return areVisible(%sLOGOUT);
                    }

                    public void logout() {
                        click(LOGOUT);
                    }
                %s}
                """.formatted(locators, literal(app.logoutLink()), all, methods);
    }

    private String baseTest() {
        StringBuilder fields = new StringBuilder(), creates = new StringBuilder();
        for (String name : app.pages().keySet()) {
            fields.append("    protected %s %sPage;\n".formatted(pageClass(name), name));
            creates.append("        %sPage = new %s(driver);\n".formatted(name, pageClass(name)));
        }
        return """
                package tests;

                import org.openqa.selenium.WebDriver;
                import org.openqa.selenium.chrome.ChromeDriver;
                import org.openqa.selenium.chrome.ChromeOptions;
                import org.testng.Assert;
                import org.testng.annotations.AfterMethod;
                import org.testng.annotations.BeforeMethod;
                import pages.*;

                import java.util.Map;

                /** A fresh browser for every test, so no test depends on what another one left behind. */
                public abstract class BaseTest {

                    protected WebDriver driver;
                    protected NavigationBar navigation;
                %s
                    @BeforeMethod
                    public void startBrowser() {
                        ChromeOptions options = new ChromeOptions();
                        if (!Boolean.getBoolean("headed")) options.addArguments("--headless=new");
                        options.addArguments("--window-size=1280,900", "--no-sandbox", "--disable-dev-shm-usage");
                        // Chrome's "Change your password" warning opens over the page after a login and swallows clicks
                        options.setExperimentalOption("prefs", Map.of(
                                "credentials_enable_service", false,
                                "profile.password_manager_enabled", false,
                                "profile.password_manager_leak_detection", false));
                        driver = new ChromeDriver(options);
                        navigation = new NavigationBar(driver);
                %s    }

                    @AfterMethod(alwaysRun = true)
                    public void closeBrowser() {
                        if (driver != null) driver.quit();
                    }

                    protected void login(String username, String password) {
                        loginPage.open();
                        loginPage.enterUsername(username);
                        loginPage.enterPassword(password);
                        loginPage.clickLoginButton();
                        Assert.assertTrue(%sPage.isOpen(), "login should work before the test starts");
                    }
                }
                """.formatted(fields, creates, app.landingPage());
    }

    private static String suite(Iterable<String> classes) {
        StringBuilder out = new StringBuilder();
        for (String name : classes) out.append("            <class name=\"tests.").append(name).append("\"/>\n");
        return """
                <!DOCTYPE suite SYSTEM "https://testng.org/testng-1.0.dtd">
                <suite name="Generated tests">
                    <test name="Generated from the test-case sheet">
                        <classes>
                %s        </classes>
                    </test>
                </suite>
                """.formatted(out);
    }

    // ------------------------------------------------------------------ helpers

    static String pageClass(String page) { return capitalise(page) + "Page"; }

    private static String capitalise(String s) { return Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    private static String constant(String s) { return s.replaceAll("([a-z])([A-Z])", "$1_$2").toUpperCase(); }

    /** Sheet text can hold anything, so names are cleaned before they become Java. */
    static String identifier(String s) {
        String clean = s.replaceAll("[^A-Za-z0-9_]", "_");
        return clean.isEmpty() || Character.isDigit(clean.charAt(0)) ? "_" + clean : clean;
    }

    static String literal(String s) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> out.append(c);
            }
        }
        return out.append('"').toString();
    }

    /** Java reads unicode escapes even inside comments, so backslashes are removed as well as line breaks. */
    static String comment(String s) { return s.replaceAll("[\\r\\n]+", " ").replace("\\", "/"); }

    private static final String BASE_PAGE = """
            package pages;

            import org.openqa.selenium.By;
            import org.openqa.selenium.StaleElementReferenceException;
            import org.openqa.selenium.TimeoutException;
            import org.openqa.selenium.WebDriver;
            import org.openqa.selenium.WebElement;
            import org.openqa.selenium.support.ui.ExpectedConditions;
            import org.openqa.selenium.support.ui.WebDriverWait;

            import java.net.URI;
            import java.time.Duration;
            import java.util.List;
            import java.util.function.BooleanSupplier;

            /** Shared browser actions. Everything waits for a condition; nothing sleeps for a fixed time. */
            public abstract class BasePage {

                private static final Duration TIMEOUT = Duration.ofMillis(Long.getLong("timeoutMillis", 10_000));
                private static final String BASE_URL = System.getProperty("baseUrl", "http://localhost:8080");

                private final WebDriver driver;
                private final WebDriverWait wait;

                protected BasePage(WebDriver driver) {
                    this.driver = driver;
                    this.wait = new WebDriverWait(driver, TIMEOUT);
                    this.wait.pollingEvery(Duration.ofMillis(100));
                }

                protected void openPath(String path) {
                    driver.get(BASE_URL + path);
                }

                protected void click(By locator) {
                    wait.until(ExpectedConditions.elementToBeClickable(locator)).click();
                }

                protected void type(By locator, String text) {
                    WebElement field = wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
                    field.clear();
                    field.sendKeys(text);
                }

                protected boolean isVisible(By locator) {
                    return eventually(() -> driver.findElements(locator).stream().anyMatch(WebElement::isDisplayed));
                }

                /** For "should not happen" checks: gives the page two seconds to do it before saying it did not. */
                protected boolean appears(By locator) {
                    try {
                        new WebDriverWait(driver, Duration.ofSeconds(2)).until(ExpectedConditions.presenceOfElementLocated(locator));
                        return true;
                    } catch (TimeoutException e) {
                        return false;
                    }
                }

                protected boolean areVisible(By... locators) {
                    for (By locator : locators) if (!isVisible(locator)) return false;
                    return true;
                }

                protected boolean isAt(String path) {
                    return eventually(() -> URI.create(driver.getCurrentUrl()).getPath().equals(path));
                }

                protected boolean titleContains(String text) {
                    return eventually(() -> driver.getTitle().contains(text));
                }

                protected List<String> texts(By locator) {
                    return driver.findElements(locator).stream().map(WebElement::getText).toList();
                }

                protected static boolean containsWords(String row, String words) {
                    String lower = row.toLowerCase();
                    for (String word : words.toLowerCase().trim().split("\\\\s+")) if (!lower.contains(word)) return false;
                    return true;
                }

                /** Polls until the condition is true, or returns false when time runs out. */
                protected boolean eventually(BooleanSupplier condition) {
                    try {
                        return wait.ignoring(StaleElementReferenceException.class).until(d -> condition.getAsBoolean());
                    } catch (TimeoutException e) {
                        return false;
                    }
                }
            }
            """;

    private static final String POM = """
            <?xml version="1.0" encoding="UTF-8"?>
            <project xmlns="http://maven.apache.org/POM/4.0.0"
                     xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                     xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
                <modelVersion>4.0.0</modelVersion>
                <groupId>generated</groupId>
                <artifactId>generated-framework</artifactId>
                <version>1.0.0</version>
                <properties>
                    <maven.compiler.release>17</maven.compiler.release>
                    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
                </properties>
                <dependencies>
                    <dependency>
                        <groupId>org.seleniumhq.selenium</groupId>
                        <artifactId>selenium-java</artifactId>
                        <version>4.27.0</version>
                    </dependency>
                    <dependency>
                        <groupId>org.testng</groupId>
                        <artifactId>testng</artifactId>
                        <version>7.10.2</version>
                    </dependency>
                    <dependency>
                        <groupId>org.slf4j</groupId>
                        <artifactId>slf4j-nop</artifactId>
                        <version>2.0.16</version>
                    </dependency>
                </dependencies>
                <build>
                    <plugins>
                        <plugin>
                            <groupId>org.apache.maven.plugins</groupId>
                            <artifactId>maven-surefire-plugin</artifactId>
                            <version>3.5.2</version>
                            <configuration>
                                <suiteXmlFiles>
                                    <suiteXmlFile>testng.xml</suiteXmlFile>
                                </suiteXmlFiles>
                            </configuration>
                        </plugin>
                    </plugins>
                </build>
            </project>
            """;
}
