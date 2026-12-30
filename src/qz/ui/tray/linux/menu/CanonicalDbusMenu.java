package qz.ui.tray.linux.menu;

import org.freedesktop.dbus.annotations.DBusBoundProperty;
import org.freedesktop.dbus.annotations.DBusInterfaceName;
import org.freedesktop.dbus.annotations.DBusMemberName;
import org.freedesktop.dbus.annotations.DBusProperty;
import org.freedesktop.dbus.exceptions.DBusException;
import org.freedesktop.dbus.interfaces.DBusInterface;
import org.freedesktop.dbus.messages.DBusSignal;
import org.freedesktop.dbus.types.UInt32;
import org.freedesktop.dbus.types.Variant;

/*
 * Minimal com.canonical.dbusmenu surface used by StatusNotifier hosts
 * when they build and activate the tray item's menu.
 *
 * References:
 * https://sources.debian.org/src/libdbusmenu/18.10.20180917~bzr492%2Brepack1-2/libdbusmenu-glib/dbus-menu.xml
 * https://hypfvieh.github.io/dbus-java/exporting-objects.html
 * https://hypfvieh.github.io/dbus-java/properties.html
 * https://hypfvieh.github.io/dbus-java/dbus-java-core/apidocs/org.freedesktop.dbus/org/freedesktop/dbus/annotations/DBusInterfaceName.html
 */
@DBusInterfaceName("com.canonical.dbusmenu")
public interface CanonicalDbusMenu extends DBusInterface {

    // Updates cached item properties without rebuilding the menu layout
    // Signature: a(ia{sv})a(ias)
    // NOTE:
    // dbus-java derives com.canonical.dbusmenu from the enclosing interface
    // Keep the signal nested so it uses the correct DBusInterface
    class ItemsPropertiesUpdated extends DBusSignal {

        // WARNING:
        // Keep this constructor public for dbus-java reflection
        // Lower visibility prevents LinuxDbusMenu from being exported
        public ItemsPropertiesUpdated(String path,
                               LinuxDbusMenuPropertyGroup[] updatedProperties,
                               LinuxDbusMenuRemovedPropertyGroup[] removedProperties) throws DBusException {
            super(path, updatedProperties, removedProperties);
        }
    }


    class LayoutUpdated extends DBusSignal {
        private final UInt32 revision;
        private final int parent;

        public LayoutUpdated(String path, UInt32 revision, int parent) throws DBusException {
            super(path, revision, parent);
            this.revision = revision;
            this.parent = parent;
        }

        public UInt32 getRevision() {
            return revision;
        }

        public int getParent() {
            return parent;
        }
    }

    @DBusBoundProperty(access = DBusProperty.Access.READ, name = "Version")
    UInt32 getVersion();

    @DBusBoundProperty(access = DBusProperty.Access.READ, name = "Status")
    String getStatus();

    @DBusMemberName("GetLayout")
    LinuxDbusMenuLayout getLayout(int parentId, int recursionDepth, String[] propertyNames);

    @DBusMemberName("GetGroupProperties")
    LinuxDbusMenuPropertyGroup[] getGroupProperties(int[] ids, String[] propertyNames);

    @DBusMemberName("GetProperty")
    Variant<?> getProperty(int id, String name);

    @DBusMemberName("Event")
    void event(int id, String eventId, Variant<?> data, UInt32 timestamp);

    @DBusMemberName("EventGroup")
    int[] eventGroup(LinuxDbusMenuEvent[] events);

    @DBusMemberName("AboutToShow")
    boolean aboutToShow(int id);

    @DBusMemberName("AboutToShowGroup")
    LinuxDbusMenuAboutToShowGroup aboutToShowGroup(int[] ids);
}