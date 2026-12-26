/*
 * Copyright (C) 2016 Tres Finocchiaro, QZ Industries, LLC
 *
 * LGPL 2.1 This is free software.  This software and source code are released under
 * the "LGPL 2.1 License".  A copy of this license should be distributed with
 * this software. http://www.gnu.org/licenses/lgpl-2.1.html
 */

package qz.ui.tray.mac;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import qz.ui.component.IconCache;
import qz.ui.tray.Trayable;

import javax.swing.*;
import java.awt.*;

/**
 * Wraps a Swing JPopupMenu into an AWT PopupMenu to look native on macOS
 *
 * @author Tres Finocchiaro
 */
public class MacTrayIcon extends TrayIcon implements Trayable {
    private final Logger log = LogManager.getLogger(MacTrayIcon.class);
    
    public MacTrayIcon() {
        super(new ImageIcon(new byte[1]).getImage());
    }

    @Override
    public void setJPopupMenu(JPopupMenu source) {
        setPopupMenu(AwtMenuItemWrapper.wrapAll(source));
    }

    @Override
    public void setIcon(IconCache.Icon icon) {
        setImage(IconCache.getInstance().getImage(icon, getSize(), false));
    }
    
    @Override
    public boolean attach() {
        // Add this icon
        if (!SystemTray.isSupported()) {
            return false;
        }
       
        try {
            SystemTray.getSystemTray().add(this);
            return true; // TODO: add FFM/JNA check for NSStatusItem.isVisible
        } catch(AWTException e) {
            log.warn("Unable to attach {} to System Tray", this.getClass().getSimpleName());
        }
        return false;
    }

    @Override
    public void dispose() {
        SystemTray.getSystemTray().remove(this);
    }
}