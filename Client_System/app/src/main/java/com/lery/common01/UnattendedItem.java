package com.lery.common01;

import android.graphics.Color;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

final class UnattendedItem {
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    final long id;
    final String itemLabel;
    final String location;
    final String firstSeenAt;
    final int unattendedSeconds;
    final String status;
    final String statusUpdatedAt;
    final String imageUrl;

    private UnattendedItem(JSONObject json) throws JSONException {
        id = json.getLong("id");
        itemLabel = json.getString("item_label");
        location = json.getString("location");
        firstSeenAt = json.getString("first_seen_at");
        unattendedSeconds = json.getInt("unattended_seconds");
        status = json.getString("status");
        statusUpdatedAt = json.isNull("status_updated_at") ? null : json.getString("status_updated_at");
        imageUrl = json.isNull("image_url") ? null : json.getString("image_url");
    }

    static UnattendedItem from(JSONObject json) throws JSONException {
        return new UnattendedItem(json);
    }

    static List<UnattendedItem> fromPage(JSONObject page) throws JSONException {
        JSONArray results = page.getJSONArray("results");
        List<UnattendedItem> items = new ArrayList<>();
        for (int i = 0; i < results.length(); i++) {
            items.add(from(results.getJSONObject(i)));
        }
        return items;
    }

    String title() {
        return "[" + location + "] " + itemLabel;
    }

    String unattendedText() {
        return (unattendedSeconds / 60) + "분 " + (unattendedSeconds % 60) + "초";
    }

    static String formatTime(String isoTime) {
        if (isoTime == null) {
            return "-";
        }
        return OffsetDateTime.parse(isoTime).atZoneSameInstant(ZoneId.systemDefault()).format(TIME_FORMAT);
    }

    static String statusLabel(String status) {
        switch (status) {
            case "PENDING": return "미확인";
            case "CONFIRMED": return "확인";
            case "RECOVERED": return "회수 완료";
            case "FALSE_POSITIVE": return "오탐";
            default: return status;
        }
    }

    static int statusColor(String status) {
        switch (status) {
            case "PENDING": return Color.parseColor("#D9534F");
            case "CONFIRMED": return Color.parseColor("#F0AD4E");
            case "RECOVERED": return Color.parseColor("#5CB85C");
            default: return Color.parseColor("#777777");
        }
    }
}
