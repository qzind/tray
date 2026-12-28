package qz.ui.tray;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import qz.App;
import qz.common.Sluggable;
import qz.ui.tray.fallback.DummyTrayIcon;
import qz.ui.tray.fallback.TaskBarTrayIcon;
import qz.ui.tray.linux.LinuxTrayIcon;
import qz.ui.tray.mac.MacTrayIcon;
import qz.ui.tray.windows.WindowsTrayIcon;
import qz.utils.PrefsSearch;
import qz.utils.SystemUtilities;

import javax.swing.*;
import java.awt.*;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import static qz.App.getUserPrefs;
import static qz.utils.ArgValue.*;

/**
 * Utility class for detecting and loading the best System Tray
 * 
 * @author Tres Finocchiaro
 */
public class TrayDetector {
    private static final Logger log = LogManager.getLogger(TrayDetector.class);
    
    public enum TrayType implements Sluggable {
        MAC(MacTrayIcon::new, SystemTray::isSupported),
        WINDOWS(WindowsTrayIcon::new, SystemTray::isSupported),
        LINUX(LinuxTrayIcon::new),
        TASKBAR(TaskBarTrayIcon::new),
        NONE(DummyTrayIcon::new),
        
        AUTO(); // empty supplier must come last

        private final Supplier<Trayable> supplier;
        private final BooleanSupplier supported;
        
        TrayType() {
            TrayType auto = fromOs();
            this.supplier = auto.supplier;
            this.supported = auto.supported;
        }
        
        TrayType(Supplier<Trayable> supplier) {
            this.supplier = supplier;
            this.supported = () -> true;
        }

        TrayType(Supplier<Trayable> supplier, BooleanSupplier supported) {
            this.supplier = supplier;
            this.supported = supported;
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
            if(!supported.getAsBoolean()) {
                TrayType fallback = TASKBAR;
                log.warn("System reports the System Tray is not supported; Falling back to '{}'", fallback.slug());
                return fallback.getTray();
            }
            return supplier.get();
        }
    }

    private TrayType trayType;
    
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
        Trayable tray = (this.trayType = trayType).getTray();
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
}
