package tests;

import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.Test;

public class PatientSearchTest extends BaseTest {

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

    @Test(description = "TC_SMIT_03: Search user using search field")
    public void verifyPatientSearch_TC_SMIT_03() {
        // Precondition: User should be logged into SMIT Portal and be on the default Patient List Tab
        login("test_user", "test_password");
        // Enter patient's valid Last name and search
        patientsPage.enterSearchBox("TestLast");
        patientsPage.clickSearchButton();
        // Expected: System should display the correct user in the search result
        Assert.assertTrue(patientsPage.resultsContain("TestFirst TestLast"), "TestFirst TestLast should be in the results");
        Assert.assertTrue(patientsPage.resultsAllMatch("TestLast"), "only matches for TestLast should be listed");
    }

    @Test(description = "TC_SMIT_04: Search user using search field")
    public void verifyPatientSearch_TC_SMIT_04() {
        // Precondition: User should be logged into SMIT Portal and be on the default Patient List Tab
        login("test_user", "test_password");
        // Enter both valid first name and valid last name and search
        patientsPage.enterSearchBox("TestFirst TestLast");
        patientsPage.clickSearchButton();
        // Expected: System should display the correct user in the search result
        Assert.assertTrue(patientsPage.resultsContain("TestFirst TestLast"), "TestFirst TestLast should be in the results");
        Assert.assertTrue(patientsPage.resultsAllMatch("TestFirst TestLast"), "only matches for TestFirst TestLast should be listed");
    }
}
