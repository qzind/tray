package qz.ui.tray.fallback;

import qz.ui.component.IconCache;

import javax.swing.*;
import java.awt.*;

public interface FallbackIcon {
    void setJPopupMenu(JPopupMenu popup);
    void setIcon(IconCache.Icon icon);
    void setTaskBarIcon(Image image);
    void setVisible(boolean visible);
    void setIconImage(Image image);
    Dimension getSize();
    void setState(int state);
}
