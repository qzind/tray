package qz.ui.tray.linux.menu;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.freedesktop.dbus.exceptions.DBusException;
import org.freedesktop.dbus.messages.DBusSignal;
import org.freedesktop.dbus.types.UInt32;
import org.freedesktop.dbus.types.Variant;
import qz.common.Constants;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class LinuxDbusMenu implements CanonicalDbusMenu {

    private static final Logger log = LogManager.getLogger(LinuxDbusMenu.class);
    private static final String OBJECT_PATH = "/MenuBar";
    private static final int ROOT_ID = 0;
    // DBusMenu protocol/interface version exposed through the Version property
    private static final UInt32 VERSION = new UInt32(3);
    private static final String STATUS = "normal";
    private static final String EVENT_CLICKED = "clicked";

    private final Map<Integer, MenuItem> nodes = new LinkedHashMap<>();
    // The no-op allows menu construction before a D-bus connection exists
    private Consumer<DBusSignal> signalEmitter;
    // Layout revision returned by GetLayout
    private final AtomicUint32 revision = new AtomicUint32(1L);
    private final AtomicInteger itemId = new AtomicInteger(0);

    public void setJPopupMenu(JPopupMenu popup) {
        index(new Menu(ROOT_ID, Constants.ABOUT_TITLE,
                               Arrays.stream(popup.getComponents())
                                               .map(this::wrap)
                                               .collect(Collectors.toList())));
        // Inform 
        try {
            signalEmitter.accept(new LayoutUpdated(OBJECT_PATH, revision.increment(), ROOT_ID));
        } catch(DBusException e) {
            log.warn("Could not emit 'LayoutUpdated' signal to D-Bus {}", OBJECT_PATH, e);
        }
    }

    private MenuItem wrap(Component c) {
        /* TODO: doClick() needs to be run on EDT */
        return switch(c) {
            /* TODO: checkbox click is not firing */
            case JCheckBoxMenuItem b -> new CheckboxMenuItem(itemId.incrementAndGet(), b.getText(), b::getState, (_, _) -> b.doClick(), () -> true);
            case JMenu m -> new Menu(itemId.incrementAndGet(), m.getText(), Arrays.stream(m.getMenuComponents())
                    .map(this::wrap)
                    .collect(Collectors.toList()));
            case JMenuItem i -> new MenuItem(itemId.incrementAndGet(), i.getText(), i::doClick);
            case JSeparator _ -> new Separator(itemId.incrementAndGet());
            default -> throw new UnsupportedOperationException("Cannot convert '" + c.getClass().getSimpleName() + "' to D-Bus menu");
        };
    }

    public LinuxDbusMenu() {
        index(new Menu(ROOT_ID, Constants.ABOUT_TITLE, List.of(new MenuItem(itemId.incrementAndGet(), "Loading...", MenuItem.NO_ACTION))));
    }

    @Override
    public String getObjectPath() {
        return OBJECT_PATH;
    }

    @Override
    public UInt32 getVersion() {
        return VERSION;
    }

    @Override
    public String getStatus() {
        return STATUS;
    }

    @Override
    public LinuxDbusMenuLayout getLayout(int parentId, int recursionDepth, String[] propertyNames) {
        // dbus-java maps Java arrays to D-Bus arrays for this exported interface,
        // which keeps the DBusMenu signatures aligned with libdbusmenu:
        // https://hypfvieh.github.io/dbus-java/variant-handling.html
        LinuxDbusMenuLayoutItem layout = getItem(parentId, recursionDepth, propertyNames);
        return new LinuxDbusMenuLayout(revision.increment(), layout);
    }

    @Override
    public LinuxDbusMenuPropertyGroup[] getGroupProperties(int[] ids, String[] propertyNames) {
        LinuxDbusMenuPropertyGroup[] groups = new LinuxDbusMenuPropertyGroup[ids.length];

        for(int i = 0; i < ids.length; i++) {
            groups[i] = new LinuxDbusMenuPropertyGroup(ids[i], getProperties(ids[i], propertyNames));
        }

        return groups;
    }

    @Override
    public Variant<?> getProperty(int id, String name) {
        Variant<?> value = getProperties(id, new String[] { name }).get(name);
        return value == null ? new Variant<>("") : value;
    }

    @Override
    public void event(int id, String eventId, Variant<?> data, UInt32 timestamp) {
        // DBusMenu sends activation through Event/EventGroup.
        MenuItem item = nodes.get(id);
        if(!EVENT_CLICKED.equals(eventId)) {
            return;
        }
        if(item instanceof CheckboxMenuItem checkbox) {
            // Publish after TrayManager finishes and the state supplier is current
            checkbox.activate(() -> emitToggleState(checkbox));
        } else {
            item.activate();
        }
    }

    @Override
    public int[] eventGroup(LinuxDbusMenuEvent[] events) {
        for(LinuxDbusMenuEvent event : events) {
            event(event.getId(), event.getEventId(), event.getData(), event.getTimestamp());
        }
        return new int[0];
    }

    @Override
    public boolean aboutToShow(int id) {
        return false;
    }

    @Override
    public LinuxDbusMenuAboutToShowGroup aboutToShowGroup(int[] ids) {
        return new LinuxDbusMenuAboutToShowGroup(new int[0], new int[0]);
    }

    public void setSignalEmitter(Consumer<DBusSignal> signalEmitter) {
        this.signalEmitter = signalEmitter;
    }

    private LinuxDbusMenuLayoutItem getItem(int id, int recursionDepth, String[] propertyNames) {
        MenuItem item = nodes.get(id);
        if(item == null) {
            return new LinuxDbusMenuLayoutItem(id, new LinkedHashMap<>(), new Variant<?>[0]);
        }

        List<Variant<?>> children = new ArrayList<>();

        if(recursionDepth != 0) {
            int childDepth = recursionDepth < 0 ? recursionDepth : recursionDepth - 1;
            for(MenuItem child : item.getChildren()) {
                children.add(new Variant<>(getItem(child.id(), childDepth, propertyNames)));
            }
        }

        return new LinuxDbusMenuLayoutItem(
                item.id(),
                getProperties(item, propertyNames),
                children.toArray(new Variant<?>[0])
        );
    }

    private Map<String, Variant<?>> getProperties(int id, String[] propertyNames) {
        MenuItem item = nodes.get(id);
        return item == null ? new LinkedHashMap<>() : getProperties(item, propertyNames);
    }

    private Map<String, Variant<?>> getProperties(MenuItem item, String[] propertyNames) {
        // DBusMenu item properties are a{sv}, so dbus-java represents each value
        // with Variant<?> while Java keeps the dictionary as a Map
        Map<String, Variant<?>> properties = new LinkedHashMap<>();

        switch(item) {
            case Separator _:
                addProperty(properties, propertyNames, "type", "separator");
                addProperty(properties, propertyNames, "visible", true);
                return properties;
            case Menu _:
                addProperty(properties, propertyNames, "children-display", "submenu");
                break;
            case CheckboxMenuItem checkbox:
                addProperty(properties, propertyNames, "toggle-type", "checkmark");
                addProperty(properties, propertyNames, "toggle-state", checkbox.getState());
                break;
            default:
        }

        addProperty(properties, propertyNames, "label", item.getLabel());
        addProperty(properties, propertyNames, "enabled", item.isEnabled());
        addProperty(properties, propertyNames, "visible", true);
        return properties;
    }

    private void index(MenuItem item) {
        if(item.id() != 0 && nodes.containsKey(item.id())) {
            throw new IllegalArgumentException("Duplicate DBusMenu id " + item.id());
        }
        nodes.put(item.id(), item);
        for(MenuItem child : item.getChildren()) {
            index(child);
        }
    }

    private void addProperty(Map<String, Variant<?>> properties, String[] propertyNames, String name, Object value) {
        if(propertyNames == null || propertyNames.length == 0 || Arrays.asList(propertyNames).contains(name)) {
            properties.put(name, new Variant<>(value));
        }
    }

    private void emitToggleState(CheckboxMenuItem checkbox) {
        Map<String, Variant<?>> properties = new LinkedHashMap<>();
        // DBusMenu uses 0 for unchecked and 1 for checked
        // A good example is here:
        // https://github.com/JetBrains/libdbusmenu/blob/master/libdbusmenu-glib/menuitem.h
        properties.put("toggle-state", new Variant<>(checkbox.isChecked() ? 1 : 0));

        try {
            // Only the changed item property is sent
            // The layout and revision remain unchanged
            signalEmitter.accept(new ItemsPropertiesUpdated(
                    OBJECT_PATH,
                    new LinuxDbusMenuPropertyGroup[] {
                            new LinuxDbusMenuPropertyGroup(checkbox.id(), properties)
                    },
                    // No properties are removed by a checkbox state change
                    new LinuxDbusMenuRemovedPropertyGroup[0]
            ));
        }
        catch(Exception e) {
            log.warn("Unable to update DBusMenu toggle state for item {}", checkbox.id(), e);
        }
    }

}