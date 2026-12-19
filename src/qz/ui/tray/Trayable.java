package qz.ui.tray;

import qz.ui.component.IconCache;

import javax.swing.*;
import java.awt.*;

public interface Trayable {
    void setJPopupMenu(JPopupMenu popup);
    void setIcon(IconCache.Icon icon);
    void setVisible(boolean visible);
    Dimension getTraySize();
    void setToolTip(String tooltip);
    void displayMessage(String caption, String text, TrayIcon.MessageType messageType);
    boolean attach();
}
