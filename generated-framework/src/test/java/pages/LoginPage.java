package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class LoginPage extends BasePage {

    private static final By USERNAME = By.cssSelector("#cmusername");
    private static final By PASSWORD = By.cssSelector("#cmpassword");
    private static final By LOGIN_BUTTON = By.cssSelector("button[type='submit']");
    private static final By LOGIN_FORM = By.cssSelector("#loginForm");
    private static final By LOGIN_ERROR = By.cssSelector("#loginError");
    private static final By REQUIRED_ERROR = By.cssSelector("#requiredError");

    public LoginPage(WebDriver driver) {
        super(driver);
    }

    public void open() {
        openPath("/login");
    }

    public boolean isOpen() {
        return isAt("/login") && hasTitle();
    }

    public boolean hasTitle() {
        return titleContains("Login");
    }

    public boolean hasRequiredElements() {
        return areVisible(USERNAME, PASSWORD, LOGIN_BUTTON, LOGIN_FORM);
    }

    public void enterUsername(String text) {
        type(USERNAME, text);
    }

    public boolean isUsernameVisible() {
        return isVisible(USERNAME);
    }

    public void enterPassword(String text) {
        type(PASSWORD, text);
    }

    public boolean isPasswordVisible() {
        return isVisible(PASSWORD);
    }

    public void clickLoginButton() {
        click(LOGIN_BUTTON);
    }

    public boolean isLoginButtonVisible() {
        return isVisible(LOGIN_BUTTON);
    }

    public boolean isLoginFormVisible() {
        return isVisible(LOGIN_FORM);
    }

    public boolean isLoginErrorVisible() {
        return isVisible(LOGIN_ERROR);
    }

    public boolean doesLoginErrorAppear() {
        return appears(LOGIN_ERROR);
    }

    public boolean isRequiredErrorVisible() {
        return isVisible(REQUIRED_ERROR);
    }

    public boolean doesRequiredErrorAppear() {
        return appears(REQUIRED_ERROR);
    }
}
