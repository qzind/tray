package qz.i18n;

import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import qz.common.Constants;

import java.util.Locale;

public class I18nTests {
    @DataProvider(name = "plainKeys")
    public Object[][] plainKeys() {
        return new Object[][] {
                // GatewayDialog reads these straight from the bundle
                { "allow", "Allow" },
                { "block", "Block" },
                { "viewRequestDetails", "View request details" },
                { "confirm", "Confirm" },
                { "details", "Details" },
                // these two still mirror the Constants.java literals, which pin the bundle value
                { "rememberThisDecision", Constants.REMEMBER_THIS_DECISION },
                { "blockSitesConfirm", Constants.BLOCK_SITES_CONFIRM },
        };
    }

    @Test
    public void testDefaultLocaleIsEnglish() {
        Assert.assertEquals(I18n.getLocale(), Locale.ENGLISH);
    }

    @Test(dataProvider = "plainKeys")
    public void testBundledStringMatchesJavaLiteral(String key, String expected) {
        Assert.assertEquals(I18n.get(key), expected);
    }

    @Test
    public void testMissingKeyFallsBackToKey() {
        Assert.assertEquals(I18n.get("no.such.key"), "no.such.key");
    }

    @DataProvider(name = "keptEnglish")
    public Object[][] keptEnglish() {
        return new Object[][] {
                // not bundled in this build yet
                { "zh-CN" },
                { "fr" },
                { "de-DE" },
                // unusable input
                { "not a tag!!" },
                { null },
                { "" },
                { "   " },
        };
    }

    @Test(dataProvider = "keptEnglish")
    public void testUnusableOrUnbundledLocaleKeepsEnglish(String tag) {
        I18n.setLocale(tag);
        Assert.assertEquals(I18n.getLocale(), Locale.ENGLISH);
        Assert.assertEquals(I18n.get("allow"), "Allow");
    }
}
