package qz.ui.tray;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.swing.*;
import java.awt.*;

/**
 * Interface for JPopupMenu-wrapped TrayIcon implementations
 */
public abstract class AbstractSwingTrayIcon extends TrayIcon implements Trayable {
    private static final Logger log = LogManager.getLogger(AbstractSwingTrayIcon.class);
            
    public AbstractSwingTrayIcon() {
        super(new ImageIcon(new byte[1]).getImage());
    }

    @Override
    public void setVisible(boolean visible) {
        /* noop */        
    }

    @Override
    public boolean attach() {
        if(SystemTray.isSupported()) {
            try {
                SystemTray.getSystemTray().add(this);
                return true;
            } catch(AWTException e) {
                log.warn("Unable to attach {} to System Tray", this.getClass().getSimpleName());
            }
        }
        return false;
    }
}