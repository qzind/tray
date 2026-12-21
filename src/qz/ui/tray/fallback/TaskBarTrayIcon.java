package qz.ui.tray.fallback;

import org.apache.commons.lang3.tuple.Pair;
import qz.common.Constants;
import qz.ui.BasicDialog;
import qz.ui.ThemeUtilities;
import qz.ui.Themeable;
import qz.ui.component.IconCache;
import qz.ui.tray.Trayable;
import qz.ui.tray.mac.AwtMenuItemWrapper;
import qz.utils.SystemUtilities;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import java.awt.*;
import java.awt.event.*;

import static qz.ui.component.iconcache.Type.*;
import static qz.ui.component.IconCache.Icon.*;

/**
 * A dialog that simulates the basic functionality of the System Tray
 * for systems that don't provided a real one to bind to
 */
public class TaskBarTrayIcon extends BasicDialog implements Themeable, Trayable {
    private JLabel trayLabel;
    IconCache.Icon lastIcon;
    ActionListener quitAction;

    public TaskBarTrayIcon() {
        super("...", IconCache.getInstance());
        initComponents();
    }

    @Override
    public void setJPopupMenu(JPopupMenu popup) {
        // Add a menu to the Task Bar if the system supports it
        setTaskBarMenu(popup);

        // Assume the last item in the menu is "Exit", stash it for our "Quit" button
        Component comp = popup.getComponent(popup.getComponents().length - 1);
        if(comp instanceof JMenuItem item && item.getActionListeners().length > 0) {
            addPanelButton("Quit", IconCache.Icon.EXIT_ICON, KeyEvent.VK_Q).addActionListener(item.getActionListeners()[0]);
        }
        
        // Most systems don't support Task Bar menus, attach to a JLabel as well
        popup.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {}
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
                trayLabel.setOpaque(false);
                trayLabel.repaint();
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {}
        });
        trayLabel.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                trayLabel.setOpaque(true);
                trayLabel.repaint();
                if(!popup.isVisible()) {
                    popup.show(e.getComponent(), e.getX(), e.getY());
                }
            }
        });
    }

    /**
     * Create a non-closable, minimized dialog with a system-tray-like JLabel that will allow interaction with
     * the popup menu.
     */
    private void initComponents() {
        trayLabel = new JLabel(String.format("%s %s", Constants.ABOUT_TITLE, Constants.VERSION));
        trayLabel.setBackground(UIManager.getColor("MenuItem.selectionBackground"));
        trayLabel.setOpaque(false);
        trayLabel.setBorder(new EmptyBorder(10, 10, 10, 10));
        setContent(trayLabel, false);

        // Only allow minimizing, never closing
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                TaskBarTrayIcon.this.setExtendedState(JFrame.ICONIFIED);
            }
        });

        setResizable(false);
        pack();
        setLocationRelativeTo(null);    // center on main display
        setState(JFrame.ICONIFIED);     // minimize on initial showing
    }
    
    @Override
    public void setToolTip(String tooltip) {
        setTitle(tooltip);
    }

    @Override
    public void displayMessage(String caption, String text, TrayIcon.MessageType messageType) {
        // TODO: Display messages to the UI
        DummyTrayIcon.message(caption, text, messageType); // send to logs
    }

    @Override
    public boolean attach() {
        super.setVisible(true);
        setExtendedState(JFrame.ICONIFIED);
        return true;
    }

    @Override
    public void setVisible(boolean b) {
        // Prevent closing if persistent mode is enabled
        if(!b) {
            setExtendedState(JFrame.ICONIFIED);
        } else {
            super.setVisible(true);
            setExtendedState(JFrame.NORMAL);
        }
    }

    @Override
    public void refresh() {
        if(lastIcon != null) {
            setIcon(lastIcon);
        }
        ThemeUtilities.refreshAll(this);
    }

    @Override
    public void setIcon(IconCache.Icon icon) {
        this.lastIcon = icon;
        Pair<IconCache.Icon, IconCache.Icon> icons = switch(icon) { /* trayLabel icon, TaskBar icon */
            case TRAY_LOADING, TRAY_LOADING_COLOR -> Pair.of(TRAY_LOADING, TRAY_LOADING_COLOR);
            case TASK_BAR_ICON, TRAY_READY, TRAY_READY_COLOR -> Pair.of(TRAY_READY, TRAY_READY_COLOR);
            default -> Pair.of(CANCEL_ICON, CANCEL_ICON);
        };

        // Set the JLabel
        trayLabel.setIcon(IconCache.getInstance().getIcon(icons.getLeft(), SystemUtilities.isDarkDesktop()));

        // Set Task Bar
        setIconImages(IconCache.getInstance().getImages(icons.getRight()));
        setTaskBarIcon(IconCache.getInstance().getImage(icons.getRight(), getTraySize(), false));
        
        trayLabel.repaint();
        pack();
    }

    /**
     * Attaches our menu to the taskbar.  This would *normally* solve our problem of a missing
     * System Tray for systems that either don't support it or don't have it activated, but sadly
     * support seems to be limited to macOS.
     */
    @SuppressWarnings("UnusedReturnValue")
    private boolean setTaskBarMenu(JPopupMenu popup) {
        if (Taskbar.isTaskbarSupported()) {
            Taskbar taskbar = Taskbar.getTaskbar();
            if(taskbar.isSupported(Taskbar.Feature.MENU)) {
                taskbar.setMenu(AwtMenuItemWrapper.wrapAll(popup));
                return true;
            }
        }
        return false;
    }
    
    private void setTaskBarIcon(Image image) {
        if (Taskbar.isTaskbarSupported()) {
            Taskbar taskbar = Taskbar.getTaskbar();
            if (taskbar.isSupported(Taskbar.Feature.ICON_IMAGE)) {
                taskbar.setIconImage(image);
            }
        }
    }

    /**
     * We don't know the actual size of the task bar icon and the OS will scale it down, so return the max size we offer
     */
    @Override
    public Dimension getTraySize() {
        return new Dimension(TASK_BAR.getMaxSize(), TASK_BAR.getMaxSize());
    }
}