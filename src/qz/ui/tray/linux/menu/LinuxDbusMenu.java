package qz.ui.tray.linux.menu;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.freedesktop.dbus.exceptions.DBusException;
import org.freedesktop.dbus.messages.DBusSignal;
import org.freedesktop.dbus.types.UInt32;
import org.freedesktop.dbus.types.Variant;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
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

    private final Map<Integer, MenuNode> nodes = new LinkedHashMap<>();
    // The no-op allows menu construction before
    // a dbus connection exists
    private Consumer<DBusSignal> signalEmitter = signal -> {};
    // Layout revision returned by GetLayout
    private UInt32 layoutRevision = new UInt32(1L);
    private int nextItemId = 1;

    public void setJPopupMenu(JPopupMenu popup) {
        index(new RootMenuItem(ROOT_ID,
                               Arrays.stream(popup.getComponents())
                                       .map(this::wrap)
                                       .collect(Collectors.toList())));
        // Inform 
        try {
            signalEmitter.accept(new LayoutUpdated(OBJECT_PATH, nextLayoutRevision(), ROOT_ID));
        } catch(DBusException e) {
            log.warn("Could not emit 'LayoutUpdated' signal to D-Bus {}", OBJECT_PATH, e);
        }
    }

    private MenuNode wrap(Component c) {
        /* TODO: doClick() needs to be run on EDT */
        return switch(c) {
            /* TODO: checkbox click is not firing */
            case JCheckBoxMenuItem b -> checkbox(b.getText(), b::getState, (_, _) -> b.doClick());
            case JMenu m -> submenu(m.getText(),Arrays.stream(m.getMenuComponents())
                    .map(this::wrap)
                    .collect(Collectors.toList()));
            case JMenuItem i -> item(i.getText(), i::doClick);
            case JSeparator _ -> separator();
            default -> throw new UnsupportedOperationException("Cannot convert '" + c.getClass().getSimpleName() + "' to D-Bus menu");
        };
    }

    public LinuxDbusMenu() {
        index(new RootMenuItem(ROOT_ID, List.of(item("hello world!", null))));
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
        return new LinuxDbusMenuLayout(layoutRevision, layout);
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
        MenuNode node = nodes.get(id);
        if(!EVENT_CLICKED.equals(eventId)) {
            return;
        }
        if(node instanceof StandardMenuItem) {
            ((StandardMenuItem)node).activate();
        } else if(node instanceof CheckboxMenuItem checkbox) {
            // Publish after TrayManager finishes and the state supplier is current
            checkbox.activate(() -> emitToggleState(checkbox));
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
        MenuNode node = nodes.get(id);
        if(node == null) {
            return new LinuxDbusMenuLayoutItem(id, new LinkedHashMap<>(), new Variant<?>[0]);
        }

        List<Variant<?>> children = new ArrayList<>();

        if(recursionDepth != 0) {
            int childDepth = recursionDepth < 0 ? recursionDepth : recursionDepth - 1;
            for(MenuNode child : node.getChildren()) {
                children.add(new Variant<>(getItem(child.getId(), childDepth, propertyNames)));
            }
        }

        return new LinuxDbusMenuLayoutItem(
                node.getId(),
                getProperties(node, propertyNames),
                children.toArray(new Variant<?>[0])
        );
    }

    private Map<String, Variant<?>> getProperties(int id, String[] propertyNames) {
        MenuNode node = nodes.get(id);
        return node == null ? new LinkedHashMap<>() : getProperties(node, propertyNames);
    }

    private Map<String, Variant<?>> getProperties(MenuNode node, String[] propertyNames) {
        // DBusMenu item properties are a{sv}, so dbus-java represents each value
        // with Variant<?> while Java keeps the dictionary as a Map
        Map<String, Variant<?>> properties = new LinkedHashMap<>();

        if(node instanceof SeparatorMenuItem) {
            addProperty(properties, propertyNames, "type", "separator");
            addProperty(properties, propertyNames, "visible", true);
            return properties;
        }

        if(!node.getChildren().isEmpty()) {
            addProperty(properties, propertyNames, "children-display", "submenu");
        }

        if(node instanceof StandardMenuItem item) {
            addProperty(properties, propertyNames, "label", item.getLabel());
            addProperty(properties, propertyNames, "enabled", item.isEnabled());
        } else if(node instanceof CheckboxMenuItem checkbox) {
            addProperty(properties, propertyNames, "label", checkbox.getLabel());
            addProperty(properties, propertyNames, "toggle-type", "checkmark");
            addProperty(properties, propertyNames, "toggle-state", checkbox.isChecked() ? 1 : 0);
            addProperty(properties, propertyNames, "enabled", checkbox.isEnabled());
        } else {
            addProperty(properties, propertyNames, "enabled", true);
        }

        addProperty(properties, propertyNames, "visible", true);
        return properties;
    }

    private void index(MenuNode node) {
        if(node.getId() != 0 && nodes.containsKey(node.getId())) {
            throw new IllegalArgumentException("Duplicate DBusMenu id " + node.getId());
        }
        nodes.put(node.getId(), node);
        for(MenuNode child : node.getChildren()) {
            index(child);
        }
    }

    private int nextId() {
        return nextItemId++;
    }
    
    private UInt32 nextLayoutRevision() {
        layoutRevision = new UInt32(layoutRevision.longValue() + 1L);
        return layoutRevision;
    }

    private MenuNode item(String label, Runnable action) {
        return StandardMenuItem.item(nextId(), label, action);
    }

    private MenuNode checkbox(String label, BooleanSupplier checked, BiConsumer<Boolean, Runnable> action) {
        return checkbox(label, checked, action, () -> true);
    }

    private MenuNode checkbox(String label, BooleanSupplier checked, BiConsumer<Boolean, Runnable> action,
                              BooleanSupplier enabled) {
        return new CheckboxMenuItem(nextId(), label, checked, action, enabled);
    }

    private MenuNode separator() {
        return new SeparatorMenuItem(nextId());
    }

    private MenuNode submenu(String label, List<MenuNode> children) {
        return StandardMenuItem.submenu(nextId(), label, children);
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
                            new LinuxDbusMenuPropertyGroup(checkbox.getId(), properties)
                    },
                    // No properties are removed by a checkbox state change
                    new LinuxDbusMenuRemovedPropertyGroup[0]
            ));
        }
        catch(Exception e) {
            log.warn("Unable to update DBusMenu toggle state for item {}", checkbox.getId(), e);
        }
    }

}