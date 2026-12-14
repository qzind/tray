package qz.i18n;

import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import qz.common.Constants;

import java.util.Locale;

public class I18nTests {
    @BeforeMethod
    public void resetToEnglish() {
        I18n.setLocale("en");
    }

    @DataProvider(name = "englishValues")
    public Object[][] englishValues() {
        return new Object[][] {
                // GatewayDialog reads these straight from the bundle
                { "gateway.allow", "Allow" },
                { "gateway.block", "Block" },
                { "gateway.viewRequestDetails", "View request details" },
                { "gateway.confirm", "Confirm" },
                { "gateway.details", "Details" },
                // these two still mirror the Constants.java literals, which pin the bundle value
                { "gateway.rememberThisDecision", Constants.REMEMBER_THIS_DECISION },
                { "gateway.blockSitesConfirm", Constants.BLOCK_SITES_CONFIRM },
        };
    }

    @Test(dataProvider = "englishValues")
    public void testEnglishValue(String key, String expected) {
        Assert.assertEquals(I18n.get(key), expected);
    }

    @Test
    public void testFormattedConfirmationMatchesGatewayOutput() {
        Assert.assertEquals(I18n.format("gateway.blockSitesConfirm", "Example Org"),
                            "Permanently block \"Example Org\" from accessing local resources?");
    }

    @Test
    public void testMissingKeyFallsBackToKey() {
        Assert.assertEquals(I18n.get("no.such.key"), "no.such.key");
    }

    @Test
    public void testExplicitEnglishIgnoresFrenchMachineLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.FRANCE);
            I18n.setLocale("en");
            Assert.assertEquals(I18n.getLocale(), Locale.ENGLISH);
            Assert.assertEquals(I18n.get("gateway.allow"), "Allow");
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    public void testBadTagResetsActiveFrenchToEnglish() {
        I18n.setLocale("fr");
        Assert.assertEquals(I18n.getLocale(), Locale.FRENCH);
        Assert.assertEquals(I18n.get("gateway.allow"), "Autoriser");

        I18n.setLocale("not a tag!!");
        Assert.assertEquals(I18n.getLocale(), Locale.ENGLISH);
        Assert.assertEquals(I18n.get("gateway.allow"), "Allow");
    }

    @DataProvider(name = "keptEnglish")
    public Object[][] keptEnglish() {
        return new Object[][] {
                { "zh-CN" },
                { null },
                { "" },
        };
    }

    @Test(dataProvider = "keptEnglish")
    public void testUnusableOrUnbundledLocaleResetsToEnglish(String tag) {
        I18n.setLocale("fr");
        I18n.setLocale(tag);
        Assert.assertEquals(I18n.getLocale(), Locale.ENGLISH);
        Assert.assertEquals(I18n.get("gateway.allow"), "Allow");
    }
}
