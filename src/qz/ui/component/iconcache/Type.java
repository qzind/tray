package qz.ui.component.iconcache;

import qz.utils.SystemUtilities;

import java.util.Arrays;

public enum Type {
    SYSTEM_TRAY(16, 20, 24, 32, 40, 48, 256),
    TASK_BAR(16, 20, 24, 32, 40, 48, 256),
    DIALOG(45),
    LOGO(260),
    MENU(16);

    final int[] heights;
    final int maxHeight;

    Type(int ... heights) {
        this.heights = heights;
        this.maxHeight = Arrays.stream(heights).max().orElse(-1);
    }
    
    public int getMaxHeight() { return maxHeight; }

    public int[] getHeights() {
        return heights;
    }
    
    public float getPadding() {
        // Handle OS quirks, such as undocumented 25% padding for macOS system tray
        if(SystemUtilities.isMac() && this == SYSTEM_TRAY) {
            return 0.25f;
        }
        return 0;
    }

    /**
     * Symmetrical icons types are always returned with a width that matches the height
     */
    public boolean isSymmetrical() {
        return switch(this) {
            case SYSTEM_TRAY, TASK_BAR -> true;
            default -> false;
        };
    }
}
