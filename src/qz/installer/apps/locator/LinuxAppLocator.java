package qz.installer.apps.locator;

import org.apache.commons.io.FilenameUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import qz.installer.apps.AppVersionParser;
import qz.utils.*;
import qz.utils.linux.LinuxUtilities;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Collectors;

public class LinuxAppLocator extends AppLocator {
    private static final Logger log = LogManager.getLogger(LinuxAppLocator.class);
    private static final String[] RESTRICTED = { "/bin", "/usr/bin", "/usr/local/bin" };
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

                    // Short-circuit for firefox.sh and friends
                    exePath = legacyDotShRemoval(exePath);

                    if(isShellScript(exePath)) {
                        exePath = parseScript(exePath, appVariant.getSlug());
                    } else {
                        log.info("Assuming '{}' '{}' is installed: '{}'", appVariant.getVendor(), appVariant.getName(true), exePath);
                    }

                    if(exePath == null) {
                        log.info("'{}' '{}' was not found on this system.", appVariant.getVendor(), appVariant.getName(true));
                        continue;
                    }

                    String[] envHome = { "HOME=/tmp" }; // firefox --version 'sudo' workaround per https://stackoverflow.com/questions/52941623
                    String stdOut = ShellUtilities.executeRaw(envHome, exePath.toString(), "--version");

                    ResolvedApp resolvedApp = new ResolvedApp(
                            appVariant,
                            getAppPath(exePath),
                            exePath,
                            AppVersionParser.parseStdOut(stdOut)
                    );

                    if(!isRestricted(resolvedApp)) {
                        resolvedApps.add(resolvedApp);
                    } else {
                        log.warn("App path '{}' is restricted, skipping", resolvedApp.getAppPath());
                    }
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
     * Detect apps whose paths that too near the root of the filesystem
     */
    private boolean isRestricted(ResolvedApp resolvedApp) {
        return Arrays.stream(RESTRICTED).anyMatch(s -> resolvedApp.getAppPath().toString().equals(s));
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

    private boolean isShellScript(Path exePath) {
        try {
            String contentType = FileUtilities.probeContentType(exePath);
            if (contentType != null && contentType.endsWith("/x-shellscript")) {
                if (LinuxUtilities.isFedora()) {
                    // Firefox's script is full of variables and not parsable, fallback to /usr/lib64/$, etc
                    log.info("Found shell script at {}, but we're on Fedora, so we'll look in some known locations instead.", exePath);
                    // FIXME: continue;
                    return false;
                }
                // Debian and Arch like to place a stub script directly in /usr/bin/
                return true;
            }
        } catch(IOException e) {
            log.warn("Unexpected error occurred trying to probe the content type from '{}'", exePath, e);
        }
        return false;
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
     * Attempt to chomp off the <code>.sh</code> file extension and return.
     * This technique was used by older Ubuntu + Firefox versions where 'firefox.sh' would be side-by-side 'firefox'
     */
    private Path legacyDotShRemoval(Path exePath) {
        if(exePath.getFileName().toString().endsWith(".sh")) {
            File exeFile = new File(FilenameUtils.removeExtension(exePath.toString()));
            log.info("Found an '.sh' file: {}, removing file extension and investigating... {}", exePath, exeFile);
            if(exeFile.exists()) {
                return exeFile.toPath();
            } else {
                log.info("'{}' doesn't seem to exist.  That's OK, we'll parse the shell script '{}' instead...", exeFile, exePath);
            }
        }
        return exePath;
    }

    Path parseScript(Path scriptPath, String lookFor) throws IOException {
        Map<String,String> launcherVariables = new HashMap<>();
        // TODO: log.info("{} bin was expected but script found...  Reading...", appAlias.name());
        try(BufferedReader reader = new BufferedReader(new FileReader(scriptPath.toFile()))) {
            String line;
            while((line = reader.readLine()) != null) {
                line = line.trim();
                // Read literal NAME=value lines used by Debian's Chromium launcher
                String[] assignment = line.split("=", 2);
                if(assignment.length == 2) {
                    String name = assignment[0];
                    String value = assignment[1];
                    if(name.matches("[A-Za-z_][A-Za-z0-9_]*")) {
                        value = replaceKnownVariables(value, launcherVariables);
                        boolean resolved = !value.contains("$") && !value.contains("`");
                        if(resolved && (value.equals(lookFor) || Paths.get(value).isAbsolute())) {
                            launcherVariables.put(name, value);
                        }
                        continue;
                    }
                }

                // Expand $NAME values before checking the exec path
                line = replaceKnownVariables(line, launcherVariables);
                if (line.startsWith("exec") && line.contains(lookFor)) {
                    String[] parts = line.split(" ");
                    // Get the app name after "exec"
                    if (parts.length > 1) {
                        log.info("Found a familiar line '{}', using '{}'", line, parts[1]);
                        Path exeCandidate = Paths.get(parts[1]);
                        // Known variables are expanded above
                        // Other launcher forms need their own handling such as
                        // 1. name uses PATH
                        // 2. ./name uses the process working directory
                        // 3. $HERE/name may require shell commands
                        // 4. exec -a changes token positions
                        if (!exeCandidate.isAbsolute()) {
                            log.warn("We expected '{}' to be a fully qualified path, but it's not.  What do we do?", exeCandidate);
                            throw new UnsupportedEncodingException("Unable to resolve executable '" + exeCandidate +
                                    "' to an absolute path while parsing launcher '" + scriptPath + "'");
                        }
                        if (!exeCandidate.toFile().exists()) {
                            // Make sure it actually exists
                            //if(!(exeFile = new File(exec)).exists()) {
                            log.warn("We found a valid path '{}', but it doesn't exist.  We'll keep looking...", exeCandidate);
                        }
                        return exeCandidate;
                    }
                }
            }
        } catch(IOException e) {
            log.warn("An unexpected error occurred parsing '{}'", scriptPath);
        }
        return null;
    }

    private String replaceKnownVariables(String text, Map<String,String> launcherVariables) {
        for(Map.Entry<String,String> variable : launcherVariables.entrySet()) {
            String name = "$" + variable.getKey();
            String value = variable.getValue();
            text = text.replace(name, value);
        }
        return text;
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
}
