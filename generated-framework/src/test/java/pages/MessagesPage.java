package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class MessagesPage extends BasePage {

    private static final By MESSAGE_BOX = By.cssSelector("#messageText");
    private static final By SEND_BUTTON = By.cssSelector("#sendButton");

    public MessagesPage(WebDriver driver) {
        super(driver);
    }

    public void open() {
        openPath("/messages");
    }

    public boolean isOpen() {
        return isAt("/messages") && hasTitle();
    }

    public boolean hasTitle() {
        return titleContains("Messages");
    }

    public boolean hasRequiredElements() {
        return areVisible(MESSAGE_BOX, SEND_BUTTON);
    }

    public void enterMessageBox(String text) {
        type(MESSAGE_BOX, text);
    }

    public boolean isMessageBoxVisible() {
        return isVisible(MESSAGE_BOX);
    }

    public void clickSendButton() {
        click(SEND_BUTTON);
    }

    public boolean isSendButtonVisible() {
        return isVisible(SEND_BUTTON);
    }
}
