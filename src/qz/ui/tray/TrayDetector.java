package qz.ui.tray;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import qz.App;
import qz.common.Sluggable;
import qz.ui.Themeable;
import qz.ui.component.IconCache;
import qz.ui.tray.fallback.DummyTrayIcon;
import qz.ui.tray.fallback.TaskBarTrayIcon;
import qz.ui.tray.linux.LinuxTrayIcon;
import qz.ui.tray.mac.MacTrayIcon;
import qz.ui.tray.windows.WindowsTrayIcon;
import qz.utils.PrefsSearch;
import qz.utils.SystemUtilities;

import javax.swing.*;
import java.awt.*;
import java.util.function.Supplier;

import static qz.App.getUserPrefs;
import static qz.utils.ArgValue.TRAY_SYSTEMTRAY_TYPE;

/**
 * Wrapper class to allow popup menu on a tray-less OS
 * @author Tres Finocchiaro
 */
public class TrayDetector implements Themeable {
    enum TrayType implements Sluggable {
        MAC(MacTrayIcon::new),
        WINDOWS(WindowsTrayIcon::new),
        LINUX(LinuxTrayIcon::new),
        TASKBAR(TaskBarTrayIcon::new),
        NONE(DummyTrayIcon::new),
        
        AUTO(); // empty supplier must come last

        private final Supplier<Trayable> supplier;
        
        TrayType() {
            this.supplier = fromOs().supplier;
        }
        
        TrayType(Supplier<Trayable> supplier) {
            this.supplier = supplier;
        }
        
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
                case MAC -> MAC;
                case WINDOWS -> WINDOWS;
                default -> LINUX;
            };
        }
        
        public Trayable getTray() {
            return supplier.get();
        }
    }
    
    private static final Logger log = LogManager.getLogger(TrayDetector.class);
    
    private Trayable tray = null;
    public Trayable tray() { return tray; }
    
    TrayType trayType;
    
    public TrayDetector() {
        this(TrayType.parse(PrefsSearch.getString(TRAY_SYSTEMTRAY_TYPE, getUserPrefs(), App.getTrayProperties())));
    }

    TrayDetector(TrayType trayType) {
        this.trayType = trayType;
    }
    
    public Trayable activate() {
        return activate(trayType);
    }
    
    private Trayable activate(TrayType trayType) {
        tray = (this.trayType = trayType).getTray();
        if(tray != null && tray.attach()) {
            return tray;
        }
        
        // if we failed to attach, try to activate the next best option
        tray = switch(trayType) {
            case AUTO, MAC, WINDOWS, LINUX -> activate(TrayType.TASKBAR); // recurse
            case TASKBAR -> activate(TrayType.NONE); // recurse
            default -> throw new UnsupportedOperationException(); // we should never get here
        };
        return tray;
    }

    public Trayable getTaskbar() { return tray; }

    public void setIcon(IconCache.Icon icon) {
        tray.setIcon(icon);
    }

    public void setToolTip(String tooltip) {
        tray.setToolTip(tooltip);
    }

    public void setJPopupMenu(JPopupMenu popup) {
        tray.setJPopupMenu(popup);
    }

    public void displayMessage(String caption, String text, TrayIcon.MessageType level) {
        tray.displayMessage(caption, text, level);
    }

    @Override
    public void refresh() {
        if(tray instanceof Themeable) {
            ((Themeable)tray).refresh();
        }
    }
}
