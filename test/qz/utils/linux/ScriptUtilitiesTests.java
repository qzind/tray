package qz.utils.linux;

import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import qz.utils.SystemUtilities;

import java.net.URISyntaxException;
import java.nio.file.Path;

public class ScriptUtilitiesTests {
    @BeforeClass
    public void setUp() {
        if(SystemUtilities.isWindows() || SystemUtilities.isMac()) {
            throw new SkipException("Skipping non-linux OS");
        }
    }

    @DataProvider
    public Object[][] scripts() {
        return new Object[][]{
                { "chromium-debian.sh", "/usr/lib/chromium/chromium",},
                { "firefox-snap.sh", "/snap/bin/firefox" },
                { "firefox-ubuntu.sh", "/usr/lib/firefox/firefox" },
                { "firefox-gentoo.sh", "/usr/lib64/firefox/firefox" },
                { "firefox-deepin.sh", "/usr/lib64/dapper-hardened-browser/run-mozilla.sh" },
                { "firefox-azurelinux.sh", "/usr/lib64/firefox/firefox" },
        };
    }

    @Test(dataProvider = "scripts")
    public void testScriptParsing(String resource, String resolved) throws URISyntaxException {
        Path script = Path.of(ScriptUtilitiesTests.class.getResource("resources/" + resource).toURI());
        Assert.assertEquals(ScriptUtilities.parseExec(script, false).toString(), resolved);
    }
}
