package qz.ui.tray.fallback;

import qz.ui.component.IconCache;

import javax.swing.*;
import java.awt.*;

public class DummyIcon implements FallbackIcon {
    @Override
    public void setJPopupMenu(JPopupMenu popup) {}

    @Override
    public void setIcon(IconCache.Icon icon) {}

    @Override
    public void setTaskBarIcon(Image image) {}

    @Override
    public void setVisible(boolean visible) {}

    @Override
    public void setIconImage(Image image) {}
    
    @Override
    public Dimension getSize() {
        return new Dimension(16, 16);
    }

    @Override
    public void setState(int state) {}
}
