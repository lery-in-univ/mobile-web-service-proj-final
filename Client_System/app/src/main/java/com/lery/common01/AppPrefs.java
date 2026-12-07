package com.lery.common01;

import android.content.Context;
import android.content.SharedPreferences;

final class AppPrefs {
    private static final String NAME = "app";
    private static final String KEY_TOKEN = "token";
    private static final String KEY_LAST_SEEN_ITEM_ID = "last_seen_item_id";
    static final long NO_LAST_SEEN_ITEM_ID = -1;

    private AppPrefs() {}

    private static SharedPreferences of(Context context) {
        return context.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    static String token(Context context) {
        return of(context).getString(KEY_TOKEN, null);
    }

    static void saveToken(Context context, String token) {
        of(context).edit().putString(KEY_TOKEN, token).apply();
    }

    static long lastSeenItemId(Context context) {
        return of(context).getLong(KEY_LAST_SEEN_ITEM_ID, NO_LAST_SEEN_ITEM_ID);
    }

    static void saveLastSeenItemId(Context context, long id) {
        of(context).edit().putLong(KEY_LAST_SEEN_ITEM_ID, id).apply();
    }

    static void clear(Context context) {
        of(context).edit().clear().apply();
    }
}
