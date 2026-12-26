package tests;

import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.Test;

public class PortalAuthenticationTest extends BaseTest {

    @Test(description = "TC_SMIT_01: Login to the SMIT portal")
    public void loginPortal_TC_SMIT_01() {
        // Navigate to the Welldoc SMIT Portal
        loginPage.open();
        // Enter the Username and Password to login
        loginPage.enterUsername("test_user");
        loginPage.enterPassword("test_password");
        loginPage.clickLoginButton();
        // Expected: System should allow the user to successfully login if they provided the correct credentials
        Assert.assertTrue(patientsPage.isOpen(), "should be on the patients page");
        Assert.assertTrue(navigation.isComplete(), "every menu link should be visible");
    }
}
