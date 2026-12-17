package qz.ui.component.iconcache;

import java.util.Arrays;

public enum Type {
    SYSTEM_TRAY(16, 20, 24, 26, 32, 40, 48, 256),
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

    public int[] getSizes() {
        return sizes;
    }
}
