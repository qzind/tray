package qz.communication;

import jssc.SerialPort;
import jssc.SerialPortEvent;
import org.codehaus.jettison.json.JSONObject;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;

public class SerialIOTests {

    private static class StubSerialPort extends SerialPort {
        private final byte[] payload;

        StubSerialPort(byte[] payload) {
            super("MOCK");
            this.payload = payload;
        }

        @Override
        public byte[] readBytes(int byteCount, int timeout) {
            return payload;
        }
    }

    private static SerialIO createSerialIO(byte[] payload, SerialOptions opts) throws Exception {
        SerialIO io = new SerialIO("MOCK", null);

        Field portField = SerialIO.class.getDeclaredField("port");
        portField.setAccessible(true);
        portField.set(io, new StubSerialPort(payload));

        Field optsField = SerialIO.class.getDeclaredField("serialOpts");
        optsField.setAccessible(true);
        optsField.set(io, opts);

        return io;
    }

    @Test
    public void testFixedWidthResponseUsesConfiguredEncoding() throws Exception {
        String expected = "caf\u00e9";
        byte[] latin1Bytes = expected.getBytes(StandardCharsets.ISO_8859_1);

        JSONObject optsJson = new JSONObject("{\"encoding\": \"ISO-8859-1\", \"rx\": {\"width\": " + latin1Bytes.length + "}}");
        SerialOptions opts = new SerialOptions(optsJson, true);
        SerialIO io = createSerialIO(latin1Bytes, opts);

        SerialPortEvent event = new SerialPortEvent("MOCK", SerialPortEvent.RXCHAR, latin1Bytes.length);
        String actual = io.processSerialEvent(event);

        Assert.assertEquals(actual, expected);
    }
}
