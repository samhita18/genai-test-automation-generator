package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class PatientsPage extends BasePage {

    private static final By SEARCH_BOX = By.cssSelector("#NameSearch");
    private static final By SEARCH_BUTTON = By.cssSelector("#searchButton");
    private static final By RESULTS = By.cssSelector("#results li");
    private static final By PAGE_ERROR = By.cssSelector(".server-error");

    public PatientsPage(WebDriver driver) {
        super(driver);
    }

    public void open() {
        openPath("/patients");
    }

    public boolean isOpen() {
        return isAt("/patients") && hasTitle();
    }

    public boolean hasTitle() {
        return titleContains("Patient List");
    }

    public boolean hasRequiredElements() {
        return areVisible(SEARCH_BOX, SEARCH_BUTTON);
    }

    public void enterSearchBox(String text) {
        type(SEARCH_BOX, text);
    }

    public boolean isSearchBoxVisible() {
        return isVisible(SEARCH_BOX);
    }

    public void clickSearchButton() {
        click(SEARCH_BUTTON);
    }

    public boolean isSearchButtonVisible() {
        return isVisible(SEARCH_BUTTON);
    }

    /** True when some row contains every word. */
    public boolean resultsContain(String words) {
        return eventually(() -> texts(RESULTS).stream().anyMatch(row -> containsWords(row, words)));
    }

    /** True when there is at least one row and every row contains every word. */
    public boolean resultsAllMatch(String words) {
        return eventually(() -> {
            var rows = texts(RESULTS);
            return !rows.isEmpty() && rows.stream().allMatch(row -> containsWords(row, words));
        });
    }

    public boolean isResultsVisible() {
        return isVisible(RESULTS);
    }

    public boolean isPageErrorVisible() {
        return isVisible(PAGE_ERROR);
    }

    public boolean doesPageErrorAppear() {
        return appears(PAGE_ERROR);
    }
}
