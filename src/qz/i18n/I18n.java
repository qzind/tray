package qz.i18n;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/**
 * Startup-time lookup of user interface strings, backed by <code>qz/i18n/messages*.properties</code>.
 *
 * The locale is resolved once via {@link #setLocale} rather than tracked live, because most of the
 * strings it feeds are <code>static final</code> fields that are evaluated when their class loads.
 * Changing the language therefore takes effect on the next launch.
 */
public class I18n {
    private static final Logger log = LogManager.getLogger(I18n.class);

    private static final String BUNDLE_NAME = "qz.i18n.messages";
    public static final Locale DEFAULT_LOCALE = Locale.ENGLISH;

    private static volatile Locale locale = DEFAULT_LOCALE;
    private static volatile ResourceBundle bundle = lookup(DEFAULT_LOCALE);

    private I18n() {}

    /**
     * @param languageTag BCP-47 tag such as "en" or "zh-CN"; blank, unrecognized or unbundled tags keep English
     */
    public static void setLocale(String languageTag) {
        if(languageTag == null || languageTag.isBlank()) {
            return;
        }
        Locale parsed = Locale.forLanguageTag(languageTag.trim());
        if(parsed.getLanguage().isEmpty()) {
            log.warn("Unrecognized language \"" + languageTag + "\", keeping " + locale);
            return;
        }
        ResourceBundle found = lookup(parsed);
        if(found == null) {
            return;
        }
        // A locale-specific bundle reports its own language; the base bundle reports none
        if(found.getLocale().getLanguage().isEmpty() && !parsed.getLanguage().equals(DEFAULT_LOCALE.getLanguage())) {
            log.warn("No " + parsed + " strings bundled, keeping " + DEFAULT_LOCALE);
            return;
        }
        locale = parsed;
        bundle = found;
    }

    public static Locale getLocale() {
        return locale;
    }

    /**
     * @return the translated string, or the key itself when this build has no entry for it
     */
    public static String get(String key) {
        ResourceBundle current = bundle;
        if(current == null) {
            return key;
        }
        try {
            return current.getString(key);
        } catch(MissingResourceException e) {
            log.warn("No string for key \"" + key + "\" in the " + locale + " bundle");
            return key;
        }
    }

    public static String format(String key, Object ... args) {
        return String.format(get(key), args);
    }

    /**
     * No-fallback lookup: without it Java injects the machine's default locale between the requested
     * language and the base bundle, so an explicit "en" could silently render another language.
     */
    private static ResourceBundle lookup(Locale requested) {
        try {
            return ResourceBundle.getBundle(BUNDLE_NAME, requested,
                                            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_DEFAULT));
        } catch(MissingResourceException e) {
            log.error("The " + BUNDLE_NAME + " bundle is missing from this build", e);
            return null;
        }
    }
}
