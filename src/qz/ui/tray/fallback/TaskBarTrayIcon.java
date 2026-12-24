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
import java.awt.*;
import java.awt.event.*;

import static qz.ui.component.iconcache.Type.*;
import static qz.ui.component.IconCache.Icon.*;

/**
 * A dialog that simulates the basic functionality of the System Tray
 * for systems that don't provided a real one to bind to
 */
public class TaskBarTrayIcon extends BasicDialog implements Themeable, Trayable {
    IconCache.Icon lastIcon;
    JMenu trayMenu;

    public TaskBarTrayIcon() {
        super("...", IconCache.getInstance());
        initComponents();
    }

    @Override
    public void setJPopupMenu(JPopupMenu popup) {
        // Add a menu to the Task Bar if the system supports it
        setTaskBarMenu(popup);
        
        for(Component item: popup.getComponents()) {
            trayMenu.add(item);
        }
        revalidate();
    }

    /**
     * Create a non-closable, minimized dialog with a system-tray-like JLabel that will allow interaction with
     * the popup menu.
     */
    private void initComponents() {
        JPanel menuPanel = new JPanel();
        JMenuBar menuBar = new JMenuBar();
        menuPanel.setBorder(BorderFactory.createEmptyBorder(0, 0, Constants.BORDER_PADDING, 0)); // mimics BasicDialog
        menuBar.setToolTipText(Constants.ABOUT_TITLE);
        trayMenu = new JMenu();
        menuBar.add(trayMenu);
        menuPanel.add(menuBar);
        trayMenu.setToolTipText(Constants.VERSION.toString());
        ToolTipManager.sharedInstance().registerComponent(trayMenu);

        JPanel headerPanel = new JPanel();
        headerPanel.setLayout(new BoxLayout(headerPanel, BoxLayout.PAGE_AXIS));
        headerPanel.add(menuPanel);
        headerPanel.add(new JSeparator());
        
        setHeader(headerPanel).setBorder(BorderFactory.createEmptyBorder());
        JPanel content = new JPanel();
        content.setVisible(false);
        setContent(content, true);
        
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
        trayMenu.setToolTipText(tooltip);
    }

    @Override
    public void displayMessage(String caption, String text, TrayIcon.MessageType messageType) {
        JOptionPane.showMessageDialog(this, text, caption, switch(messageType) {
            case INFO -> JOptionPane.INFORMATION_MESSAGE;
            case WARNING -> JOptionPane.WARNING_MESSAGE;
            case ERROR -> JOptionPane.ERROR_MESSAGE;
            default -> JOptionPane.PLAIN_MESSAGE;
        });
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

        // Set the JMenu icon
        trayMenu.setIcon(IconCache.getInstance().getIcon(icons.getLeft(), SystemUtilities.isDarkDesktop()));

        // Set Task Bar
        setIconImages(IconCache.getInstance().getImages(icons.getRight()));
        setTaskBarIcon(IconCache.getInstance().getImage(icons.getRight(), new Dimension(TASK_BAR.getMaxHeight(), TASK_BAR.getMaxHeight()), false));
        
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
                PopupMenu menu = AwtMenuItemWrapper.wrapAll(popup);
                if(menu.getItemCount() > 0) {
                    // Assume there's already a "Quit" available
                    menu.remove(menu.getItemCount() - 1);
                }
                taskbar.setMenu(menu);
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


    @Override
    public void dispose() {
        setVisible(false);
        super.dispose();
    }
}