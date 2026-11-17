package qz;


import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.appender.RollingFileAppender;
import org.apache.logging.log4j.core.appender.rolling.DefaultRolloverStrategy;
import org.apache.logging.log4j.core.appender.rolling.SizeBasedTriggeringPolicy;
import org.apache.logging.log4j.core.filter.ThresholdFilter;
import org.apache.logging.log4j.core.layout.PatternLayout;
import qz.build.provision.params.Os;
import qz.build.provision.params.Phase;
import qz.common.Constants;
import qz.common.PropertyHelper;
import qz.i18n.I18n;
import qz.installer.Installer;
import qz.installer.certificate.CertificateManager;
import qz.installer.certificate.ExpiryTask;
import qz.installer.certificate.KeyPairWrapper;
import qz.installer.certificate.NativeCertificateInstaller;
import qz.installer.provision.ProvisionInstaller;
import qz.utils.*;
import qz.utils.linux.LinuxUtilities;
import qz.ws.PrintSocketServer;
import qz.ws.SingleInstanceChecker;
import qz.ws.substitutions.Substitutions;

import java.awt.*;
import java.io.File;
import java.security.cert.X509Certificate;
import java.util.Properties;

public class App {
    private static final Logger log = LogManager.getLogger(App.class);
    private static Properties trayProperties = null;

    private static PropertyHelper userPrefs = null;
    private static boolean headless = false;

    public static void main(String ... args) {
        ArgParser parser = new ArgParser(args);
        LibUtilities.getInstance().bind();
        if(parser.intercept()) {
            FileUtilities.cleanup();
            System.exit(parser.getExitCode());
        }
        SingleInstanceChecker.stealWebsocket = parser.hasFlag(ArgValue.STEAL);
        setupFileLogging();
        setEnvironment();
        log.info(Constants.ABOUT_TITLE + " version: {}", Constants.VERSION);
        log.info(Constants.ABOUT_TITLE + " vendor: {}", Constants.ABOUT_COMPANY);
        log.info("Java version: {}", Constants.JAVA_VERSION.toString());
        log.info("Java vendor: {}", Constants.JAVA_VENDOR);
        Substitutions.setEnabled(PrefsSearch.getBoolean(ArgValue.SECURITY_SUBSTITUTIONS_ENABLE));
        Substitutions.setStrict(PrefsSearch.getBoolean(ArgValue.SECURITY_SUBSTITUTIONS_STRICT));

        CertificateManager certManager = null;
        try {
            // Gets and sets the SSL info, properties file
            certManager = Installer.getInstance().certGen(false);
            trayProperties = certManager.getProperties();
            // Reoccurring (e.g. hourly) cert expiration check
            new ExpiryTask(certManager).schedule();
        } catch(Exception e) {
            log.error("Something went critically wrong loading HTTPS", e);
        }
        Installer.getInstance().addUserSettings();

        // Init user preferences
        userPrefs = new PropertyHelper(FileUtilities.USER_DIR + File.separator + Constants.PREFS_FILE + ".properties");
        userPrefs.remove(ArgValue.SECURITY_FILE_STRICT.getMatch()); // per https://github.com/qzind/tray/issues/1337

        // Must precede any UI class loading, as the strings it feeds are static finals
        I18n.setLocale(PrefsSearch.getString(ArgValue.TRAY_LOCALE, userPrefs, trayProperties));

        // Headless if turned on by user or unsupported by environment
        headless = parser.isHeadless() ||
                PrefsSearch.getBoolean(ArgValue.HEADLESS, userPrefs, trayProperties) ||
                GraphicsEnvironment.isHeadless();

        // Load overridable preferences set in qz-tray.properties file
        NetworkUtilities.setPreferences(trayProperties);
        SingleInstanceChecker.setPreferences(trayProperties);

        // Linux needs the cert installed in user-space on every launch for Chrome SSL to work
        if(!SystemUtilities.isWindows() && !SystemUtilities.isMac()) {
            X509Certificate caCert = certManager.getKeyPair(KeyPairWrapper.Type.CA).getCert();
            // Only install if a CA cert exists (e.g. one we generated)
            if(caCert != null) {
                NativeCertificateInstaller.getInstance(Installer.PrivilegeLevel.USER).install(certManager.getKeyPair(KeyPairWrapper.Type.CA).getCert());
            }
        }

        // Invoke any provisioning steps that are phase=startup
        try {
            ProvisionInstaller provisionInstaller = new ProvisionInstaller(SystemUtilities.getJarParentPath().resolve(Constants.PROVISION_DIR));
            provisionInstaller.invoke(Phase.STARTUP);
        } catch(Exception e) {
            log.warn("An error occurred provisioning \"phase\": \"startup\" entries", e);
        }

        try {
            log.info("Starting {} {}", Constants.ABOUT_TITLE, Constants.VERSION);
            // Start the WebSocket
            PrintSocketServer.runServer(certManager);
        }
        catch(Exception e) {
            log.error("Could not start tray manager", e);
        }
        FileUtilities.cleanup();
        log.warn("The web socket server is no longer running");
    }

    public static Properties getTrayProperties() {
        return trayProperties;
    }

    private static void setupFileLogging() {
        //disable jetty logging
        System.setProperty("org.eclipse.jetty.util.log.class", "org.eclipse.jetty.util.log.StdErrLog");
        System.setProperty("org.eclipse.jetty.LEVEL", "OFF");

        if(PrefsSearch.getBoolean(ArgValue.LOG_DISABLE)) {
            return;
        }

        int logSize = PrefsSearch.getInt(ArgValue.LOG_SIZE);
        int logRotate = PrefsSearch.getInt(ArgValue.LOG_ROTATE);
        Installer.getInstance().cleanupLegacyLogs(Math.max(logRotate, 5));
        RollingFileAppender fileAppender = RollingFileAppender.newBuilder()
                .setName("log-file")
                .withAppend(true)
                .setLayout(PatternLayout.newBuilder().withPattern("%d{ISO8601} [%p] %m%n").build())
                .setFilter(ThresholdFilter.createFilter(Level.DEBUG, Filter.Result.ACCEPT, Filter.Result.DENY))
                .withFileName(FileUtilities.USER_DIR + File.separator + Constants.LOG_FILE + ".log")
                .withFilePattern(FileUtilities.USER_DIR + File.separator + Constants.LOG_FILE + ".%i.log")
                .withStrategy(DefaultRolloverStrategy.newBuilder()
                                      .withMax(String.valueOf(logRotate))
                                      .withFileIndex("min")
                                      .build())
                .withPolicy(SizeBasedTriggeringPolicy.createPolicy(String.valueOf(logSize)))
                .withImmediateFlush(true)
                .build();
        fileAppender.start();

        LoggerUtilities.getRootLogger().addAppender(fileAppender);
    }

    public static PropertyHelper getUserPrefs() {
        return userPrefs;
    }

    public static boolean isHeadless() {
        return headless;
    }

    /**
     * Sets headless to false as a reactive measure (such as the System Tray failing to attach).
     * This is marked as @Deprecated because this should be controlled entire in App.java
     * Furthermore, there are better fallback techniques to handle this behavior (see #1044) for
     * when the System Tray is unavailable.
     */
    @Deprecated
    public static void setHeadless(boolean headless) {
        App.headless = headless;
    }

    /**
     * Properties to set before the app is started
     */
    public static void setEnvironment() {
        if(!headless) {
            switch(SystemUtilities.getOs()) {
                case WINDOWS, MAC -> {}
                default -> LinuxUtilities.setJavaScaleFactor();
            }
        }
    }
}
