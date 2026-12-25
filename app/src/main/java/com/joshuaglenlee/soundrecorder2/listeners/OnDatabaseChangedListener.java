package com.joshuaglenlee.soundrecorder2.listeners;

/**
 * Listens for additions and renames in the recordings database.
 */
public interface OnDatabaseChangedListener {
    void onNewDatabaseEntryAdded();
    void onDatabaseEntryRenamed();
}
