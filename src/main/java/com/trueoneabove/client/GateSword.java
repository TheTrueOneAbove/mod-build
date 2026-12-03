package com.trueoneabove.client;

/**
 * The Gate's sword: our own 16x16 pixel art of a light-gold sword, tip at the top right, grip at the bottom left
 * (like an item in the inventory). The sprite in gate.png is drawn from these same rows; the swords near the camera
 * and the giant sword are built from them as real one-pixel-thick models, the way Minecraft draws a held item.
 */
final class GateSword {
    private GateSword() {}

    static final String[] ART = {
            "..............oo",
            ".............owo",
            "...........owhlo",
            "..........owhlmo",
            ".........owhlmo.",
            "........owhlmo..",
            "....oo.owhlmo...",
            "...oskowhlmo....",
            "....oskhlmo.....",
            ".....oskmo......",
            "....ogGsko......",
            "..oogGoosko.....",
            ".okgGo..oo......",
            "okkso...........",
            ".osso...........",
            "..oo............",
    };

    /** Each pixel's colour (0xRRGGBB), -1 where empty, and its letter. */
    static final int[] RGB = new int[256];
    static final char[] CH = new char[256];
    /** The outline faces of the extruded model: pixel x, pixel y, side (0: +x, 1: -x, 2: up (-y), 3: down (+y)). */
    static final int[] EDGES;
    static final int EDGE_COUNT;

    static boolean solid(int x, int y) { return x >= 0 && y >= 0 && x < 16 && y < 16 && RGB[y * 16 + x] >= 0; }

    private static int colour(char c) {
        return switch (c) {
            case 'o' -> 0x9A7624; // outline
            case 'w' -> 0xFFFFF6; // the bright edge
            case 'h' -> 0xFFF7D2;
            case 'l' -> 0xFAE89C;
            case 'm' -> 0xECCC6C;
            case 's' -> 0xD2A640; // gold in shade
            case 'k' -> 0xFDEEB4; // gold in light
            case 'g' -> 0x865E26; // the grip
            case 'G' -> 0xAE803A;
            default -> -1;
        };
    }

    static {
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                char c = ART[y].charAt(x);
                CH[y * 16 + x] = c;
                RGB[y * 16 + x] = c == '.' ? -1 : colour(c);
            }
        }
        int[] tmp = new int[256 * 4 * 3];
        int n = 0;
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if (!solid(x, y)) continue;
                if (!solid(x + 1, y)) { tmp[n * 3] = x; tmp[n * 3 + 1] = y; tmp[n * 3 + 2] = 0; n++; }
                if (!solid(x - 1, y)) { tmp[n * 3] = x; tmp[n * 3 + 1] = y; tmp[n * 3 + 2] = 1; n++; }
                if (!solid(x, y - 1)) { tmp[n * 3] = x; tmp[n * 3 + 1] = y; tmp[n * 3 + 2] = 2; n++; }
                if (!solid(x, y + 1)) { tmp[n * 3] = x; tmp[n * 3 + 1] = y; tmp[n * 3 + 2] = 3; n++; }
            }
        }
        EDGE_COUNT = n;
        EDGES = java.util.Arrays.copyOf(tmp, n * 3);
    }
}
