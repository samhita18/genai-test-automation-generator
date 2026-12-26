package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class DashboardPage extends BasePage {

    private static final By SUMMARY = By.cssSelector("#summary");

    public DashboardPage(WebDriver driver) {
        super(driver);
    }

    public void open() {
        openPath("/dashboard");
    }

    public boolean isOpen() {
        return isAt("/dashboard") && hasTitle();
    }

    public boolean hasTitle() {
        return titleContains("Dashboard");
    }

    public boolean hasRequiredElements() {
        return areVisible(SUMMARY);
    }

    public boolean isSummaryVisible() {
        return isVisible(SUMMARY);
    }
}
