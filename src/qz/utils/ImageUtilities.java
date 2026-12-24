package qz.utils;

import com.github.weisj.jsvg.SVGDocument;
import com.github.weisj.jsvg.parser.SVGLoader;
import com.github.weisj.jsvg.view.FloatSize;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import qz.ui.ThemeUtilities;
import qz.ui.component.IconCache;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.Buffer;

public class ImageUtilities {
    private static final Logger log = LogManager.getLogger(ImageUtilities.class);

    // TODO: Change this to IconCache.class after refactor
    private static final Class<?> RELATIVE_CLASS = ThemeUtilities.class;

    /**
     * Center an image with the specified padding
     */
    public static BufferedImage addPadding(BufferedImage image, float amount) {
        if(image == null) {
            return null;
        }
        int w = image.getWidth();
        int h = image.getHeight();
        int wPad = (int)(amount * w);
        int hPad = (int)(amount * h);

        BufferedImage padded = new BufferedImage(w + wPad, h + hPad, BufferedImage.TYPE_INT_ARGB);
        Graphics g = padded.getGraphics();

        g.drawImage(image, wPad/2, hPad/2, null);
        g.dispose();

        return padded;
    }

    /**
     * For rebranded installs, calculates the "BRAND_COLOR" by inspecting the center of the specified <code>IconCache.Icon</code>.
     * For "QZ" brained installs, returns Constants.BRAND_COLOR
     * @return String value representing the brand color.
     */
    public static String getHtmlColorFromImage(BufferedImage image, String fallback) {
        if(image == null) {
            return fallback;
        }
        int pixel = image.getRGB(image.getWidth() / 2, image.getHeight() / 2);
        return String.format("#%06X", (0xFFFFFF & pixel));
    }

    /**
     * Returns a buffered image from the specified <code>path</code> relative
     * to ui directory
     *
     * @param path The file path of the image to load
     * @return The BufferedImage representing the data
     */
    static BufferedImage imageFromRasterResource(String path, Integer width, Integer height) {
        try(InputStream is = getResourceStream(path)) {
            if(is != null) {
                BufferedImage image = ImageIO.read(is);
                if(width != null && height != null) {
                    if(image.getWidth() != width || image.getHeight() != height) {
                        return ImageUtilities.scaledImage(image, width, height);
                    }
                }
                if(width == null && height != null) {
                    if(image.getHeight() != height) {
                        return ImageUtilities.scaledImage(image, height);
                    }
                }
                return image;
            }
        } catch(IOException e) {
            log.error("Cannot load {}", path, e);
        }
        return null;
    }
    
    public static BufferedImage scaledImage(BufferedImage source, int height) {
        int width = (int)(source.getWidth() * ((float)height / (float)source.getHeight()));
        return scaledImage(source, width, height);
    }
    
    public static BufferedImage scaledImage(BufferedImage source, int width, int height) {
        BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = scaled.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        
        g.drawImage(source, 0, 0, width, height, null);
        g.dispose();
        return scaled;
    }

    public static InputStream getResourceStream(String path) throws IOException {
        return RELATIVE_CLASS.getResourceAsStream(path);
    }

    public static URL getResource(String path) {
        return RELATIVE_CLASS.getResource(path);
    }

    public static BufferedImage imageFromResource(String path, Integer width, Integer height) {
        if(path.endsWith(".svg")) {
            return imageFromSvgResource(path, width, height);
        }
        return imageFromRasterResource(path, width, height);
    }

    /**
     * Returns a buffered image from the specified <code>path</code> relative to ui directory
     *
     * @param path The file path of the SVG to load
     * @param height The desired height to scale the SVG to, or the natural SVG size if <code>null</code>
     * @return The BufferedImage representing the data
     */
    static BufferedImage imageFromSvgResource(String path, Integer width, Integer height) {
        URL url = getResource(path);
        if(url == null) {
            return null;
        }
        SVGLoader loader = new SVGLoader();
        SVGDocument svgDocument = loader.load(url);
        if(svgDocument != null) {
            FloatSize svgSize = svgDocument.size();
            double w = svgSize.getWidth();
            double h = svgSize.getHeight();

            // scale proportionally
            if(height != null) {
                w = svgSize.getWidth() * (height / h);
                h = height;
            }
            
            // use specified width instead
            if(width != null) {
                w = width;
            }

            BufferedImage image = new BufferedImage((int)w, (int)h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = image.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

            g.scale(w / svgSize.getWidth(), h / svgSize.getHeight());
            svgDocument.render(null, g);
            g.dispose();
            return image;
        } else {
            log.warn("SVGDocument is null '{}'", path);
        }

        return null;
    }

    /**
     * Converts a BufferedImage into a browser-compatible base64 image
     * Useful for serializing
     */
    static String imageToBase64(BufferedImage image, String format) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ImageIO.write(image, format, bos);
            byte[] imageBytes = bos.toByteArray();
            bos.close();
            // Java's encoder won't add newlines
            return java.util.Base64.getEncoder().encodeToString(imageBytes);
        } catch(IOException e) {
            log.warn("Could not convert BufferedImage to base64", e);
            return "";
        }

    }

    public static String imageToBase64(IconCache.Icon icon, String format) {
        return imageToBase64(IconCache.getInstance().getImage(icon, false), format);
    }

    /**
     * Sets transparency of an image to the specified value
     */
    public static BufferedImage addTransparency(BufferedImage bi, float amount) {
        BufferedImage transparentImage = new BufferedImage(bi.getWidth(), bi.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2d = transparentImage.createGraphics();
        g2d.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, amount));
        g2d.drawImage(bi, 0, 0, null);
        g2d.dispose();

        return transparentImage;
    }

    /**
     * Reads the contents of the provided svg and returns the contents with transparency applied
     * to the node's root <code>style="opacity: ..."</code> attribute.
     */
    public static InputStream addSvgTransparency(InputStream is, float amount) throws IOException {
       return XmlUtilities.setSvgAttribute(is, "svg", "style", String.format("opacity: %s", amount));
    }

    /**
     * Reads the contents of the provided svg and returns the contents with transparency applied
     * to the node's root <code>fill="#..."</code> attribute.
     */
    public static InputStream addSvgFill(InputStream is, Color color) throws IOException {
        return XmlUtilities.setSvgAttribute(is, "svg", "style", String.format("fill: #%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue()));
    }

    public static BufferedImage toColor(BufferedImage bi, Color color) {
        int width = bi.getWidth();
        int height = bi.getHeight();

        int colorNoAlpha = color.getRGB() & 0x00FFFFFF;

        if (bi.getType() == BufferedImage.TYPE_INT_ARGB || bi.getType() == BufferedImage.TYPE_INT_ARGB_PRE) {
            //  Array ARGB-backed images
            int[] pixels = ((DataBufferInt) bi.getRaster().getDataBuffer()).getData();
            for (int i = 0; i < pixels.length; i++) {
                int alpha = pixels[i] & 0xFF000000;
                pixels[i] = alpha | colorNoAlpha;
            }
        } else {
            // Call setRGB() for all other image types
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int p = bi.getRGB(x, y);
                    int alpha = p & 0xFF000000;
                    bi.setRGB(x, y, alpha | colorNoAlpha);
                }
            }
        }
        return bi;
    }
}
