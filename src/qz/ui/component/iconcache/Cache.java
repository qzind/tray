package qz.ui.component.iconcache;

import qz.ui.component.IconCache;
import qz.utils.ImageUtilities;
import qz.utils.SystemUtilities;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;

import static qz.utils.ImageUtilities.*;

public class Cache {
    final IconCache.Icon icon;
    final Theme theme;
    final int height;

    String baseLoc;
    BufferedImage bufferedImage;
    ImageIcon imageIcon;
    Format format;
    boolean reliableForExtraction;
    Path extractedSvg;
    Path extractedPng;
    boolean padApplied = false;

    public Cache(IconCache.Icon icon, Theme theme, int height) {
        this.icon = icon;
        this.theme = theme;
        this.height = height;
        this.format = Format.UNKNOWN;
        this.reliableForExtraction = false;
    }

    public boolean load(Path resources) {
        for(String name : icon.getNames()) {
            for(Format format : Format.values()) {
                if(!format.validExtension()) {
                    continue;
                }
                String baseLoc = resources
                        .resolve(getBaseName(name, format))
                        .normalize()
                        .toString();

                if(SystemUtilities.isWindows()) {
                    // Guard Windows forward slashes breaking resource loading
                    baseLoc = baseLoc.replace('\\', '/');
                }
                
                Integer width = icon.getType().widthMatchesHeight() ? height : null;
                BufferedImage bufferedImage = ImageUtilities.imageFromResource(baseLoc, width, height);

                if (bufferedImage != null) {
                    this.reliableForExtraction = !(format == Format.SVG && icon.isMaskIcon());
                    this.baseLoc = baseLoc;
                    this.format = format;
                    setImages(bufferedImage);
                    return true;
                }
            }
        }
        return false;
    }
    
    public void setImages(Cache cache, int height) {
        Objects.requireNonNull(cache);
        this.baseLoc = cache.baseLoc;
        this.format = Objects.requireNonNull(cache.format);
        this.padApplied = cache.padApplied;
        setImages(ImageUtilities.scaledImage(Objects.requireNonNull(cache.bufferedImage), height));
    }

    void setImages(BufferedImage bufferedImage) {
        Objects.requireNonNull(bufferedImage);
        this.bufferedImage = ImageUtilities.addPadding(bufferedImage, 0); // clone
        this.imageIcon = new ImageIcon(this.bufferedImage);
    }

    public void setImages(Cache cache) {
        Objects.requireNonNull(cache);
        this.baseLoc = cache.baseLoc;
        this.bufferedImage = Objects.requireNonNull(cache.bufferedImage);
        this.imageIcon = Objects.requireNonNull(cache.imageIcon);
        this.format = Objects.requireNonNull(cache.format);
        this.padApplied = cache.padApplied;
    }

    /**
     * Sets the color of the mask/template image to maximum contrast with the given theme
     * The effect isn't noticeable on platforms that natively support template themes however
     * we do it everywhere for reproducibility.
     */
    public void setMaskColor() {
        setImages(ImageUtilities.toColor(bufferedImage, theme.getFill()));
    }

    public void fadeImage(Cache cache, float amount) {
        setImages(cache);
        setImages(addTransparency(bufferedImage, amount));
    }

    public void padImage() {
        if(!padApplied) {
            float padding = getIcon().getType().getPadding();
            if(padding > 0) {
                setImages(addPadding(bufferedImage, padding));
            }
            padApplied = true;
        }
    }

    /**
     * Get the expected filename
     */
    public String getBaseName(String name, Format format) {
        if (format == Format.SVG || height == icon.getType().getHeights()[0]) {
            // height is not part of filenames
            return String.format(theme == Theme.DARK? "%s-dark.%s":"%s.%s", name, format.slug());
        }
        // height is part of png filenames
        return String.format(theme == Theme.DARK? "%s-dark-%s.%s":"%s-%s.%s", name, height, format.slug());
    }

    /**
     * The original height without any padding
     */
    public int getHeight() { return height; }

    /**
     * The height with padding applied
     */
    public int getPaddedHeight() {
        float padding = icon.getType().getPadding();
        return padding > 0 ? (int)(height + (height * padding)) :height;
    }

    public Theme getTheme() {
        return theme;
    }

    public IconCache.Icon getIcon() {
        return icon;
    }

    public boolean missing() {
        return bufferedImage == null;
    }

    public ImageIcon getImageIcon() {
        return imageIcon;
    }

    public BufferedImage getBufferedImage() {
        return bufferedImage;
    }

    public String getBaseLocation() {
        return baseLoc;
    }

    public String getKey() {
        return getKey(icon, theme, height);
    }

    public String themedKey(Theme theme) {
        return getKey(icon, theme, height);
    }

    public String swapedKey(IconCache.Icon icon) {
        return getKey(icon, theme, height);
    }

    public static String getKey(IconCache.Icon icon, Theme theme, int height) {
        if(height < 1) {
            height = icon.getType().getHeights()[0];
        }
        return String.format("%s-%s-%s", icon.slug(), theme.slug(), height);
    }

    public boolean isReliableForExtraction() {
        return format != Format.SVG || reliableForExtraction;
    }

    public Format getFormat() {
        return format;
    }

    Path createExtractionFile(Format format) throws IOException {
        Path extractionFile = Files.createTempFile(getKey(), format.extension());
        extractionFile.toFile().deleteOnExit();
        return extractionFile;
    }

    public synchronized Path extract(Format format) throws IOException {
        return switch(format) {
            case SVG -> extractSvg();
            case PNG -> extractPng();
            default -> throw new UnsupportedOperationException("Unsupported file format " + format);
        };
    }

    public synchronized Path extract() throws IOException {
        return extract(format);
    }

    private Path extractSvg() throws IOException {
        if(extractedSvg != null) {
            return extractedSvg;
        }
        InputStream is = ImageUtilities.getResourceStream(getBaseLocation());
        if(!isReliableForExtraction()) {
            // Some SVGs may be altered after loading; try to mimic
            if (icon.isMaskIcon()) {
                is = ImageUtilities.addSvgFill(is, theme.getFill()); // fill based on theme
                if (icon == IconCache.Icon.TRAY_LOADING) {
                    is = ImageUtilities.addSvgTransparency(is, 0.5f); // use svg at 50% opacity
                }
            }
        }

        extractedSvg = createExtractionFile(Format.SVG);
        Files.copy(is, extractedSvg, StandardCopyOption.REPLACE_EXISTING);
        return extractedSvg;
    }

    private Path extractPng() throws IOException {
        if(extractedPng != null) {
            return extractedPng;
        }
        extractedPng = createExtractionFile(Format.PNG);
        if (ImageIO.write(bufferedImage, Format.PNG.slug(), extractedPng.toFile())) {
            return extractedPng;
        }
        throw new IOException("Unable to write png file: '" + extractedPng + "'");
    }
}