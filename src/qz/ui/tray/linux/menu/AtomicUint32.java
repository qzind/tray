package qz.ui.tray.linux.menu;

import org.freedesktop.dbus.types.UInt32;

import java.util.concurrent.atomic.AtomicLong;

public class AtomicUint32 extends AtomicLong {
    public AtomicUint32(long l) {
        super(l);
    }

    public UInt32 increment() {
        return new UInt32(incrementAndGet());
    }

    public UInt32 toUInt32() {
        return new UInt32(get());
    }
}
