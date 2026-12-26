package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class NavigationBar extends BasePage {

    private static final By PATIENTS = By.cssSelector("nav a[data-page='patients']");
    private static final By MESSAGES = By.cssSelector("nav a[data-page='messages']");
    private static final By DASHBOARD = By.cssSelector("nav a[data-page='dashboard']");
    private static final By LOGOUT = By.cssSelector("#logout");

    public NavigationBar(WebDriver driver) {
        super(driver);
    }

    public boolean isComplete() {
        return areVisible(PATIENTS, MESSAGES, DASHBOARD, LOGOUT);
    }

    public void logout() {
        click(LOGOUT);
    }

    public void openPatients() {
        click(PATIENTS);
    }

    public void openMessages() {
        click(MESSAGES);
    }

    public void openDashboard() {
        click(DASHBOARD);
    }
}
