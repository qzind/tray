package qz.utils;

import org.testng.Assert;
import org.testng.annotations.Test;

public class ByteUtilitiesTests {

    @Test
    public void testParseBytesUnsignedHighBit() {
        // Single byte >= 0x80 (128..255)
        Assert.assertEquals(ByteUtilities.parseBytes(new byte[] {(byte)0x80}, 0, 1, ByteUtilities.Endian.BIG), 128);
        Assert.assertEquals(ByteUtilities.parseBytes(new byte[] {(byte)0xFF}, 0, 1, ByteUtilities.Endian.BIG), 255);
        Assert.assertEquals(ByteUtilities.parseBytes(new byte[] {(byte)0x80}, 0, 1, ByteUtilities.Endian.LITTLE), 128);
        Assert.assertEquals(ByteUtilities.parseBytes(new byte[] {(byte)0xFF}, 0, 1, ByteUtilities.Endian.LITTLE), 255);

        // Multi-byte with high bit set and non-zero startIndex
        byte[] frame = new byte[] {0x02, 0x01, (byte)0x80, (byte)0xFF};
        Assert.assertEquals(ByteUtilities.parseBytes(frame, 1, 2, ByteUtilities.Endian.BIG), 0x0180);
        Assert.assertEquals(ByteUtilities.parseBytes(frame, 1, 2, ByteUtilities.Endian.LITTLE), 0x8001);
        Assert.assertEquals(ByteUtilities.parseBytes(frame, 2, 2, ByteUtilities.Endian.BIG), 0x80FF);
        Assert.assertEquals(ByteUtilities.parseBytes(frame, 2, 2, ByteUtilities.Endian.LITTLE), 0xFF80);
    }

    @Test
    public void testHexStringToByteArrayTwoCharHex() {
        Assert.assertEquals(ByteUtilities.hexStringToByteArray("10"), new byte[] {0x10});
        Assert.assertEquals(ByteUtilities.hexStringToByteArray("1B"), new byte[] {0x1B});
        Assert.assertEquals(ByteUtilities.hexStringToByteArray("80"), new byte[] {(byte)0x80});
        Assert.assertEquals(ByteUtilities.hexStringToByteArray("FF"), new byte[] {(byte)0xFF});
        Assert.assertEquals(ByteUtilities.hexStringToByteArray("ff"), new byte[] {(byte)0xFF});
        Assert.assertEquals(ByteUtilities.hexStringToByteArray("x1B"), new byte[] {0x1B});
        Assert.assertEquals(ByteUtilities.hexStringToByteArray("1B40"), new byte[] {0x1B, 0x40});
    }
}
