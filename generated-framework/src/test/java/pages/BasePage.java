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
        for (String word : words.toLowerCase().trim().split("\\s+")) if (!lower.contains(word)) return false;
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
