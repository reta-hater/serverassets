package com.example.mestorage;

/** Per-player terminal settings that survive closing and reopening the terminal. */
public final class TerminalPrefs {
    public String search = "";
    public SortMode sort = SortMode.AMOUNT;
    /** Show craftable items (from patterns) instead of stored items. */
    public boolean craftable;
}
