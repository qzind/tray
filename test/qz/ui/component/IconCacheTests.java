package qz.ui.component;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import qz.ui.component.IconCache.Icon;
import qz.ui.component.iconcache.Cache;
import qz.ui.component.iconcache.Format;
import qz.ui.component.iconcache.Theme;
import qz.utils.FileUtilities;

import javax.swing.*;
import javax.swing.border.BevelBorder;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

import static qz.ui.component.IconCache.Icon.*;

public class IconCacheTests {
    private static final Logger log = LogManager.getLogger(IconCacheTests.class);

    private IconCache svgCache;
    private IconCache mixedCache;
    private IconCache mixedAsymCache;

    @BeforeClass
    public void setUp() {
        svgCache = new IconCache();
        mixedCache = new IconCache(Paths.get("resources_mixed"));
        mixedAsymCache = new IconCache(Paths.get("resources_mixed_asymmetric"));
    }

    @DataProvider
    public Object[][] iconSizeTheme() {
        return Arrays.stream(Icon.values())
                .flatMap(icon -> Arrays.stream(icon.getType().getHeights())
                        .boxed() // Converts int to Integer if getSizes() returns int[]
                        .flatMap(size -> {
                            return Arrays.stream(Theme.values())
                                    .map(theme -> new Object[]{icon, size, theme});
                        }))
                .toArray(Object[][]::new);
    }

    @Test(dataProvider = "iconSizeTheme", priority = 1)
    public void testSvgAssetSizes(Icon icon, int size, Theme theme) {
        Cache cache = mixedCache.getCache(icon, theme, size);
        ImageIcon imageIcon = cache.getImageIcon();
        
        log.info("Checking SVG IconCache entry for {}: Expected: '{}', Actual: '{}x{}'",
                 icon,
                 cache.getPaddedHeight(), imageIcon.getIconWidth(), imageIcon.getIconHeight());

        Assert.assertEquals(imageIcon.getIconHeight(), cache.getPaddedHeight());
    }

    @DataProvider
    public Object[][] iconSize() {
        return Arrays.stream(Icon.values())
                .flatMap(icon -> Arrays.stream(icon.getType().getHeights())
                        .mapToObj(size -> new Object[]{icon, size}))
                .toArray(Object[][]::new);
    }

    @DataProvider
    public Object[][] iconTheme() {
        return Arrays.stream(Icon.values())
                .flatMap(icon -> Arrays.stream(Theme.values())
                        .map(theme -> new Object[]{icon, theme}))
                .toArray(Object[][]::new);
    }

    @Test(dataProvider = "iconTheme", priority = 2)
    public void testExtractSvg(Icon icon, Theme theme) throws IOException {
        Cache cache = svgCache.getCache(icon, theme);
        log.info("{} ({}): {}", icon, theme, cache.getBaseLocation());

        Path svg = svgCache.extract(icon, theme);
        Assert.assertTrue(svg.toFile().exists());

        if(icon.isMaskIcon()) {
            // Look for "#000000" | "#ffffff"
            String svgContent = FileUtilities.readLocalFile(svg);
            Assert.assertTrue(svgContent.contains(theme.isDark()? "#ffffff":"#000000"), "Cannot find fill color in SVG: " + svgContent);
        }
        log.info("Extracted SVG {}", svg);
    }

    @Test(priority = 3)
    public void testExtractCache() throws IOException {
        // Ensure path doesn't change
        Path path1 = svgCache.extract(TRAY_READY_COLOR, Theme.DARK);
        Path path2 = svgCache.extract(TRAY_READY_COLOR, Theme.DARK);
        Assert.assertEquals(path1, path2);
    }

    @DataProvider
    public Object[][] nameClashProvider() {
        return new Object[][]{
                { TRAY_READY_COLOR, Theme.DARK, },
                { TRAY_LOADING_COLOR, Theme.LIGHT }
        };
    }

    /**
     * Ensure that extracting a PNG still increments the extracted count
     */
    @Test(dataProvider = "nameClashProvider", priority = 4)
    public void testNameClash(Icon icon, Theme theme) throws IOException {
        Cache cache = svgCache.getCache(icon, theme);
        Path svg = cache.extract(Format.SVG);
        log.info("{} ({}): {}", icon, theme, svg);
        Assert.assertTrue(svg.toFile().exists());

        Path png = cache.extract(Format.PNG); // PNG from the svgCache is deliberate.
        log.info("{} ({}): {}", icon, theme, png);
        Assert.assertTrue(png.toFile().exists());

        Assert.assertNotEquals(svg, png);
    }

    @Test(dataProvider = "iconSize")
    public void testColorsDiffer(Icon icon, int size) {
        if(!icon.isMaskIcon()) {
            throw new SkipException("Skipping non-mask icon: " + icon);
        }
        Cache dark = svgCache.getCache(icon, Theme.DARK, size);
        Cache light = svgCache.getCache(icon, Theme.LIGHT, size);
        // Check BufferedImage
        Assert.assertFalse(compareImages(dark.getBufferedImage(), light.getBufferedImage()));
        // Check ImageIcon
        Assert.assertFalse(compareImages((BufferedImage)dark.getImageIcon().getImage(), (BufferedImage)light.getImageIcon().getImage()));
    }

    @Test(dataProvider = "iconSizeTheme", priority = 5)
    public void testMixedAssetSizes(Icon icon, int size, Theme theme) {
        Cache cache = mixedCache.getCache(icon, theme, size);
        ImageIcon imageIcon = cache.getImageIcon();
        
        log.info("Checking mixed IconCache entry for {}: Expected: '{}', Actual: '{}x{}'",
                 icon,
                 cache.getPaddedHeight(), imageIcon.getIconWidth(), imageIcon.getIconHeight());

        Assert.assertEquals(imageIcon.getIconHeight(), cache.getPaddedHeight());
    }

    @Test(dataProvider = "iconTheme", priority = 6)
    public void testImagesDiffer(Icon icon, Theme theme) {
        Cache svg = svgCache.getCache(icon, theme);
        Cache png = mixedCache.getCache(icon, theme);

        // Compare svg to png
        if(svg.getFormat() == Format.SVG && png.getFormat() == Format.PNG) {
            BufferedImage svgImage = svgCache.getImage(icon);
            BufferedImage pngImage = mixedCache.getImage(icon);

            // Ensure we actually loaded two different images
            Assert.assertFalse(compareImages(svgImage, pngImage));
        } else {
            throw new SkipException("Resources are identical formats, skipping");
        }
    }

    @Test(dataProvider = "iconTheme", priority = 6)
    public void testCustomSize(Icon icon, Theme theme) {
        Cache svg = svgCache.getCache(icon, theme, 77);
        Cache png = mixedCache.getCache(icon, theme, 77);

        // Show icons to screen for debugging purposes
        // debugCache(svg, png);
        
        Assert.assertEquals(svg.getBufferedImage().getHeight(), svg.getPaddedHeight());
        Assert.assertEquals(png.getBufferedImage().getHeight(), png.getPaddedHeight());
    }
    
    @Test(dataProvider = "iconSizeTheme", priority = 6)
    public void testAsymmetricSizes(Icon icon, int size, Theme theme) {
        // TODO: Add asymmetric PNG tests too
        Cache c = mixedAsymCache.getCache(icon, theme, size);

        // Show icon to screen for debugging purposes
        // debugCache(c);
        
        if(icon.getType().isSymmetrical()) {
            Assert.assertEquals(c.getBufferedImage().getHeight(), c.getBufferedImage().getWidth());
        } else {
            Assert.assertEquals(c.getBufferedImage().getHeight(), c.getPaddedHeight());
            Assert.assertNotEquals(c.getBufferedImage().getHeight(), c.getBufferedImage().getWidth());
        }
    }

    public static boolean compareImages(BufferedImage image1, BufferedImage image2) {
        if(image1 ==  null || image2 ==  null) {
            return image1 == image2;
        }

        if (image1.getWidth() != image2.getWidth() || image1.getHeight() != image2.getHeight()) {
            return false;
        }

        // compare every pixel
        for (int x = 0; x < image1.getWidth(); x++) {
            for (int y = 0; y < image1.getHeight(); y++) {
                if (image1.getRGB(x, y) != image2.getRGB(x, y)) {
                    return false;
                }
            }
        }

        return true;
    }

    /**
     * Displays the icon to the screen with debugging information
     */
    @SuppressWarnings({"ExtractMethodRecommender", "unused"})
    static void debugCache(Cache ... caches) {
        JPanel panel = new JPanel();
        for(Cache c : caches) {
            ImageIcon i = c.getImageIcon();
            JPanel top = new JPanel();
            top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));

            JLabel iconLabel = new JLabel(i);
            iconLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
            iconLabel.setBackground(Color.GREEN);
            iconLabel.setOpaque(true);
            iconLabel.setBorder(BorderFactory.createLineBorder(Color.RED));

            JLabel textLabel = new JLabel();
            textLabel.setBorder(new BevelBorder(BevelBorder.LOWERED));
            textLabel.setFont(textLabel.getFont().deriveFont(12.0f));
            textLabel.setText(String.format("""
                <html>
                <strong>Registered</strong>: %s<br>
                <strong>Padded</strong>: %s<br>
                <strong>Actual</strong>: %sx%s<br>
                </html>
                """,
                                            c.getHeight(), c.getPaddedHeight(), i.getIconWidth(), i.getIconHeight()));
            textLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

            top.add(iconLabel);
            top.add(Box.createVerticalStrut(4));
            top.add(textLabel);
            panel.add(top);
        }
        
        JOptionPane.showMessageDialog(null, panel, caches[0].getKey(), JOptionPane.PLAIN_MESSAGE);
    }
}
