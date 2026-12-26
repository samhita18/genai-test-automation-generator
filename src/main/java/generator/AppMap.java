package generator;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The pages and locators of the application under test. A test sheet never contains these, so they live in config. */
public record AppMap(Map<String, String> defaultUser, String landingPage, LinkedHashMap<String, Page> pages, String logoutLink) {

    public record Page(String path, String title, List<String> names, String navLink, LinkedHashMap<String, Element> elements) { }

    public record Element(String kind, String css, List<String> names, @JsonProperty("required") boolean required) { }

    public static AppMap load(Path file) throws IOException {
        return new ObjectMapper().readValue(file.toFile(), AppMap.class);
    }

    public Page page(String name) { return pages.get(name); }

    public Element element(String page, String name) {
        Page p = page == null ? null : pages.get(page);
        return p == null || name == null ? null : p.elements().get(name);
    }

    /** The page whose name appears earliest in the text; on a tie the longest name wins ("patient search" over "patient"). */
    public Optional<String> findPage(String text) {
        String best = null;
        int bestAt = Integer.MAX_VALUE, bestLength = 0;
        for (var page : pages.entrySet()) {
            for (String name : page.getValue().names()) {
                int at = indexOfWord(text.toLowerCase(), name);
                if (at >= 0 && (at < bestAt || at == bestAt && name.length() > bestLength)) {
                    best = page.getKey(); bestAt = at; bestLength = name.length();
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /** The element on a page with the longest name found in the text. */
    public Optional<String> findElement(String page, String text) {
        String best = null;
        int bestLength = 0;
        for (var element : pages.get(page).elements().entrySet()) {
            for (String name : element.getValue().names()) {
                if (name.length() > bestLength && indexOfWord(text.toLowerCase(), name) >= 0) {
                    best = element.getKey(); bestLength = name.length();
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private static int indexOfWord(String text, String word) {
        var matcher = java.util.regex.Pattern.compile("\\b" + java.util.regex.Pattern.quote(word) + "\\b").matcher(text);
        return matcher.find() ? matcher.start() : -1;
    }
}
