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
    protected LoginPage loginPage;
    protected PatientsPage patientsPage;
    protected MessagesPage messagesPage;
    protected DashboardPage dashboardPage;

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
        loginPage = new LoginPage(driver);
        patientsPage = new PatientsPage(driver);
        messagesPage = new MessagesPage(driver);
        dashboardPage = new DashboardPage(driver);
    }

    @AfterMethod(alwaysRun = true)
    public void closeBrowser() {
        if (driver != null) driver.quit();
    }

    protected void login(String username, String password) {
        loginPage.open();
        loginPage.enterUsername(username);
        loginPage.enterPassword(password);
        loginPage.clickLoginButton();
        Assert.assertTrue(patientsPage.isOpen(), "login should work before the test starts");
    }
}
