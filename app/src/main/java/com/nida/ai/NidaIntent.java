package com.nida.ai;

/** Structured intent produced by NIDA's offline agent parser. */
public final class NidaIntent {
    public enum Type {
        OPEN_APP,
        VOLUME_UP, VOLUME_DOWN, VOLUME_SET, MUTE, UNMUTE,
        MEDIA_PLAY, MEDIA_PAUSE, MEDIA_NEXT, MEDIA_PREVIOUS,
        GO_BACK, GO_HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS,
        SCROLL_UP, SCROLL_DOWN, TAP_TEXT, TYPE_TEXT, READ_SCREEN,
        OPEN_SETTINGS, OPEN_WIFI_SETTINGS, OPEN_BLUETOOTH_SETTINGS,
        OPEN_DISPLAY_SETTINGS, OPEN_SOUND_SETTINGS,
        SET_ALARM, SET_TIMER,
        SCREENSHOT, LOCK_SCREEN, POWER_MENU,
        GET_TIME, GET_DATE, GET_BATTERY,
        SEARCH_WEB, SEARCH_YOUTUBE,
        REPEAT_LAST, HELP, UNKNOWN
    }

    public final Type type;
    public final String value;
    public final int number;
    public final int hour;
    public final int minute;

    public NidaIntent(Type type) {
        this(type, "", 0, -1, -1);
    }

    public NidaIntent(Type type, String value) {
        this(type, value, 0, -1, -1);
    }

    public NidaIntent(Type type, String value, int number) {
        this(type, value, number, -1, -1);
    }

    public NidaIntent(Type type, String value, int number, int hour, int minute) {
        this.type = type;
        this.value = value == null ? "" : value.trim();
        this.number = number;
        this.hour = hour;
        this.minute = minute;
    }
}
