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
        private byte[] payload;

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

    private static void setPayload(SerialIO io, byte[] payload) throws Exception {
        Field portField = SerialIO.class.getDeclaredField("port");
        portField.setAccessible(true);
        ((StubSerialPort)portField.get(io)).payload = payload;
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

    @Test
    public void testResponseOptionsWithoutPortSettings() throws Exception {
        SerialOptions opts = new SerialOptions(new JSONObject("{\"rx\": {\"untilNewline\": true}}"), false);

        Assert.assertNull(opts.getPortSettings());
        Assert.assertTrue(opts.getResponseFormat().isBoundNewline());
    }

    @Test
    public void testSendOptionsKeepOpenPortSettings() throws Exception {
        SerialOptions.PortSettings open = new SerialOptions(new JSONObject("{\"baudRate\": \"115200\", \"encoding\": \"ISO-8859-1\"}"), true).getPortSettings();

        SerialOptions rxOnly = new SerialOptions(new JSONObject("{\"rx\": {\"untilNewline\": true}}"), false, open);
        Assert.assertNull(rxOnly.getPortSettings());
        Assert.assertEquals(rxOnly.getResponseFormat().getEncoding(), StandardCharsets.ISO_8859_1);

        SerialOptions encodingOnly = new SerialOptions(new JSONObject("{\"encoding\": \"UTF-16LE\", \"rx\": {}}"), false, open);
        Assert.assertEquals(encodingOnly.getPortSettings().getEncoding(), StandardCharsets.UTF_16LE);
        Assert.assertEquals(encodingOnly.getPortSettings().getBaudRate(), 115200);
        Assert.assertEquals(encodingOnly.getResponseFormat().getEncoding(), StandardCharsets.UTF_16LE);
    }

    @Test
    public void testEmptyBoundedResponseDoesNotBlockLaterResponses() throws Exception {
        JSONObject optsJson = new JSONObject("{\"rx\": {\"start\": \"0x02\", \"end\": \"0x0D\"}}");
        SerialIO io = createSerialIO(new byte[] {0x02, 0x0D}, new SerialOptions(optsJson, true));

        Assert.assertNull(io.processSerialEvent(new SerialPortEvent("MOCK", SerialPortEvent.RXCHAR, 2)));

        byte[] next = {0x02, 'A', 'B', 'C', 0x0D};
        setPayload(io, next);

        Assert.assertEquals(io.processSerialEvent(new SerialPortEvent("MOCK", SerialPortEvent.RXCHAR, next.length)), "ABC");
    }
}
