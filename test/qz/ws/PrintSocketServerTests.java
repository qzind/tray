package qz.ws;

import org.eclipse.jetty.ee8.websocket.api.RemoteEndpoint;
import org.eclipse.jetty.ee8.websocket.api.Session;
import org.eclipse.jetty.ee8.websocket.api.StatusCode;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;
import qz.App;
import qz.common.Constants;
import qz.common.TrayManager;

import java.io.StringReader;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;

import static org.testng.Assert.*;

/**
 * Basic smoke testing for PrintSocketServer, PrintSocketClient and Jetty
 */
public class PrintSocketServerTests {

    private Server server;
    private List<String> stringReplies;
    private Session session;
    private PrintSocketClient client;
    private boolean headlessCache;

    @SuppressWarnings("deprecation")
    @BeforeMethod
    public void setUp() {
        server = new Server();
        stringReplies = new ArrayList<>();
        session = createSession(
                new InetSocketAddress("localhost", 54321 /* arbitrary */),
                new InetSocketAddress("localhost", 8182),
                createRemoteEndpoint(stringReplies)
        );

        headlessCache = App.isHeadless();
        App.setHeadless(true);
        PrintSocketServer.setTrayManager(new TrayManager());
        PrintSocketServer.setServer(server);

        client = new PrintSocketClient(server);
    }
    
    @SuppressWarnings("deprecation")
    @AfterMethod
    public void tearDown() {
        App.setHeadless(headlessCache);
    }

    @Test
    public void normalClosureTest() {
        client.onConnect(session);
        assertEquals(PrintSocketClient.getOpenConnections().size(), 1);

        client.onClose(session, StatusCode.NORMAL, "Normal closure");
        assertTrue(PrintSocketClient.getOpenConnections().isEmpty());
    }

    @Test
    public void emptyMessageTest() throws Exception {
        client.onConnect(session);
        client.onMessage(session, new StringReader(""));

        assertEquals(stringReplies.size(), 1);
        assertTrue(stringReplies.getFirst().contains("Message is empty"));
    }

    @Test
    public void probeRequestTest() throws Exception {
        client.onMessage(session, new StringReader(Constants.PROBE_REQUEST));

        assertEquals(stringReplies.size(), 1);
        assertEquals(stringReplies.getFirst(), Constants.PROBE_RESPONSE);
    }

    @Test
    public void pingIgnoredTest() throws Exception {
        client.onMessage(session, new StringReader("ping"));
        assertTrue(stringReplies.isEmpty());
    }

    @Test
    public void invalidJsonTest() throws Exception {
        client.onMessage(session, new StringReader("{incomplete-json"));

        assertEquals(stringReplies.size(), 1);
        assertTrue(stringReplies.getFirst().contains("error"));
    }

    @Test
    public void unopenedPortsTest() {
        ServerConnector first = new ServerConnector(server);
        ServerConnector second = new ServerConnector(server);
        first.setPort(0);
        second.setPort(0);
        server.setConnectors(new ServerConnector[] {first, second});

        // Unopened connectors report -1
        assertEquals(PrintSocketServer.getPorts(server), "-1, -1");

        // Closed connectors report -2
        first.close();
        second.close();
        assertEquals(PrintSocketServer.getPorts(server), "-2, -2");
    }

    private static Session createSession(InetSocketAddress remoteAddr, InetSocketAddress localAddr, RemoteEndpoint remote) {
        return (Session) Proxy.newProxyInstance(
                Session.class.getClassLoader(),
                new Class<?>[]{Session.class},
                (_, method, _) -> switch (method.getName()) {
                    case "getRemoteAddress" -> remoteAddr;
                    case "getLocalAddress" -> localAddr;
                    case "getRemote" -> remote;
                    case "isOpen" -> true;
                    default -> defaultValue(method.getReturnType());
                }
        );
    }
    
    private static RemoteEndpoint createRemoteEndpoint(List<String> sentStrings) {
        return (RemoteEndpoint) Proxy.newProxyInstance(
                RemoteEndpoint.class.getClassLoader(),
                new Class<?>[]{RemoteEndpoint.class},
                (_, method, args) -> {
                    if ("sendString".equals(method.getName()) && args != null && args.length > 0 && args[0] instanceof String) {
                        sentStrings.add((String) args[0]);
                    }
                    return defaultValue(method.getReturnType());
                }
        );
    }
    
    private static Object defaultValue(Class<?> returnType) {
        if (returnType == boolean.class) return false;
        if (returnType == byte.class) return (byte)0;
        if (returnType == short.class) return (short)0;
        if (returnType == int.class) return 0;
        if (returnType == long.class) return 0L;
        if (returnType == float.class) return 0f;
        if (returnType == double.class) return 0d;
        if (returnType == char.class) return '\0';
        return null;
    }
}