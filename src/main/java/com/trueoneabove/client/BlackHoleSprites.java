package com.trueoneabove.client;

/** Layout of textures/fx/blackhole.png (written by the script that ray-traced it: do not edit by hand). */
final class BlackHoleSprites {
    private BlackHoleSprites() {}

    /** Frames per row, the number of rows, and a frame's size in pixels. */
    static final int COLS = 9, ROWS = 8, FRAME = 160;
    /** Inclination (degrees from the disc's axis) of each set of frames; each set has PHASES rotation frames. */
    static final float[] INCL = {4.0f, 20.0f, 38.0f, 56.0f, 74.0f, 87.0f};
    static final int PHASES = 12;
    /** A frame spans +-HALF_R shadow radii. */
    static final float HALF_R = 4.61880f;
}
