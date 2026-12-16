package qz.printer.action;

import javafx.print.PaperSource;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codehaus.jettison.json.JSONObject;
import qz.printer.PrintOptions;
import qz.printer.PrintOutput;
import qz.printer.PrintServiceMatcher;
import qz.utils.PrintingUtilities;
import qz.utils.SystemUtilities;

import javax.print.PrintService;
import javax.print.ServiceUI;
import javax.print.attribute.HashPrintRequestAttributeSet;
import javax.print.attribute.PrintRequestAttributeSet;
import javax.print.attribute.Size2DSyntax;
import javax.print.attribute.standard.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.ColorModel;
import java.awt.image.IndexColorModel;
import java.awt.print.PageFormat;
import java.awt.print.Paper;
import java.awt.print.PrinterAbortException;
import java.awt.print.PrinterException;
import java.awt.print.PrinterJob;
import java.io.IOException;
import java.util.List;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public abstract class PrintPixel {

    private static final Logger log = LogManager.getLogger(PrintPixel.class);

    private static final List<Integer> MAC_BAD_IMAGE_TYPES = Arrays.asList(BufferedImage.TYPE_BYTE_BINARY, BufferedImage.TYPE_CUSTOM);

    /**
     * PrintRaw requires all <code>Format</code>s to support conversion to a buffered image
     */
    public abstract BufferedImage createBufferedImage(String data, JSONObject opt, PrintingUtilities.Flavor flavor, PrintOptions.Raw rawOpts, PrintOptions.Pixel pxlOpts) throws IOException;

    protected PrintRequestAttributeSet applyDefaultSettings(PrintOptions.Pixel pxlOpts, PageFormat page, Media[] supported) {
        PrintRequestAttributeSet attributes = new HashPrintRequestAttributeSet();

        //apply general attributes
        // If colortype is default, leave printColor blank. The system's printer settings will be used instead.
        if (pxlOpts.getColorType() != PrintOptions.ColorType.DEFAULT) {
            attributes.add(pxlOpts.getColorType().getAsChromaticity());
        }
        if(pxlOpts.getDuplex() != null) {
            attributes.add(pxlOpts.getDuplex());
        }
        if (pxlOpts.getOrientation() != null) {
            attributes.add(pxlOpts.getOrientation().getAsOrientRequested());
        }
        if (pxlOpts.getPrinterTray() != null && !pxlOpts.getPrinterTray().isEmpty()) {
            Media tray = findMediaTray(supported, pxlOpts.getPrinterTray());
            if (tray != null) {
                attributes.add(tray);
            }
        }

        //TODO - set paper thickness


        // Java prints using inches at 72dpi
        final float CONVERT = pxlOpts.getUnits().toInches() * 72f;

        log.trace("DPI: [{}x{}]\tCNV: {}", pxlOpts.getDensity(), pxlOpts.getCrossDensity(), CONVERT);
        if (pxlOpts.getDensity() > 0) {
            double cross = pxlOpts.getCrossDensity();
            if (cross == 0) { cross = pxlOpts.getDensity(); }

            attributes.add(new PrinterResolution((int)cross, (int)pxlOpts.getDensity(), pxlOpts.getUnits().getDPIUnits()));
        }

        //apply sizing and margins
        Paper paper = page.getPaper();

        float pageX = 0f;
        float pageY = 0f;
        float pageW = (float)page.getWidth() / CONVERT;
        float pageH = (float)page.getHeight() / CONVERT;

        //page size
        if (pxlOpts.getSize() != null && pxlOpts.getSize().getWidth() > 0 && pxlOpts.getSize().getHeight() > 0) {
            pageW = (float)pxlOpts.getSize().getWidth();
            pageH = (float)pxlOpts.getSize().getHeight();

            paper.setSize(pageW * CONVERT, pageH * CONVERT);
        }

        //margins
        if (pxlOpts.getMargins() != null) {
            pageX += pxlOpts.getMargins().left();
            pageY += pxlOpts.getMargins().top();
            pageW -= (pxlOpts.getMargins().right() + pxlOpts.getMargins().left());
            pageH -= (pxlOpts.getMargins().bottom() + pxlOpts.getMargins().top());
        }

        log.trace("Drawable area: {},{}:{},{}", pageX, pageY, pageW, pageH);
        if (pageW > 0 && pageH > 0) {
            attributes.add(new MediaPrintableArea(pageX, pageY, pageW, pageH, pxlOpts.getUnits().getMediaSizeUnits()));
            paper.setImageableArea(pageX * CONVERT, pageY * CONVERT, pageW * CONVERT, pageH * CONVERT);
            page.setPaper(paper);
        } else {
            log.warn("Could not apply custom size, using printer default");
            attributes.add(new MediaPrintableArea(0, 0, (float)page.getWidth() / 72f, (float)page.getHeight() / 72f, PrintOptions.Unit.INCH.getMediaSizeUnits()));
        }

        log.trace("{}", Arrays.toString(attributes.toArray()));

        return attributes;
    }


    protected void printCopies(PrintOutput output, PrintOptions.Pixel pxlOpts, PrinterJob job, PrintRequestAttributeSet attributes) throws PrinterException {
        log.info("Starting printing ({} copies)", pxlOpts.getCopies());

        PrinterResolution rUsing = (PrinterResolution)attributes.get(PrinterResolution.class);
        if (rUsing != null) {
            List<PrinterResolution> rSupport = output.getNativePrinter().getResolutions();
            if (!rSupport.isEmpty()) {
                if (!rSupport.contains(rUsing)) {
                    log.warn("Not using a supported DPI for printing");
                    log.debug("Available DPI: {}", ArrayUtils.toString(rSupport));
                }
            } else {
                log.warn("Supported printer densities not found");
            }
        }

        CopiesSupported cSupport = (CopiesSupported)output.getPrintService()
                .getSupportedAttributeValues(Copies.class, output.getPrintService().getSupportedDocFlavors()[0], attributes);

        if (cSupport != null && cSupport.contains(pxlOpts.getCopies())) {
            attributes.add(new Copies(pxlOpts.getCopies()));
            job.print(attributes);
        } else {
            for(int i = 0; i < pxlOpts.getCopies(); i++) {
                job.print(attributes);
            }
        }
    }
    
    /**
     * Conditionally raises the OS print dialog
     */
    protected boolean showPrintDialog(PrintOptions.Pixel pxlOpts, Object printerJob, PrintOutput output, PrintRequestAttributeSet attributes) throws PrinterException {
        if (pxlOpts.getShowDialog() == null) {
            return false;
        }
        
        if(attributes != null) {
            attributes.add(new Copies(pxlOpts.getCopies()));
            // Margins cause oddities with the print dialog
            attributes.remove(MediaPrintableArea.class);
            attributes.add(pxlOpts.getShowDialog());
            PrintOptions.Size size = pxlOpts.getSize();
            if(size != null && !size.isInherited()) {
                // try to select the size if it's well-known
                MediaSizeName media = MediaSize.findMedia((float)size.getWidth(), (float)size.getHeight(), pxlOpts.getUnits().getMediaSizeUnits());
                if (media != null) {
                    attributes.add(media);
                }
            }
            if(!(attributes.get(Media.class) instanceof MediaSizeName)) {
                // try to match the system default size
                PrinterJob job = PrinterJob.getPrinterJob();
                job.setPrintService(output.getPrintService());
                PageFormat pf = job.defaultPage();
                MediaSizeName matchedSize = MediaSize.findMedia((float)(pf.getWidth() / 72.0), (float)(pf.getHeight() / 72.0), Size2DSyntax.INCH);
                if (matchedSize != null) {
                    attributes.add(matchedSize);
                }
            }
        }
        
        boolean result = switch(printerJob) {
            case PrinterJob awt -> {
                if(SystemUtilities.isMac()) {
                    // FIXME: #1593: macOS will select the wrong printer if PrintJob.printDialog() is used
                    yield manualPrintDialog(pxlOpts, awt, output, attributes); // We sync the attributes and PrintService in the helper
                } else if(awt.printDialog(attributes)) {
                    pxlOpts.sync(attributes);
                    output.setPrintService(awt.getPrintService());
                    yield true;
                }
                yield false;
            }
            case javafx.print.PrinterJob jfx -> {
                jfx.getJobSettings().setPageLayout(PrintHTML.getPageLayout(jfx, pxlOpts));
                DialogTypeSelection desired = pxlOpts.getShowDialog();
                if(SystemUtilities.isMac()) {
                    // FIXME: macOS will select the wrong printer if DialogTypeSelection.NATIVE is used
                    desired = DialogTypeSelection.COMMON;
                }
                PrintHTML.getAttributes(jfx).add(desired); // FIXME: Replace when JDK-8400246 is resolved
                if(jfx.showPrintDialog(null)) {
                    pxlOpts.sync(jfx.getJobSettings());
                    output.setPrintService(jfx.getPrinter());
                    yield true;
                }
                yield false;
            }
            default -> {
                log.error("Cannot raise print dialog from {}", pxlOpts.getClass().getName());
                yield false;
            }
        };
        if(!result) {
            throw new PrinterAbortException();
        }
        return true;
    }

    /**
     * Stop-gap for broken macOS print dialog behavior
     */
    public boolean manualPrintDialog(PrintOptions.Pixel pxlOpts, PrinterJob job, PrintOutput output, PrintRequestAttributeSet attributes) throws PrinterException {
        PrintService[] printServices = PrintServiceMatcher.getNativePrinterList(true)
                .values()
                .stream()
                .map(nativePrinter -> nativePrinter.getPrintService().value())
                .toArray(PrintService[]::new);

        // Positioning is hard due to lack of window dimensions, sorry ;(
        PrintService selected = ServiceUI.printDialog(null, 100, 100, printServices, output.getPrintService(), null, attributes);
        if (selected == null) {
            return false;
        }
        pxlOpts.sync(attributes);
        job.setPrintService(selected);
        output.setPrintService(selected);
        return true;
    }

    /**
     * FIXME:  Temporary fix for OS X 10.10 hard crash.
     * See https://github.com/qzind/qz-print/issues/75
     */
    protected BufferedImage fixColorModel(BufferedImage imgToPrint) {
        if (SystemUtilities.isMac()) {
            if (MAC_BAD_IMAGE_TYPES.contains(imgToPrint.getType())) {
                BufferedImage sanitizedImage;
                ColorModel cm = imgToPrint.getColorModel();

                if (cm instanceof IndexColorModel) {
                    log.info("Image converted to 256 colors for OSX 10.10 Workaround");
                    sanitizedImage = new BufferedImage(imgToPrint.getWidth(), imgToPrint.getHeight(), BufferedImage.TYPE_BYTE_INDEXED, (IndexColorModel)cm);
                } else {
                    log.info("Image converted to ARGB for OSX 10.10 Workaround");
                    sanitizedImage = new BufferedImage(imgToPrint.getWidth(), imgToPrint.getHeight(), BufferedImage.TYPE_INT_ARGB);
                }

                sanitizedImage.createGraphics().drawImage(imgToPrint, 0, 0, null);
                imgToPrint = sanitizedImage;
            }
        }

        return imgToPrint;
    }

    protected static Map<RenderingHints.Key,Object> buildRenderingHints(Object dithering, Object interpolation) {
        Map<RenderingHints.Key,Object> rhMap = new HashMap<>();
        rhMap.put(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY);
        rhMap.put(RenderingHints.KEY_DITHERING, dithering);
        rhMap.put(RenderingHints.KEY_INTERPOLATION, interpolation);
        rhMap.put(RenderingHints.KEY_COLOR_RENDERING, RenderingHints.VALUE_COLOR_RENDER_QUALITY);
        rhMap.put(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        rhMap.put(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        if (RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR.equals(interpolation)) {
            rhMap.put(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
            rhMap.put(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        } else {
            rhMap.put(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            rhMap.put(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        }


        return rhMap;
    }

    protected Media findMediaTray(Media[] supportedMedia, String traySelection) {
        HashMap<String,Media> mediaTrays = new HashMap<>();
        for(Media m : supportedMedia) {
            if (m instanceof MediaTray) {
                mediaTrays.put(m.toString(), m);
            }
        }

        String tray = findTray(mediaTrays.keySet(), traySelection);
        return mediaTrays.get(tray);
    }

    protected PaperSource findFXTray(Set<PaperSource> paperSources, String traySelection) {
        Map<String,PaperSource> fxTrays = paperSources.stream().collect(Collectors.toMap(PaperSource::getName, Function.identity()));

        String tray = findTray(fxTrays.keySet(), traySelection);
        return fxTrays.get(tray);
    }

    private String findTray(Set<String> trayOptions, String traySelection) {
        Pattern exactPattern = Pattern.compile("\\b" + Pattern.quote(traySelection) + "\\b", Pattern.CASE_INSENSITIVE);
        Pattern fuzzyPattern = Pattern.compile("\\b.*?[" + Pattern.quote(traySelection) + "]+.*?\\b", Pattern.CASE_INSENSITIVE);
        String bestFit = null;
        Integer fuzzyFitDelta = null;

        for(String option : trayOptions) {
            Matcher exactly = exactPattern.matcher(option.trim());
            Matcher fuzzily = fuzzyPattern.matcher(option.trim());

            if (exactly.find()) {
                bestFit = option;
                break;
            }

            while(fuzzily.find()) {
                //look for as close to exact match as possible
                int delta = Math.abs(fuzzily.group().length() - traySelection.length());
                if (fuzzyFitDelta == null || delta < fuzzyFitDelta) {
                    fuzzyFitDelta = delta;
                    bestFit = option;
                }
            }
        }

        return bestFit;
    }

}
