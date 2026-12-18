package qz.ui.tray;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import qz.App;
import qz.common.Sluggable;
import qz.ui.ThemeUtilities;
import qz.ui.Themeable;
import qz.ui.component.IconCache;
import qz.ui.tray.fallback.DummyIcon;
import qz.ui.tray.fallback.FallbackIcon;
import qz.ui.tray.fallback.TaskBarIcon;
import qz.ui.tray.mac.MacTrayIcon;
import qz.ui.tray.windows.WindowsTrayIcon;
import qz.utils.PrefsSearch;
import qz.utils.SystemUtilities;

import javax.swing.*;
import java.awt.*;

import static qz.App.getUserPrefs;
import static qz.utils.ArgValue.TRAY_SYSTEMTRAY_TYPE;

/**
 * Wrapper class to allow popup menu on a tray-less OS
 * @author Tres Finocchiaro
 */
public class TrayWrapper implements Themeable {
    enum TrayType implements Sluggable {
        AUTO,
        MAC,
        WINDOWS,
        LINUX,
        TASKBAR,
        NONE;
        
        public static TrayType parse(String s) {
            if(s != null && !s.isBlank()) {
                for(TrayType type : values()) {
                    if (type.slug().equals(s)) {
                        return type;
                    }
                }
                log.warn("Unable to parse System Tray Type '{}', falling back to '{}'", s, AUTO.slug());
            }
            return AUTO;
        }

        @Override
        public String slug() {
            return Sluggable.slugOf(this);
        }
        
        static TrayType fromOs() {
            return switch(SystemUtilities.getOs()) {
                case WINDOWS -> WINDOWS;
                case MAC -> MAC;
                default -> TASKBAR; // TODO: LINUX;
            };
        }
        
        public AbstractSwingTrayIcon getTray() {
            return switch(this) {
                case AUTO -> fromOs().getTray();
                case MAC -> new MacTrayIcon();
                case WINDOWS -> new WindowsTrayIcon();
                // case LINUX -> // TODO: new LinuxTrayIcon();
                default -> null;
            };
        }
    }
    
    private static final Logger log = LogManager.getLogger(TrayWrapper.class);

    private AbstractSwingTrayIcon tray = null;
    private FallbackIcon fallback = null;
    public AbstractSwingTrayIcon tray() { return tray; }
    
    TrayType trayType;
    
    public TrayWrapper() {
        this(TrayType.parse(PrefsSearch.getString(TRAY_SYSTEMTRAY_TYPE, getUserPrefs(), App.getTrayProperties())));
    }

    TrayWrapper(TrayType trayType) {
        this.trayType = trayType;
        init();
    }

    void init() {
        if(SystemTray.isSupported()) {
            tray = trayType.getTray();
        }
        
        // Fallback to task bar
        if(tray == null && trayType != TrayType.NONE) {
            fallback = new TaskBarIcon();
        } else {
            log.warn("Not attaching to a system tray or taskbar.  User interface will be limited.");
            fallback = new DummyIcon();
        }
    }

    public Object activate() {
        if(tray != null) {
            try {
                SystemTray.getSystemTray().add(tray);
                return tray;
            } catch(AWTException awt) {
                log.error("Could not attach tray, falling back to taskbar mode");
                trayType = TrayType.TASKBAR;
                return activate(); // recurse
            }
        } else {
            showTaskbar();
            return fallback;
        }
    }

    public FallbackIcon getTaskbar() { return fallback; }

    public void setIcon(IconCache.Icon icon) {
        if (tray != null) {
            tray.setImage(
                    // Use TRAY_LOADING, TRAY_READY if the underlying system prefers it
                    IconCache.getInstance().getImage(
                            icon.getIcon(ThemeUtilities.getTraySaturation()),
                            tray.getSize(),
                            SystemUtilities.isDarkTaskbar(false)));
        } else {
            fallback.setIcon(icon);
        }
    }

    public void setImage(Image image) {
        if (tray != null) {
            tray.setImage(image);
        } else {
            fallback.setIconImage(image);
        }
    }

    public Dimension getSize() {
        return tray != null ? tray.getSize() : fallback.getSize();
    }

    public void setToolTip(String tooltip) {
        if (tray != null) {
            tray.setToolTip(tooltip);
        }
    }

    public void setJPopupMenu(JPopupMenu popup) {
        if (tray != null) {
            tray.setJPopupMenu(popup);
        } else {
            fallback.setJPopupMenu(popup);
        }
    }

    public void displayMessage(String caption, String text, TrayIcon.MessageType level) {
        if (tray != null) {
            tray.displayMessage(caption, text, level);
        } else {
            // FIXME: taskbar.displayMessage(caption, text, level);
        }
    }

    public void showTaskbar() {
        if (getTaskbar() != null) {
            fallback.setVisible(true);
            fallback.setState(Frame.ICONIFIED);
        }
    }

    @Override
    public void refresh() {
        if(fallback instanceof Themeable) {
            ((Themeable)fallback).refresh();
        }
    }

    public boolean isTraySupported() {
        return switch(SystemUtilities.getOs()) {
            case  MAC, WINDOWS -> SystemTray.isSupported();
            default -> false; // TODO: Linux: Leverage D-Bus detection
        };
    }
}
