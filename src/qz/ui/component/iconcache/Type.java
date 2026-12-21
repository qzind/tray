package qz.ui.component.iconcache;

import java.util.Arrays;

public enum Type {
    SYSTEM_TRAY(16, 20, 24, 32, 40, 48, 256),
    TASK_BAR(16, 20, 24, 32, 40, 48, 256),
    DIALOG(45),
    LOGO(260),
    MENU(16);

    final int[] sizes;
    final int maxSize;

    Type(int ... sizes) {
        this.sizes = sizes;
        this.maxSize = Arrays.stream(sizes).max().orElse(-1);
    }
    
    public int getMaxSize() { return maxSize; }

    /**
     * Calculate the closest size to what was requested, preferring larger sizes
     */
    public int getClosestSize(int desired) {
        if (sizes.length == 1) {
            return sizes[0];
        }

        int idx = Arrays.binarySearch(sizes, desired);
        if (idx >= 0) {
            return (idx + 1 < sizes.length) ? sizes[idx + 1] : sizes[idx - 1];
        }

        int insertionPoint = -idx - 1;
        return (insertionPoint < sizes.length) ? sizes[insertionPoint] : sizes[insertionPoint - 1];
    }

    public int[] getSizes() {
        return sizes;
    }
}
