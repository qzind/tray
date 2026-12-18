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
import qz.ui.tray.fallback.FallbackIcon;

import java.awt.*;
import java.util.ArrayList;

import static qz.ui.tray.TrayWrapper.*;

public class TrayWrapperTests {
    private static final Logger log = LogManager.getLogger(TrayWrapperTests.class);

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
        TrayWrapper trayWrapper = new TrayWrapper(trayType);
        trayWrapper.init();
        Object tray = trayWrapper.activate();
        switch(tray) {
            case TrayIcon trayIcon -> {
                Assert.assertNotNull(tray);
                try {
                    trayIcon.setImage(IconCache.getInstance().getImage(IconCache.Icon.TRAY_READY));
                } catch(Throwable t) {
                    Assert.fail(t.toString());
                }
            }
            case FallbackIcon fallbackIcon -> {
                Assert.assertNotNull(tray);
                try {
                    fallbackIcon.setIcon(IconCache.Icon.TRAY_READY);
                } catch(Throwable t) {
                    Assert.fail(t.toString());
                }
            }
            default -> Assert.fail();
        }
    }
}