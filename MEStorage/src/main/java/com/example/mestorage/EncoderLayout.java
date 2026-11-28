package com.example.mestorage;

import org.bukkit.entity.Player;

/**
 * Where the encoder's slots are. GRID is the familiar 3x3 picture; LINEAR is a plain labelled strip for
 * clients that don't draw container slots in a 9-wide grid (Bedrock), where every slot says what it is
 * in its own name instead of by where it sits.
 */
public record EncoderLayout(boolean labelled, int size, int[] grid, int[] out, int mode, int arrow, int clear, int encode) {

    public static final EncoderLayout GRID = new EncoderLayout(false, 54,
            new int[] {10, 11, 12, 19, 20, 21, 28, 29, 30}, new int[] {23, 24, 25}, 4, 22, 45, 49);

    public static final EncoderLayout LINEAR = new EncoderLayout(true, 27,
            new int[] {3, 4, 5, 6, 7, 8, 9, 10, 11}, new int[] {13, 14, 15}, 0, 12, 1, 2);

    public static EncoderLayout forPlayer(Player player) {
        String setting = Settings.encoderLayout;
        if (setting.equals("linear")) return LINEAR;
        if (setting.equals("grid")) return GRID;
        return Bedrock.is(player) ? LINEAR : GRID;
    }
}
