package qz.ui.tray.windows;

import qz.ui.ThemeUtilities;
import qz.ui.component.IconCache;
import qz.ui.component.iconcache.Saturation;
import qz.ui.tray.AbstractSwingTrayIcon;
import qz.ui.tray.TrayMenu;
import qz.utils.SystemUtilities;
import qz.utils.WindowsUtilities;

import javax.swing.*;
import java.awt.*;

/**
 * Displays a JPopupMenu upon click of the Windows System Tray area as enhanced menu to what AWT provides.
 *
 * @author Tres Finocchiaro
 */
public class WindowsTrayIcon extends AbstractSwingTrayIcon implements TrayMenu.WantsMenu {
    private final Dimension size;

    public WindowsTrayIcon() {
        super();
        setImageAutoSize(true); // undocumented high dpi behavior
        size = calculateSize();
    }

    @Override
    public void setJPopupMenu(JPopupMenu menu) {
        new TrayMenu().setJPopupMenu(menu);
    }

    @Override
    public void setIcon(IconCache.Icon icon) {
        // Older windows versions look bad with monochrome icons, check first
        Saturation saturation = ThemeUtilities.getTraySaturation();
        setImage(IconCache.getInstance().getImage(icon.getEqivelent(saturation), size, SystemUtilities.isDarkTaskbar()));
    }

    /**
     * Windows misreports the tray size on high dpi displays
     */
    public Dimension calculateSize() {
        double scaleFactor = WindowsUtilities.getScaleFactor();
        if(scaleFactor > 1.0) {
            int w = super.getSize().width;
            int h = super.getSize().height;
            return new Dimension((int)(w * scaleFactor), (int)(h * scaleFactor));
        }
        return super.getSize();
    }


    @Override
    public Dimension getTraySize() {
        return size;
    }
}
