package generator;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads .xlsx or .csv sheets. Columns are found by header name, so their order does not matter. */
public final class TestCaseReader {

    private TestCaseReader() { }

    public static List<TestCase> read(Path file) throws IOException {
        List<List<String>> rows = file.toString().toLowerCase().endsWith(".csv") ? readCsv(file) : readExcel(file);
        if (rows.isEmpty()) throw new IOException("The sheet is empty: " + file);

        Map<String, Integer> columns = new LinkedHashMap<>();
        for (int i = 0; i < rows.get(0).size(); i++) columns.put(normalise(rows.get(0).get(i)), i);

        int id = column(columns, "testcaseid"), cls = column(columns, "automationclassname"),
            method = column(columns, "automationmethodname"), pre = column(columns, "preconditions"),
            summary = column(columns, "testscenariosummary"), data = column(columns, "testdata"),
            steps = columns.containsKey("testcasesteps") ? columns.get("testcasesteps") : column(columns, "testcase"),
            expected = column(columns, "expectedresults");

        List<TestCase> cases = new ArrayList<>();
        for (List<String> row : rows.subList(1, rows.size())) {
            if (cell(row, id).isEmpty()) continue;
            cases.add(new TestCase(cell(row, id), cell(row, cls), cell(row, method), cell(row, pre), cell(row, summary),
                    parseData(cell(row, data)), parseSteps(cell(row, steps)), cell(row, expected)));
        }
        return cases;
    }

    private static List<List<String>> readCsv(Path file) throws IOException {
        List<List<String>> rows = new ArrayList<>();
        try (Reader in = Files.newBufferedReader(file)) {
            for (CSVRecord record : CSVFormat.DEFAULT.parse(in)) rows.add(record.toList());
        }
        return rows;
    }

    private static List<List<String>> readExcel(Path file) throws IOException {
        DataFormatter format = new DataFormatter();
        List<List<String>> rows = new ArrayList<>();
        try (Workbook book = WorkbookFactory.create(file.toFile(), null, true)) {
            for (Row row : book.getSheetAt(0)) {
                List<String> cells = new ArrayList<>();
                for (int i = 0; i < row.getLastCellNum(); i++) cells.add(format.formatCellValue(row.getCell(i)));
                rows.add(cells);
            }
        }
        return rows;
    }

    /** "Pre- Conditions" and "Pre-Conditions", "Test Case" and "Test Case (steps)" should all be recognised. */
    private static String normalise(String header) {
        return header.toLowerCase().replaceAll("[^a-z]", "");
    }

    private static int column(Map<String, Integer> columns, String name) throws IOException {
        Integer index = columns.get(name);
        if (index == null) throw new IOException("Missing column '" + name + "'. Found: " + columns.keySet());
        return index;
    }

    private static String cell(List<String> row, int index) {
        return index < row.size() ? row.get(index).trim() : "";
    }

    /** "Username: a\nPassword: b" becomes {username=a, password=b}. Empty values are kept: they are test data too. */
    static Map<String, String> parseData(String text) {
        Map<String, String> data = new LinkedHashMap<>();
        for (String line : text.split("\\R")) {
            int colon = line.indexOf(':');
            if (colon > 0) data.put(line.substring(0, colon).trim().toLowerCase(), line.substring(colon + 1).trim());
        }
        return data;
    }

    /** Splits on new lines and removes "1." or "1)" numbering. */
    static List<String> parseSteps(String text) {
        List<String> steps = new ArrayList<>();
        for (String line : text.split("\\R")) {
            String step = line.trim().replaceFirst("^\\d+\\s*[.)]\\s*", "").trim();
            if (!step.isEmpty()) steps.add(step);
        }
        return steps;
    }
}
