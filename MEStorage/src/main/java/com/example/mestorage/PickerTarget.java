package com.example.mestorage;

import org.bukkit.entity.Player;

/** Where a chosen item goes when the player picks one from the item picker. */
public interface PickerTarget {
    /** Whether the target slot already holds something. */
    boolean filled();

    void set(ItemKey key);

    void clear();

    /** Called after picking, clearing or pressing Back: reopen whatever screen the player came from. */
    void back(Player player);
}
