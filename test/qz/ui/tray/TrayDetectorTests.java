package qz.ui.tray;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import qz.App;
import qz.ui.component.IconCache;

import java.awt.*;
import java.util.ArrayList;

import static qz.ui.tray.TrayDetector.*;

public class TrayDetectorTests {
    private static final Logger log = LogManager.getLogger(TrayDetectorTests.class);

    @BeforeClass
    public void setup() {
        if(App.isHeadless()) {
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
        trayDetector.init();
        Object tray = trayDetector.activate();
        switch(tray) {
            case TrayIcon trayIcon -> {
                Assert.assertNotNull(tray);
                try {
                    trayIcon.setImage(IconCache.getInstance().getImage(IconCache.Icon.TRAY_READY));
                } catch(Throwable t) {
                    Assert.fail(t.toString());
                }
            }
            case Trayable trayable -> {
                Assert.assertNotNull(tray);
                try {
                    trayable.setIcon(IconCache.Icon.TRAY_READY);
                } catch(Throwable t) {
                    Assert.fail(t.toString());
                }
            }
            default -> Assert.fail();
        }
    }
}