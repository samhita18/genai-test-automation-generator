package tests;

import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.Test;

public class PortalNavigationTest extends BaseTest {

    @Test(description = "TC_SMIT_05: Navigate to Messages tab")
    public void verifyMessageTab_TC_SMIT_05() {
        // Precondition: User should be logged into SMIT Portal and be on the default Patient List Tab
        login("test_user", "test_password");
        // Click on Messages tab to navigate
        navigation.openMessages();
        // Expected: System should correctly navigate to the Messages tab
        Assert.assertTrue(messagesPage.isOpen(), "should be on the messages page");
        Assert.assertTrue(messagesPage.hasRequiredElements(), "the messages page should show all its elements");
    }

    @Test(description = "TC_SMIT_06: Navigate to Dashboard")
    public void verifyDashboardNavigation_TC_SMIT_06() {
        // Precondition: User should be logged into SMIT Portal
        login("test_user", "test_password");
        // Click on Dashboard or Home tab to navigate
        navigation.openDashboard();
        // Expected: System should correctly navigate to the Dashboard page
        Assert.assertTrue(dashboardPage.isOpen(), "should be on the dashboard page");
        Assert.assertTrue(dashboardPage.hasRequiredElements(), "the dashboard page should show all its elements");
    }
}
