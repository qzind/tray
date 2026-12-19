/*
 * Copyright (C) 2016 Tres Finocchiaro, QZ Industries, LLC
 *
 * LGPL 2.1 This is free software.  This software and source code are released under
 * the "LGPL 2.1 License".  A copy of this license should be distributed with
 * this software. http://www.gnu.org/licenses/lgpl-2.1.html
 */

package qz.ui.tray.mac;

import qz.ui.component.IconCache;
import qz.ui.tray.AbstractSwingTrayIcon;

import javax.swing.*;
import java.awt.*;

/**
 * Wraps a Swing JPopupMenu into an AWT PopupMenu to look native on macOS
 *
 * @author Tres Finocchiaro
 */
public class MacTrayIcon extends AbstractSwingTrayIcon {
    @Override
    public void setJPopupMenu(JPopupMenu source) {
        setPopupMenu(AwtMenuItemWrapper.wrapAll(source));
    }

    @Override
    public void setIcon(IconCache.Icon icon) {
        setImage(IconCache.getInstance().getImage(icon, getSize(), false));
    }



    @Override
    public Dimension getTraySize() {
        return getSize();
    }
}