package qz.ui.tray.linux;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import qz.ui.component.IconCache;
import qz.ui.tray.Trayable;

import javax.swing.*;
import java.awt.*;

/**
 * Placeholder for a Linux-Native System Tray (e.g. via D-Bus)
 */
public class LinuxTrayIcon implements Trayable {
    private static final Logger log = LogManager.getLogger(LinuxTrayIcon.class);
    
    @Override
    public void setJPopupMenu(JPopupMenu popup) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setIcon(IconCache.Icon icon) {
        throw new UnsupportedOperationException();
    }
    
    @Override
    public void setVisible(boolean visible) {
        throw new UnsupportedOperationException();
    }
    
    @Override
    public Dimension getTraySize() {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setToolTip(String tooltip) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void displayMessage(String caption, String text, TrayIcon.MessageType messageType) {
        throw new UnsupportedOperationException();
    }

    static void message(String caption, String text, TrayIcon.MessageType messageType) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean attach() {
        return false;
    }
}
