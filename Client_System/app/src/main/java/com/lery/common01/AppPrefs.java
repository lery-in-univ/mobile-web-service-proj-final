package com.lery.common01;

import android.content.Context;
import android.content.SharedPreferences;

final class AppPrefs {
    private static final String NAME = "app";
    private static final String KEY_TOKEN = "token";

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

    static void clear(Context context) {
        of(context).edit().clear().apply();
    }
}
