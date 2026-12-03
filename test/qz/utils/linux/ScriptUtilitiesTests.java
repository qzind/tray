package qz.utils.linux;

import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.net.URISyntaxException;
import java.nio.file.Path;

public class ScriptUtilitiesTests {
    @DataProvider
    public Object[][] scripts() {
        return new Object[][]{
                { "chromium-debian.sh", "/usr/lib/chromium/chromium",},
                { "firefox-snap.sh", "/snap/bin/firefox" },
                { "firefox-ubuntu.sh", "/usr/lib/firefox/firefox" },
        };
    }

    @Test(dataProvider = "scripts")
    public void testScriptParsing(String resource, String resolved) throws URISyntaxException {
        Path script = Path.of(ScriptUtilitiesTests.class.getResource("resources/" + resource).toURI());
        Assert.assertEquals(ScriptUtilities.parseExec(script, false).toString(), resolved);
    }
}
