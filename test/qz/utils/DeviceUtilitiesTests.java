package qz.utils;

import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.nio.charset.StandardCharsets;

public class DeviceUtilitiesTests {

    @DataProvider(name = "characterData")
    public Object[][] characterData() {
        return new Object[][] {
                // hex character literals
                {"0x0002", new byte[] {0x02}},
                {"0X0D", new byte[] {0x0D}},
                {"\\u000D", new byte[] {0x0D}},
                {"\\x1B", new byte[] {0x1B}},
                // plain text which happens to end in hex digits
                {"1234", new byte[] {'1', '2', '3', '4'}},
                {"CAFE", new byte[] {'C', 'A', 'F', 'E'}},
                {"AT+1", new byte[] {'A', 'T', '+', '1'}}
        };
    }

    @Test(dataProvider = "characterData")
    public void characterBytes(String input, byte[] expected) {
        Assert.assertEquals(DeviceUtilities.characterBytes(input, StandardCharsets.UTF_8), expected);
    }
}
