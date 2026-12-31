package qz.ui.tray.linux.menu;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Base class for all D-Bus menu items and submenus
 */
public class MenuItem {
    public static final Runnable NO_ACTION = () -> {};
    public static final BooleanSupplier ENABLED = () -> true;

    private final int id;
    private final String label;
    private final Runnable action;
    private final BooleanSupplier enabled;

    public MenuItem(int id, String label, Runnable action) {
        this.id = id;
        this.label = label;
        this.action = action;
        this.enabled = ENABLED;
    }

    public int id() {
        return id;
    }

    public List<MenuItem> getChildren() {
        return List.of();
    }

    String getLabel() {
        return label;
    }

    boolean isEnabled() {
        return enabled.getAsBoolean();
    }

    void activate() {
        if(isEnabled()) {
            action.run();
        }
    }
}
