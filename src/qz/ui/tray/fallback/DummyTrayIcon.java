package qz.ui.tray.fallback;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import qz.ui.component.IconCache;
import qz.ui.tray.Trayable;

import javax.swing.*;
import java.awt.*;

/**
 * Stub fallback tray that does absolutely nothing except preventing startup crashes
 */
public class DummyTrayIcon implements Trayable {
    private static final Logger log = LogManager.getLogger(DummyTrayIcon.class);
    
    @Override
    public void setJPopupMenu(JPopupMenu popup) {}

    @Override
    public void setIcon(IconCache.Icon icon) {}
    
    @Override
    public void setVisible(boolean visible) {}
    
    @Override
    public Dimension getTraySize() {
        return new Dimension(16, 16);
    }

    @Override
    public void setToolTip(String tooltip) {}

    @Override
    public void displayMessage(String caption, String text, TrayIcon.MessageType messageType) {
        message(caption, text, messageType);
    }

    static void message(String caption, String text, TrayIcon.MessageType messageType) {
        Level level = switch(messageType) {
            case INFO, NONE -> Level.INFO;
            case WARNING -> Level.WARN;
            case ERROR -> Level.ERROR;
        };
        log.log(level, "{}: {}", caption, text);
    }

    @Override
    public boolean attach() {
        return true;
    }
}
