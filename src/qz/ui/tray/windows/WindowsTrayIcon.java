package qz.ui.tray.windows;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import qz.common.Constants;
import qz.ui.ThemeUtilities;
import qz.ui.component.IconCache;
import qz.ui.component.iconcache.Saturation;
import qz.ui.tray.TrayDetector;
import qz.ui.tray.Trayable;
import qz.utils.ArgValue;
import qz.utils.SystemUtilities;
import qz.utils.WindowsUtilities;

import javax.swing.*;
import java.awt.*;

import static com.sun.jna.platform.win32.WinReg.HKEY_CURRENT_USER;

/**
 * Displays a JPopupMenu upon click of the Windows System Tray area as enhanced menu to what AWT provides.
 *
 * @author Tres Finocchiaro
 */
public class WindowsTrayIcon extends JPopupMenuTrayIcon implements Trayable {
    private final Logger log = LogManager.getLogger(WindowsTrayIcon.class);
    
    private static final String TRAY_REG_CHEVRON_KEY = "Software\\Classes\\Local Settings\\Software\\Microsoft\\Windows\\CurrentVersion\\TrayNotify";
    private static final String TRAY_REG_POLICY_KEY = "Software\\Microsoft\\Windows\\CurrentVersion\\Policies\\Explorer";

    public WindowsTrayIcon() {
        super(new ImageIcon(new byte[0]).getImage());
        setImageAutoSize(true); // undocumented high dpi behavior
    }

    @Override
    public void setIcon(IconCache.Icon icon) {
        // Older windows versions look bad with monochrome icons, check first
        Saturation saturation = ThemeUtilities.getTraySaturation();
        setImage(IconCache.getInstance().getImage(icon.getEquivalent(saturation), calculateSize(), SystemUtilities.isDarkTaskbar()));
    }

    /**
     * Windows misreports the tray size on high dpi displays
     */
    public Dimension calculateSize() {
        if(SystemUtilities.isWindows()) {
            double scaleFactor = WindowsUtilities.getScaleFactor();
            if (scaleFactor > 1.0) {
                int w = super.getSize().width;
                int h = super.getSize().height;
                return new Dimension((int)(w * scaleFactor), (int)(h * scaleFactor));
            }
        }
        return super.getSize();
    }

    /**
     * Check known configurations which hide the Windows SystemTray area
     */
    @Override
    public boolean attach() {
        if (!SystemTray.isSupported()) {
            return false;
        }

        // Unit tests may run on other platforms
        if (SystemUtilities.isWindows()) {
            // Windows 11 22H2+: Check chevron is visible
            Integer chevronVisibility = WindowsUtilities.getRegInt(HKEY_CURRENT_USER, TRAY_REG_CHEVRON_KEY, "SystemTrayChevronVisibility");
            if (chevronVisibility != null && chevronVisibility == 0) {
                log.warn("Windows reports 'SystemTrayChevronVisibility=0', so most System Tray icons are hidden.  If the icon for {} doesn't show, enable 'Hidden icon menu' through Personalization settings or set '-D{}={}' to utilize a fallback user interface.", Constants.ABOUT_TITLE, ArgValue.TRAY_SYSTEMTRAY_TYPE.getMatch(), TrayDetector.TrayType.TASKBAR.slug());
            }

            // Windows 2003+: Check user policy (assume "0" if key is missing)
            Integer explorerPolicy = WindowsUtilities.getRegInt(HKEY_CURRENT_USER, TRAY_REG_POLICY_KEY, "NoTrayItemsDisplay");
            if (explorerPolicy != null && explorerPolicy == 1) {
                return false;
            }
        }

        try {
            SystemTray.getSystemTray().add(this);
            return true;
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
