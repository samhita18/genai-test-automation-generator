# GenAI Test Automation Generator: Excel → Selenium (Java)

[![CI](https://github.com/samhita18/genai-test-automation-generator/actions/workflows/ci.yml/badge.svg)](https://github.com/samhita18/genai-test-automation-generator/actions/workflows/ci.yml)

**Welldoc Hackathon: 1st place among 100+ teams** (team project). Rebuilt afterwards as version 2, described here.

Testers write test cases in Excel: steps, test data and an expected result. Someone then has to turn each row into Selenium code. This tool reads the sheet and writes the whole Java project: page objects, TestNG tests and build files. It compiles the project before handing it over, and it reports any row it could not turn into a real test.

```
Excel / CSV ──► read rows ──► plan actions ──────────► validate ──► write Java ──► compile ──► report
                              rules for usual wording   allowed actions only       javac
                              LLM for the rest          known pages and elements
                                                        no invented data
                                                        at least one real check
```

## Results

| Check | Result |
|---|---|
| Hackathon sheet (6 cases) | 6 of 6 generated, compile, and pass in Chrome |
| Extended sheet (13 cases) | 12 of 13 generated and pass; the last is skipped because its step says only "Test page functionality" |
| Bug detection | 10 deliberate bugs put into a demo portal, one at a time: all 10 caught, and only the affected tests failed |

All of this runs in CI on every push, on a small demo portal in this repo (the hackathon portal is private). These two sheets use wording the rules cover, so they need no LLM. The LLM path is tested with a fake model, not scored on a real one.

## What a generated test looks like

Row `TC_SMIT_02`: *"Enter patient's valid first name and search"*, with test data `PatientName: TestFirst TestLast`

```java
@Test(description = "TC_SMIT_02: Search user using search field")
public void verifyPatientSearch_TC_SMIT_02() {
    // Precondition: UUser should be logged into SMIT Portal and be on the default Patient List Tab
    login("test_user", "test_password");
    // Enter patient's valid first name and search
    patientsPage.enterSearchBox("TestFirst");
    patientsPage.clickSearchButton();
    // Expected: System should allow to search user with first name
    Assert.assertTrue(patientsPage.resultsContain("TestFirst TestLast"), "TestFirst TestLast should be in the results");
    Assert.assertTrue(patientsPage.resultsAllMatch("TestFirst"), "only matches for TestFirst should be listed");
}
```

The full output is in [`generated-framework/`](generated-framework).

## Design choices

- **The LLM never writes code.** It picks from 14 allowed actions (type, click, check…) and the tool writes the Java. A plan with an unknown button, or a value that is not in the sheet, is rejected. It gets one retry with the reason.
- **Rules first, LLM second.** Usual wording is handled by rules: free, instant, and the same every time. The LLM is only called for cases the rules cannot read.
- **No silent passes.** A row that cannot be planned becomes a *skipped* test with the reason. Every generated test must check something, and vague expected results are marked for review.
- **Locators live in [`config/portal.json`](config/portal.json).** A test sheet never says what a button's ID is, so the tool does not guess. To test another app, describe its pages there.
- **Tests are independent.** Each gets a fresh browser, and waits are for conditions, never fixed sleeps.

## Run it

Needs Java 17+, Maven and Chrome.

```bash
mvn test                                                                       # all checks, including Chrome
mvn compile exec:java -Dexec.args="input/hackathon-test-cases.csv"             # generate (.xlsx works too)

mvn compile exec:java -Dexec.mainClass=demo.DemoPortal                         # terminal 1: demo portal on port 8080
cd generated-framework && mvn test                                             # terminal 2: run the generated tests
```

Add `-Dheaded=true` to the last command to watch the browser. To see a test catch a bug, start the portal with one: `-Dexec.args=SEARCH_IGNORES_TEXT`.

**LLM (optional).** By default it looks for Mistral on a local [Ollama](https://ollama.com). Any OpenAI-compatible service works through `LLM_BASE_URL`, `LLM_MODEL` and `LLM_API_KEY`. `--planner llm` sends every case to the LLM, and `--planner rules` never uses it.

## Limits

- The rules know logins, searches, menus and simple checks. Flows such as uploads or multi-page forms need new actions.
- `config/portal.json` is written by hand.
- Results come from a demo portal, not from a production application.

## Hackathon version and version 2

The hackathon version was built by a team; my part was the Excel reader, the test-case model and the generator class. It won, but it had real gaps: without an LLM running its output did not compile, and some tests asserted nothing. Version 2 is a rewrite that fixes this. The original code is in this repo's first commit.

> The hackathon's portal address, logins and patient names were replaced with placeholders.

## Contact

[LinkedIn](https://linkedin.com/in/harisamhita) · hari.samhita18@gmail.com
