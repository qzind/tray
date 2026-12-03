package qz.installer.apps.locator;

import org.apache.commons.io.input.ReversedLinesFileReader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import qz.installer.apps.AppVersionParser;
import qz.utils.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class LinuxAppLocator extends AppLocator {
    private static final Logger log = LogManager.getLogger(LinuxAppLocator.class);
    public static final Path FLATPAK_PATH = getFlatpakPath();

    public HashSet<ResolvedApp> locate(AppFamily appFamily) {
        HashSet<ResolvedApp> resolvedApps = new HashSet<>();

        // Conventional apps and snaps
        for(AppFamily.AppVariant appVariant : appFamily.appVariants) {
            String exeName = appVariant.getSlug();
            String[] envPath = { "PATH=" + patternPathAppender(exeName, "/usr/lib/$/bin", "/usr/lib64/$/bin", "/usr/lib/$", "/usr/lib64/$") };
            String exeString = ShellUtilities.executeRaw(envPath,"which", exeName);
            if(exeString.isBlank()) {
                log.info("Could not find '{}' '{}' on this system, skipping.", appVariant.getVendor(), appVariant.getName(true));
                continue; // can't find it, let's move on
            }
            Path exePath = Paths.get(exeString.trim());
            if (Files.isRegularFile(exePath) && Files.isExecutable(exePath)) {
                log.info("Found '{}' '{}': '{}', investigating...", appVariant.getVendor(), appVariant.getName(true), exePath);
                try {
                    // Canonicalize (unless it's a snap)
                    exePath = toRealPath(exePath);

                    if(FileUtilities.isShellScript(exePath)) {
                        exePath = parseLauncher(exePath);
                    }

                    log.info("Assuming '{}' '{}' is installed: '{}'", appVariant.getVendor(), appVariant.getName(true), exePath);

                    String[] envHome = { "HOME=/tmp" }; // firefox --version 'sudo' workaround per https://stackoverflow.com/questions/52941623
                    String stdOut = ShellUtilities.executeRaw(envHome, exePath.toString(), "--version");

                    resolvedApps.add(new ResolvedApp(
                            appVariant,
                            getAppPath(exePath),
                            exePath,
                            AppVersionParser.parseStdOut(stdOut)
                    ));
                } catch(Exception e) {
                    log.warn("Something went wrong getting app info for '{}' '{}'", appVariant.getVendor(), appVariant.getName(true), e);
                }
            }
        }

        // Flatpak apps
        if(FLATPAK_PATH != null) {
            for(AppFamily.AppVariant appVariant : appFamily.appVariants) {
                ResolvedApp flatpakInfo = getFlatpakResolvedApp(appVariant);
                if(flatpakInfo != null) {
                    resolvedApps.add(flatpakInfo);
                }
            }
        }

        return resolvedApps;
    }

    private ResolvedApp getFlatpakResolvedApp(AppFamily.AppVariant appVariant) {
        if(FLATPAK_PATH == null) {
            log.error("An attempt to call 'flatpak' was made on this system, but it does not appear to be installed");
            return null;
        }

        // Call "flatpak info org.mozilla.firefox"
        String flatpakInfo = ShellUtilities.executeRaw(FLATPAK_PATH.toString(), "info", appVariant.getBundleId());
        if(flatpakInfo.isEmpty()) {
            return null;
        }
        String[] lines = flatpakInfo.split("[\r?\n]+");
        String version = null;
        for(String line : lines) {
            if(line.trim().startsWith("Version:")) {
                version = line.trim().split(":", 2)[1].trim();
            }
        }
        if(version == null || version.isBlank()) {
            return null;
        }
        // Call "flatpak info --show-location org.mozilla.firefox"
        String appLocation = ShellUtilities.executeRaw(FLATPAK_PATH.toString(), "info", "--show-location", appVariant.getBundleId());

        if(appLocation.isBlank()) {
            return null;
        }

        Path appPath = Paths.get(appLocation.trim());
        // Clean up the uid paths, e.g. "94c5cc42e1001b02248c3472b0cb36c1e6a4a8bd264901"
        Path activePath = appPath.getParent().resolve("active");
        if(activePath.toFile().exists()) {
            appPath = activePath;
        }
        return new ResolvedApp(appVariant, appPath, FLATPAK_PATH, version, "run", appVariant.getBundleId());
    }

    private static Path getFlatpakPath() {
        String flatpakLocation = ShellUtilities.executeRaw("which", "flatpak").trim();
        return !flatpakLocation.isBlank() ? Paths.get(flatpakLocation) : null;
    }

    /**
     * Match "/snap/" portion of /snap/bin/firefox
     */
    private boolean isSnap(Path exePath) {
        Path snap = Paths.get("/snap");
        return exePath.startsWith(snap);
    }

    /**
     * If snap, translate "/snap/bin/firefox" --> "/snap/firefox/current"
     * Otherwise, return the parent directory of the executable
     */
    private Path getAppPath(Path exePath) throws IOException {
        if(isSnap(exePath)) {
            Path name = exePath.getFileName();
            Path appPath = exePath.getParent().resolveSibling(name).resolve("current");
            if (appPath.toFile().exists()) {
                return appPath;
            } else {
                throw new IOException(String.format("Snap detected at '%s' but can't locate '%s'", exePath, appPath));
            }
        }
        return exePath.getParent();
    }

    /**
     * Expands symlinks to real paths, unless it's a snap
     */
    private Path toRealPath(Path exePath) throws IOException {
        Path realExePath = exePath.toRealPath();
        if (realExePath.endsWith("snap") || realExePath.endsWith("snapd")) {
            log.info("Resolving '{}' points to the 'snap' command, we'll use the original value of '{}' instead...", realExePath, exePath);
            return exePath;
        }
        return realExePath;
    }

    /**
     * Linux has additional flatpak processes which aren't included in this listing
     */
    @Override
    public HashSet<String> getPids(HashSet<ResolvedApp> resolvedApps) {
        // Everything except flatpak
        HashSet<String> processNames = resolvedApps.stream()
                .map(app -> app.getExePath().getFileName().toString())
                .filter(exeName -> !exeName.equals("flatpak"))
                .collect(Collectors.toCollection(HashSet::new));

        if(processNames.contains("firefox")) {
            processNames.add("MainThread"); // Workaround Firefox 79 https://github.com/qzind/tray/issues/701
            processNames.add("GeckoMain");  // Workaround Firefox 94 https://bugzilla.mozilla.org/show_bug.cgi?id=1742606
        }

        if(processNames.contains("chromium")) {
            processNames.add("chrome"); // Workaround /snap/chromium/<id>/usr/lib/chromium-browser/chrome
        }

        return getPidsByName(processNames);
    }

    public HashMap<String,ResolvedApp> getFlatpakPids(HashSet<ResolvedApp> resolvedApps) {
        HashMap<String,ResolvedApp> pidMap = new HashMap<>();
        // skip if flatpak isn't supported
        if(SystemUtilities.isWindows() || SystemUtilities.isMac() || LinuxAppLocator.FLATPAK_PATH == null) {
            return pidMap;
        }

        // flatpak ps --columns=application,pid
        String running = ShellUtilities.executeRaw(
                LinuxAppLocator.FLATPAK_PATH.toString(),
                "ps", "--columns=application,pid"
        );
        String[] lines = running.split("\\r?\\n");

        for(ResolvedApp resolvedApp : resolvedApps) {
            for(String line : lines) {
                String[] split = line.split("\\s+", 2);
                if(split.length < 2) continue;
                String application = split[0];
                String pid = split[1];
                if (application.trim().equals(resolvedApp.getAlias().getBundleId()) && !pid.isBlank()) {
                    pidMap.put(pid.trim(), resolvedApp);
                }
            }
        }

        return pidMap;
    }

    @Override
    public HashMap<String, Path> getPidPaths(Set<String> pids) {
        HashMap<String, Path> pathMap = new HashMap<>();
        for(String pid : pids) {
            try {
                // Resolve /proc/<pid>/exe (symlink) to the calling executable
                Path exePath = Paths.get("/proc/", pid, !SystemUtilities.isSolaris() ? "/exe" : "/path/a.out").toRealPath();
                if(isSnap(exePath)) {
                    pathMap.put(pid, fixSnapExePath(exePath));
                } else {
                    pathMap.put(pid, exePath);
                }
            } catch(IOException e) {
                log.warn("Process {} vanished", pid);
            }
        }

        return pathMap;
    }

    /**
     * Handle nuances with exePath reporting
     *   /snap/chromium/3353/usr/lib/chromium-browser/chrome
     *   /snap/firefox/7764/usr/lib/firefox/firefox
     */
    public Path fixSnapExePath(Path exePath) {
        if(exePath.getNameCount() >= 2) {
            String snap = exePath.getName(0).toString();
            String appName = exePath.getName(1).toString();

            return Paths.get("/", snap, "bin", appName);
        }
        return exePath;
    }

    /**
     * Returns a <code>pathSeparator</code> delimited string that can be used to inject
     * values into PATH, etc.
     * <p>
     * Useful for strange Firefox install locations (e.g. Fedora)
     *  Usage: patternPathAppender("firefox", "/usr/lib64");
     * </p>
     */
    @SuppressWarnings("SameParameterValue")
    private static String patternPathAppender(String exeName, String ... prefixes) {
        // List needed for strict ordering
        StringBuilder builder = new StringBuilder();
        builder.append(System.getenv("PATH"));
        for (String prefix : prefixes) {
            builder
                    .append(File.pathSeparator)
                    .append(prefix.replaceAll("\\$", exeName));
        }

        return builder.toString();
    }

    private static final Pattern TOKEN_PATTERN = Pattern.compile("\"([^\"]*)\"|(\\S+)");

    private static List<String> splitQuotes(String line) {
        List<String> tokens = new ArrayList<>();
        Matcher matcher = TOKEN_PATTERN.matcher(line);

        while (matcher.find()) {
            // space delimited or double quotes
            tokens.add(matcher.group(1) != null? matcher.group(1):matcher.group(2));
        }
        return tokens;
    }

    /**
     * Attempts to parse the exec line from a launcher script
     */
    private Path parseLauncher(Path scriptPath) throws IOException {
        try (ReversedLinesFileReader reader = ReversedLinesFileReader.builder()
                .setPath(scriptPath)
                .setCharset(StandardCharsets.UTF_8)
                .get()) {
            String line;
            // read from bottom
            while((line = reader.readLine()) != null) {
                if (line.startsWith("exec")) {
                    List<String> split = splitQuotes(line);
                    if(split.size() > 1) {
                        String exeVal = split.get(1);
                        if(exeVal.contains("$")) {
                            log.warn("Variable(s) found in exec, ignoring: '{}'", line);
                        }
                        log.info("Found a line '{}', using '{}'", line, exeVal);
                        Path exePath = Paths.get(exeVal);
                        if(!exePath.isAbsolute()) {
                            Path resolvedPath = scriptPath.resolve(exePath);
                            log.warn("Resolved relative path '{}' to absolute path '{}'", exePath, resolvedPath);
                            exePath = resolvedPath;
                        }
                        exePath = exePath.normalize();
                        if(exePath.toFile().exists()) {
                            return exePath;
                        }
                    }
                }
            }
        } catch(IOException ignore) {}
        log.warn("An unexpected error occurred parsing exePath from script '{}', falling back to the original script", scriptPath);
        return scriptPath;
    }

}
