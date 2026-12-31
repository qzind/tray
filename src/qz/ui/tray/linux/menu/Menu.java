package qz.ui.tray.linux.menu;

import java.util.List;

/**
 * A <code>Menu</code> is a D-Bus <code>MenuItem</code> with children and no action
 */
public class Menu extends MenuItem {
    private final List<MenuItem> children;

    public Menu(int id, String label, List<MenuItem> children) {
        super(id, label, NO_ACTION);
        this.children = children;
    }

    @Override
    public List<MenuItem> getChildren() {
        return children;
    }
}
