package qz.ui.tray.linux.menu;

import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

/**
 * A <code>CheckboxMenuItem</code> is a D-Bus <code>MenuItem</code> with a toggleable checked state
 */
class CheckboxMenuItem extends MenuItem {
    private final BooleanSupplier checked;
    // The completion callback runs after the requested state change finishes
    private final BiConsumer<Boolean, Runnable> action;
    private final BooleanSupplier enabled;

    CheckboxMenuItem(int id, String label, BooleanSupplier checked, BiConsumer<Boolean, Runnable> action, BooleanSupplier enabled) {
        super(id, label, NO_ACTION);
        this.checked = checked;
        this.action = action;
        this.enabled = enabled;
    }

    boolean isChecked() {
        return checked.getAsBoolean();
    }

    int getState() {
        return isChecked() ? 1 : 0;
    }

    boolean isEnabled() {
        return enabled.getAsBoolean();
    }

    void activate(Runnable completion) {
        if (isEnabled()) {
            // Request the inverse of the current authoritative state
            action.accept(!isChecked(), completion);
        }
    }
 }
