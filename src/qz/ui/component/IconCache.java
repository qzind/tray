/**
 * @author Tres Finocchiaro
 *
 * Copyright (C) 2016 Tres Finocchiaro, QZ Industries, LLC
 *
 * LGPL 2.1 This is free software.  This software and source code are released under
 * the "LGPL 2.1 License".  A copy of this license should be distributed with
 * this software. http://www.gnu.org/licenses/lgpl-2.1.html
 */

package qz.ui.component;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import qz.common.Sluggable;
import qz.ui.component.iconcache.*;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;

import static qz.ui.component.iconcache.Type.*;
import static qz.ui.component.iconcache.Saturation.*;

public class IconCache {
    private static final Logger log = LogManager.getLogger(IconCache.class);
    
    private static IconCache instance;
    private final Path resourcesPath;

    /**
     * Enum for building and tracking icon keys for PNG (pre-rasterized) or SVG (runtime rasterized) images
     */
    public enum Icon implements Sluggable {
        // System tray (preferred)
        TRAY_READY(SYSTEM_TRAY, MASK,"tray-ready", "qz-mask"),
        TRAY_LOADING(SYSTEM_TRAY, MASK,"tray-loading"),

        // System tray color (legacy)
        TRAY_READY_COLOR(SYSTEM_TRAY, "tray-ready-color", "qz-default"),
        TRAY_LOADING_COLOR(SYSTEM_TRAY, "tray-loading-color", "qz-danger"),

        // Task bar
        TASK_BAR_ICON(TASK_BAR, "tray-ready-color", "qz-default"),

        // Menus, buttons, fields
        ABOUT_ICON(MENU,"about"),
        COPY_ICON(MENU,"copy"),
        DESKTOP_ICON(MENU,"desktop"),
        EXIT_ICON(MENU,"exit"),
        FOLDER_ICON(MENU,"folder"),
        LOG_ICON(MENU,"log"),
        RELOAD_ICON(MENU,"reload"),
        SAVED_ICON(MENU,"saved"),
        SETTINGS_ICON(MENU,"settings"),

        ALLOW_ICON(MENU,"allow"),
        BLOCK_ICON(MENU,"block"),
        CANCEL_ICON(MENU,"cancel"),

        DELETE_ICON(MENU,"delete"),
        FIELD_ICON(MENU,"field"),

        // Dialogs
        TRUST_VERIFIED_ICON(DIALOG, "trust-verified"),
        TRUST_SPONSORED_ICON(DIALOG,"trust-sponsored"),
        TRUST_ISSUE_ICON(DIALOG,"trust-issue"),
        TRUST_MISSING_ICON(DIALOG,"trust-missing"),
        QUESTION_ICON(DIALOG,"question"),

        // Banner logo
        LOGO_ICON(LOGO, "logo", "qz-logo");

        private final Type type;
        private final Saturation saturation;
        private final String slug;
        private final String[] names;

        Icon(Type type, Saturation saturation, String ... names) {
            this.type = type;
            this.saturation = saturation;
            this.names = names;
            this.slug = Sluggable.slugOf(this).replace("_icon", ""); // TODO: Remove "_ICON" suffix
        }

        Icon(Type type, String ... names) {
            this(type, Saturation.COLOR, names);
        }

        @Override
        public String toString() { return name(); }

        @Override
        public String slug() {
            return slug;
        }

        @SuppressWarnings("SwitchStatementWithTooFewBranches")
        public Icon getEquivalent(Saturation sat) {
            return switch(sat) {
                case MASK -> switch(this) {
                    case TRAY_READY_COLOR -> TRAY_READY;
                    case TRAY_LOADING_COLOR -> TRAY_LOADING;
                    default -> this;
                };
                default -> switch(this) {
                    case TRAY_READY -> TRAY_READY_COLOR;
                    case TRAY_LOADING -> TRAY_LOADING_COLOR;
                    default -> this;
                };
            };
        }

        public boolean isMaskIcon() {
            return saturation == Saturation.MASK;
        }

        public Type getType() {
            return type;
        }

        public String[] getNames() {
            return names;
        }
    }

    public final HashMap<String, Cache> cacheMap;

    /**
     * Builds a cache of Image and ImageIcon resources by iterating through all IconCache.Icon types
     */
    IconCache(Path resourcesPath) {
        this.resourcesPath = resourcesPath;
        this.cacheMap = initMap();
        this
                .addMissingLoadingIcons()
                .addMissingThemeIcons()
                .setMaskColor()
                .padIcons();
    }

    private IconCache setMaskColor() {
        // Ensure default mask/template icons are 100% black/white respectively
        cacheMap.entrySet().stream()
                .filter(e -> e.getValue().getIcon().isMaskIcon())
                .forEach(e -> e.getValue().setMaskColor());
        return this;
    }

    public IconCache() {
        this(Paths.get("resources"));
    }

    HashMap<String, Cache> initMap() {
        HashMap<String, Cache> images = new LinkedHashMap<>();
        for(Icon i : Icon.values()) {
            int[] heights = i.getType().getHeights();
            for(int index = 0; index < heights.length; index++) {
                int height = heights[index];
                for(Theme theme : Theme.values()) {
                    Cache cache = new Cache(i, theme, height);
                    String key = cache.getKey();
                    // Handle any newly added heights (e.g. SYSTEM_TRAY > 48px) 
                    if (!cache.load(resourcesPath) && index > 0) {
                        Cache prev = images.get(Cache.getKey(i, theme, heights[index - 1]));
                        if (prev != null && !prev.missing()) {
                            cache.setImages(prev, height);
                        }
                    }
                    images.put(key, cache);
                }
            }
        }
        return images;
    }

    IconCache addMissingLoadingIcons() {
        // mask icons appear "loading" at 50% transparency
        cacheMap.entrySet().stream()
                .filter(e -> e.getValue().missing())
                .filter(e -> e.getValue().getTheme() == Theme.LIGHT)
                .filter(e -> e.getValue().getIcon() == Icon.TRAY_LOADING)
                .forEach(e -> e.getValue().fadeImage(
                        cacheMap.get(e.getValue().swapedKey(Icon.TRAY_READY)), 0.5f)
                );
        return this;
    }

    IconCache addMissingThemeIcons() {
        cacheMap.entrySet().stream()
                .filter(e -> e.getValue().missing())
                .filter(e -> e.getValue().getTheme() == Theme.DARK)
                .forEach(e -> e.getValue().setImages(
                        cacheMap.get(e.getValue().themedKey(Theme.LIGHT))
                ));
        return this;
    }

    /**
     * Apply any os-specific padding.
     */
    @SuppressWarnings("UnusedReturnValue")
    IconCache padIcons() {
        cacheMap.forEach((_, value) -> value.padImage());
        return this;
    }

    /**
     * Return an upscaled copy if the cache entry at the given height is missing
     */
    @SuppressWarnings("StatementWithEmptyBody")
    public synchronized Cache addCacheMiss(Icon icon, Theme theme, int desired) {
        Cache good = getCache(icon, theme, icon.getType().getMaxHeight());
        Cache missing = new Cache(icon, theme, desired);
        if(good.getFormat() == Format.SVG && missing.load(resourcesPath)) {
            // loads from SVG for best quality
        } else {
            // clone raster at scale
            // use padded height since desired value wouldn't know this and the padding was already added to the source image
            missing.setImages(good, missing.getPaddedHeight()); 
        }
        cacheMap.put(missing.getKey(), missing);
        
        this.
                addMissingLoadingIcons().
                addMissingThemeIcons().
                padIcons().
                setMaskColor();
        
        return missing;
    }

    /**
     * Returns the ImageIcon from cache
     *
     * @param i an IconCache.Icon
     * @param isDark Whether to return the dark themed version of this resource
     * @return the ImageIcon in the cache
     */
    public ImageIcon getIcon(Icon i, boolean isDark) {
        return getCache(i, Theme.parse(isDark)).getImageIcon();
    }

    public ImageIcon getIcon(Icon i) {
        return getIcon(i, false);
    }

    public ImageIcon getIcon(Icon i, Dimension size) {
        return getIcon(i, Theme.LIGHT, (int)size.getHeight());
    }

    ImageIcon getIcon(Icon i, Theme theme, int height) {
        return getCache(i, theme, height).getImageIcon();
    }

    /**
     * Returns the Image from cache
     *
     * @param i an IconCache.Icon
     * @param isDark Whether to return the dark themed version of this resource
     * @return the Image in the cache
     */
    public BufferedImage getImage(Icon i, boolean isDark) {
        return getCache(i, Theme.parse(isDark)).getBufferedImage();
    }

    public BufferedImage getImage(Icon i) {
        return getImage(i, false);
    }
    
    public BufferedImage getMaxImage(Icon i) {
        return getCache(i, Theme.LIGHT, i.getType().getMaxHeight()).getBufferedImage();
    }

    public BufferedImage getImage(Icon i, Dimension size, boolean isDark) {
        return getCache(i, Theme.parse(isDark), (int)size.getHeight()).getBufferedImage();
    }

    BufferedImage getImage(Icon i, Theme theme, int height) {
        return getCache(i, theme, height).getBufferedImage();
    }

    List<BufferedImage> getImages(Icon i, Theme theme) {
        return Arrays.stream(i.getType().getHeights())
                .mapToObj(height -> getCache(i, theme, height).getBufferedImage())
                .collect(Collectors.toList());
    }

    public List<BufferedImage> getImages(Icon i) {
        return getImages(i, false);
    }

    public List<BufferedImage> getImages(Icon i, boolean isDark) {
        return getImages(i, Theme.parse(isDark));
    }

    public Path extract(Format format, Icon i, int size) throws IOException {
        return getCache(i, Theme.DARK, size).extract(format);
    }

    public Path extract(Format format, Icon i, Theme theme, int size) throws IOException {
        return getCache(i, theme, size).extract(format);
    }

    public Path extract(Format format, Icon i, Theme theme) throws IOException {
        return getCache(i, theme, i.getType().getHeights()[0]).extract(format);
    }

    public Path extract(Format format, Icon i) throws IOException {
        return getCache(i, Theme.LIGHT).extract(format);
    }

    public Path extract(Icon i, Theme theme) throws IOException {
        return getCache(i, theme, i.getType().getHeights()[0]).extract();
    }

    public Cache getCache(Icon i, Theme theme, int height) {
        Cache entry = cacheMap.get(Cache.getKey(i, theme, height));
        synchronized(cacheMap) {
            if(entry == null) {
                entry = addCacheMiss(i, theme, height);
                log.warn("Icon definition missing for '{}', we'll created a scaled copy instead", entry.getKey());
            }
        }
        return entry;
    }

    public Cache getCache(Icon i, Theme theme) {
        return getCache(i, theme, i.getType().getHeights()[0]);
    }

    public synchronized static IconCache getInstance() {
        if(instance == null) {
            instance = new IconCache();
        }
        return instance;
    }
}
