package com.lery.common01;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class ApiClient {
    private ApiClient() {}

    static class ApiException extends IOException {
        final int status;

        ApiException(int status, String body) {
            super("HTTP " + status + (body.isEmpty() ? "" : " " + body.trim()));
            this.status = status;
        }
    }

    static JSONObject request(String method, String path, String token, JSONObject body)
            throws IOException, JSONException {
        HttpURLConnection conn = (HttpURLConnection) new URL(BuildConfig.SERVER_URL + path).openConnection();
        try {
            conn.setRequestMethod(method);
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestProperty("Accept", "application/json");
            if (token != null) {
                conn.setRequestProperty("Authorization", "Token " + token);
            }
            if (body != null) {
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                try (OutputStream output = conn.getOutputStream()) {
                    output.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
            }

            int status = conn.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new ApiException(status, read(conn.getErrorStream()));
            }
            return new JSONObject(read(conn.getInputStream()));
        } finally {
            conn.disconnect();
        }
    }

    static Bitmap downloadBitmap(String imageUrl) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(imageUrl).openConnection();
        try {
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(10000);
            try (InputStream input = conn.getInputStream()) {
                return BitmapFactory.decodeStream(input);
            }
        } finally {
            conn.disconnect();
        }
    }

    private static String read(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            StringBuilder result = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                result.append(line).append('\n');
            }
            return result.toString();
        }
    }
}
