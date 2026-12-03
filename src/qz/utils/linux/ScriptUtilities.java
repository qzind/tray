package qz.utils.linux;

import org.apache.commons.io.input.ReversedLinesFileReader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Helper for pesky scripted launchers, such as Ubuntu's '/usr/bin/firefox' calling 'exec /snap/bin/firefox'
 * with support for basic variable expansion.
 */
public class ScriptUtilities {
    private static final Logger log = LogManager.getLogger(ScriptUtilities.class);
    private static final Pattern QUOTE_SPACE_PATTERN = Pattern.compile("\"([^\"]*)\"|(\\S+)");
    private static final Pattern VARIABLE_PATTERN = Pattern.compile("(?<!\\\\)(?:\\$\\{([A-Za-z_][A-Za-z0-9_]*)}|\\$([A-Za-z_][A-Za-z0-9_]*))");
    private static final Pattern ASSIGNMENT_PATTERN = Pattern.compile("^\\s*([A-Za-z_][A-Za-z0-9_]*)\\s*=(.*)$");

    private static List<String> splitQuotes(String line) {
        List<String> tokens = new ArrayList<>();
        Matcher matcher = QUOTE_SPACE_PATTERN.matcher(line);

        while (matcher.find()) {
            // space delimited or double quotes
            tokens.add(matcher.group(1) != null? matcher.group(1):matcher.group(2));
        }
        return tokens;
    }

    public static Path parseExec(Path scriptPath) {
        return parseExec(scriptPath, true);
    }

    /**
     * Attempts to parse the exec line from a launcher script
     * If a "$" is encountered, tries to resolve the variable.
     */
    static Path parseExec(Path scriptPath, boolean ensureExists) {
        try (ReversedLinesFileReader reader = ReversedLinesFileReader.builder()
                .setPath(scriptPath)
                .setCharset(StandardCharsets.UTF_8)
                .get()) {
            String line;
            // read from bottom
            while((line = reader.readLine()) != null) {
                if (line.trim().startsWith("exec")) {
                    List<String> split = splitQuotes(line);
                    String exeVal = extractExecTarget(split);
                    if(exeVal != null) {
                        if(exeVal.contains("$")) {
                            // Try to parse variables from script (yuck, yuck)
                            log.info("Parsing '{}' from line '{}'...", exeVal, line);
                            Map<String, String> rawDefinitions = parseDefinitions(Files.readString(scriptPath));
                            Map<String, String> resolved = new LinkedHashMap<>();
                            Set<String> visiting = new HashSet<>();
                            exeVal = expandString(exeVal, rawDefinitions, resolved, visiting);
                        }
                        log.info("Found a line '{}', using '{}'", line, exeVal);
                        Path exePath = Paths.get(exeVal);
                        if(!exePath.isAbsolute()) {
                            Path resolvedPath = scriptPath.getParent().resolve(exePath);
                            log.warn("Resolved relative path '{}' to absolute path '{}'", exePath, resolvedPath);
                            exePath = resolvedPath;
                        }
                        exePath = exePath.normalize();
                        if(!ensureExists || exePath.toFile().exists()) {
                            return exePath;
                        }
                    }
                }
            }
        } catch(IOException ignore) {}
        log.warn("An unexpected error occurred parsing exePath from script '{}', falling back to the original script", scriptPath);
        return scriptPath;
    }

    private static Map<String, String> parseDefinitions(String script) {
        Map<String, String> definitions = new LinkedHashMap<>();
        if (script == null || script.isBlank()) {
            return definitions;
        }

        for (String line : script.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }

            Matcher matcher = ASSIGNMENT_PATTERN.matcher(line);
            if (matcher.matches()) {
                String name = matcher.group(1);
                String rawValue = unquoteAndUnescape(matcher.group(2).trim());
                if (rawValue.indexOf('`') >= 0) {
                    log.debug("Skipping variable '{}' with unresolvable backtick substitution: {}", name, rawValue);
                    continue;
                }
                // Later definitions overwrite earlier ones, matching standard script behavior
                definitions.put(name, rawValue);
            }
        }
        return definitions;
    }

    private static String unquoteAndUnescape(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }

    private static String resolveVariable(String name, Map<String, String> rawDefinitions, Map<String, String> resolved, Set<String> visiting) {
        if (resolved.containsKey(name)) {
            return resolved.get(name);
        }

        // Fallback on system env
        if (!rawDefinitions.containsKey(name)) {
            String envVal = System.getenv(name);
            return envVal != null ? envVal : "$" + name;
        }

        if (!visiting.add(name)) {
            throw new IllegalStateException("Circular variable reference detected involving: " + name);
        }

        String template = rawDefinitions.get(name);
        String expanded = expandString(template, rawDefinitions, resolved, visiting);

        visiting.remove(name);
        resolved.put(name, expanded);
        return expanded;
    }

    private static String extractExecTarget(List<String> tokens) {
        for (int i = 1; i < tokens.size(); i++) {
            String token = tokens.get(i);
            if ("--".equals(token)) {
                return (i + 1 < tokens.size()) ? tokens.get(i + 1) : null;
            }
            if ("-a".equals(token)) {
                i++; // skip argv[0] override value
                continue;
            }
            if (token.startsWith("-") && token.length() > 1) {
                continue;
            }
            return token;
        }
        return null;
    }

    private static String expandString(String input, Map<String, String> rawDefinitions, Map<String, String> resolved, Set<String> visiting) {
        Matcher matcher = VARIABLE_PATTERN.matcher(input);
        StringBuilder out = new StringBuilder();

        while (matcher.find()) {
            String varName = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            String replacement = resolveVariable(varName, rawDefinitions, resolved, visiting);
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(out);

        return out.toString().replace("\\$", "$");
    }
}
