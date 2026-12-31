package qz.ui.tray.linux.menu;

/**
 * A <code>Separator</code> is a D-Bus <code>MenuItem</code> with no label or action
 */
public class Separator extends MenuItem {
    public Separator(int id) {
        super(id, "", NO_ACTION);
    }
}