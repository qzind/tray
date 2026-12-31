package qz.ui.tray.linux;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import qz.ui.component.IconCache;
import qz.ui.tray.Trayable;
import qz.ui.tray.linux.menu.LinuxDbusMenu;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;

/**
 * Placeholder for a Linux-Native System Tray (e.g. via D-Bus)
 */
public class LinuxTrayIcon implements Trayable {
    private static final Logger log = LogManager.getLogger(LinuxTrayIcon.class);

    private LinuxStatusNotifierTray tray;
    private LinuxDbusMenu menu;
    
    @Override
    public void setJPopupMenu(JPopupMenu popup) {
        menu.setJPopupMenu(popup);
    }

    @Override
    public void setIcon(IconCache.Icon icon) {
        System.err.println("setIcon not implemented");
    }

    @Override
    public void setToolTip(String tooltip) {
        System.err.println("tooltip not implemented");
    }

    @Override
    public void displayMessage(String caption, String text, TrayIcon.MessageType messageType) {
        System.err.println("displayMessage not implemented");
    }
    
    @Override
    public boolean attach() {
        LinuxSniProbe probe = LinuxSniProbe.inspect();
        if(!probe.canAttemptStatusNotifier()) {
            return false;
        }
        
        menu = new LinuxDbusMenu();
        try {
            tray = new LinuxStatusNotifierTray(probe, menu);
            return true;
        } catch(Exception e) {
            log.warn("Unable to start {}, using taskbar fallback", LinuxStatusNotifierTray.class.getSimpleName(), e);
            dispose();
        }
        return false;
    }

    @Override
    public void dispose() {
        if(tray != null) {
            try {
                tray.close();
            }
            catch(IOException e) {
                log.warn("Failed to call {}.close()", tray.getClass().getSimpleName(), e);
            }
        }
    }
}
