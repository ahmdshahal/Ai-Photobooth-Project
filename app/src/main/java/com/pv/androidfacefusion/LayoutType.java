package com.pv.androidfacefusion;

/** Photo layouts (strips, magazine, newspaper...) and how many photos each one needs. */
public enum LayoutType {
    NONE (1),
    NEWSPAPER (1),
    MAGAZINE (1),
    LAYOUT_A (3),
    LAYOUT_B (3),
    LAYOUT_C (3),
    LAYOUT_D (4),
    LAYOUT_E (4),
    LAYOUT_F (2),
    LAYOUT_G (2);/*,
    LAYOUT_H (2),
    LAYOUT_I (1),
    LAYOUT_J (4),
    LAYOUT_K (3),
    LAYOUT_L (3),
    LAYOUT_M (2),
    LAYOUT_N (4),
    LAYOUT_O (2);*/

    private final int requiredPhotos;

    LayoutType(int requiredPhotos) {
        this.requiredPhotos = requiredPhotos;
    }

    public int getRequiredPhotos() {
        return requiredPhotos;
    }
}