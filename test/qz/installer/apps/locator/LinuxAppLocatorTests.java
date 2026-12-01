package qz.installer.apps.locator;

import org.testng.Assert;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;
import qz.utils.FileUtilities;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class LinuxAppLocatorTests {
    private final LinuxAppLocator locator = new LinuxAppLocator();
    private Path tempDir;

    @BeforeMethod
    public void setUp() throws IOException {
        // Resolve symlink ancestors to avoid false junction detection on macOS
        tempDir = Files.createTempDirectory("qz-app-locator-").toRealPath();
    }

    @AfterMethod(alwaysRun = true)
    public void tearDown() throws IOException {
        FileUtilities.deleteDirectory(tempDir);
    }

    @Test
    public void testChromiumVariableLauncherPath() throws IOException {
        Path appDir = Files.createDirectory(tempDir.resolve("chromium"));
        Path executable = createTarget(appDir.resolve("chromium"));
        // keep the fixture path portable on windows
        String appRoot = tempDir.toString().replace('\\', '/');
        Path launcher = createLauncher("""
                APPNAME=chromium
                LIBDIR=%s/$APPNAME
                exec $LIBDIR/$APPNAME $CHROMIUM_FLAGS "$@"
                """.formatted(appRoot));

        Assert.assertEquals(locator.parseScript(launcher, "chromium"), executable);
    }

    @Test
    public void testFirefoxAbsoluteLauncherPath() throws IOException {
        Path executable = createTarget(tempDir.resolve("firefox"));
        Path launcher = createLauncher("exec " + executable + " \"$@\"");

        Assert.assertEquals(locator.parseScript(launcher, "firefox"), executable);
    }

    private Path createTarget(Path path) throws IOException {
        return Files.createFile(path);
    }

    private Path createLauncher(String content) throws IOException {
        return Files.writeString(tempDir.resolve("launcher"), content);
    }
}
