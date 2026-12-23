package qz.ui.tray;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import qz.ui.component.IconCache;
import qz.ui.tray.fallback.DummyTrayIcon;
import qz.ui.tray.fallback.TaskBarTrayIcon;
import qz.ui.tray.mac.MacTrayIcon;
import qz.ui.tray.windows.WindowsTrayIcon;

import java.awt.*;
import java.util.ArrayList;

import static qz.ui.tray.TrayDetector.*;

public class TrayDetectorTests {
    private static final Logger log = LogManager.getLogger(TrayDetectorTests.class);

    @BeforeClass
    public void setup() {
        if(GraphicsEnvironment.isHeadless()) {
            throw new SkipException("Tests require a graphical environment");
        }
    }
    
    @DataProvider
    public Object[][] selections() {
        ArrayList<Object[]> trayConstructors = new ArrayList<>();
        for(TrayType type : TrayType.values()) {
            trayConstructors.add(new Object[]{type});
        }
        return trayConstructors.toArray(new Object[trayConstructors.size()][]);
    }

    @Test(dataProvider = "selections")
    void testSelection(TrayType trayType) {
        log.debug("TrayType: {}", trayType);
        TrayDetector trayDetector = new TrayDetector(trayType);
        Trayable tray = trayDetector.activate();
        
        // Make sure we don't accidentally fall back to TaskBarTrayIcon or DummyTrayIcon when we shouldn't
        Assert.assertTrue(switch(trayType == TrayType.AUTO ? TrayType.fromOs() : trayType) {
            case AUTO -> false; // should be filtered out above
            case TASKBAR -> tray instanceof TaskBarTrayIcon;
            case LINUX -> tray instanceof TaskBarTrayIcon; // TODO: Switch to LinuxTrayIcon
            case WINDOWS -> tray instanceof WindowsTrayIcon;
            case MAC -> tray instanceof MacTrayIcon;
            case NONE -> tray instanceof DummyTrayIcon;
        });
        
        Assert.assertNotNull(tray);
        tray.setIcon(IconCache.Icon.TRAY_READY);
    }
}