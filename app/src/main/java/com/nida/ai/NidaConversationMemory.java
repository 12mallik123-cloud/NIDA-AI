package com.nida.ai;

import android.content.Context;
import android.content.SharedPreferences;

/** Small, private on-device context for short follow-ups and repeat commands. */
public final class NidaConversationMemory {
    private static final String PREFS = "nida_agent_memory";
    private static final String LAST_COMMAND = "last_command";
    private static final String LAST_APP = "last_app";

    private NidaConversationMemory() { }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void rememberCommand(Context context, String command) {
        if (command != null && !command.trim().isEmpty()) {
            prefs(context).edit().putString(LAST_COMMAND, command.trim()).apply();
        }
    }

    public static String lastCommand(Context context) {
        return prefs(context).getString(LAST_COMMAND, "");
    }

    public static void rememberApp(Context context, String app) {
        if (app != null && !app.trim().isEmpty()) {
            prefs(context).edit().putString(LAST_APP, app.trim()).apply();
        }
    }

    public static String lastApp(Context context) {
        return prefs(context).getString(LAST_APP, "");
    }

    public static void clear(Context context) {
        prefs(context).edit().clear().apply();
    }
}
