package com.lery.common01;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import androidx.appcompat.app.AlertDialog;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private static final String[] FILTER_LABELS = {"전체", "미확인", "확인", "회수 완료", "오탐"};
    private static final String[] FILTER_STATUSES = {"", "PENDING", "CONFIRMED", "RECOVERED", "FALSE_POSITIVE"};

    TextView textView;
    String site_url = BuildConfig.SERVER_URL;
    String token;

    RecyclerView recyclerView;
    String selectedStatus = "";
    NewItemPoller poller;

    LoadItemsTask taskDownload;
    CuploadImage taskUpload;

    private final ActivityResultLauncher<String> notificationPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {});

    private final ActivityResultLauncher<PickVisualMediaRequest> imagePicker = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(),
            uri -> {
                if (uri != null) {
                    taskUpload = new CuploadImage();
                    taskUpload.execute(uri);
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        token = AppPrefs.token(this);
        if (token == null) {
            LoginActivity.restart(this);
            return;
        }
        setContentView(R.layout.activity_main);

        textView = findViewById(R.id.textView);
        recyclerView = findViewById(R.id.recyclerView);

        Spinner statusFilter = findViewById(R.id.statusFilter);
        statusFilter.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, FILTER_LABELS));
        statusFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (!FILTER_STATUSES[position].equals(selectedStatus)) {
                    selectedStatus = FILTER_STATUSES[position];
                    onClickDownload(null);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        poller = new NewItemPoller(this, new NewItemPoller.Listener() {
            @Override
            public void onNewItems() {
                if (!isFinishing() && !isDestroyed()) onClickDownload(null);
            }

            @Override
            public void onUnauthorized() {
                if (!isFinishing() && !isDestroyed()) LoginActivity.restart(MainActivity.this);
            }
        });

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (token == null) return;
        onClickDownload(null);
        poller.start();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (poller != null) poller.stop();
    }

    public void onClickLogout(View v) {
        LoginActivity.restart(this);
    }

    public void onClickInterestSettings(View v) {
        new InterestTask(null).execute();
    }

    private class InterestTask extends AsyncTask<Void, Void, JSONObject> {
        private final JSONArray labels;
        private String error;

        InterestTask(JSONArray labels) { this.labels = labels; }

        @Override
        protected JSONObject doInBackground(Void... ignored) {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(site_url + "/api_root/InterestSettings/" + (labels == null ? "" : "save/")).openConnection();
                conn.setRequestProperty("Authorization", "Token " + token);
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                if (labels != null) {
                    conn.setRequestMethod("PUT");
                    conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                    conn.setDoOutput(true);
                    byte[] body = new JSONObject().put("labels", labels).toString().getBytes(StandardCharsets.UTF_8);
                    try (OutputStream output = conn.getOutputStream()) { output.write(body); }
                }
                int status = conn.getResponseCode();
                if (status < 200 || status >= 300) throw new IOException("HTTP " + status);
                return new JSONObject(readResponse(conn.getInputStream()));
            } catch (Exception e) {
                error = e.getMessage();
                return null;
            } finally { if (conn != null) conn.disconnect(); }
        }

        @Override
        protected void onPostExecute(JSONObject result) {
            if (isFinishing() || isDestroyed()) return;
            if (result == null) {
                Toast.makeText(MainActivity.this, "설정 실패: " + error, Toast.LENGTH_LONG).show();
                return;
            }
            if (labels != null) {
                Toast.makeText(MainActivity.this, "관심 항목 저장 완료", Toast.LENGTH_SHORT).show();
                return;
            }
            JSONArray saved = result.optJSONArray("labels");
            StringBuilder value = new StringBuilder();
            if (saved != null) for (int i = 0; i < saved.length(); i++) {
                if (i > 0) value.append(", ");
                value.append(saved.optString(i));
            }
            EditText input = new EditText(MainActivity.this);
            input.setText(value.toString());
            input.setHint("예: person, car, dog");
            new AlertDialog.Builder(MainActivity.this)
                    .setTitle("관심 항목 설정")
                    .setMessage("모델의 항목 이름을 쉼표로 구분하세요. 비워두면 업로드하지 않습니다.")
                    .setView(input)
                    .setNegativeButton("취소", null)
                    .setPositiveButton("저장", (dialog, which) -> {
                        JSONArray selected = new JSONArray();
                        for (String label : input.getText().toString().split(",")) {
                            if (!label.trim().isEmpty()) selected.put(label.trim());
                        }
                        new InterestTask(selected).execute();
                    }).show();
        }
    }

    public void onClickDownload(View v) {
        if(taskDownload != null && taskDownload.getStatus() == AsyncTask.Status.RUNNING) {
            taskDownload.cancel(true);
        }

        taskDownload = new LoadItemsTask(selectedStatus);
        taskDownload.execute();
        textView.setText("불러오는 중...");
    }

    public void onClickUpload(View v) {
        if (taskUpload != null && taskUpload.getStatus() == AsyncTask.Status.RUNNING) {
            Toast.makeText(this, "업로드 중입니다.", Toast.LENGTH_SHORT).show();
            return;
        }
        imagePicker.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build());
    }

    private class LoadItemsTask extends AsyncTask<Void, Void, List<UnattendedItem>> {
        private final String status;
        private final List<Bitmap> thumbnails = new ArrayList<>();
        private boolean unauthorized;
        private String error;

        LoadItemsTask(String status) {
            this.status = status;
        }

        @Override
        protected List<UnattendedItem> doInBackground(Void... ignored) {
            String path = "/api_root/UnattendedItem/" + (status.isEmpty() ? "" : "?status=" + status);
            try {
                List<UnattendedItem> items = UnattendedItem.fromPage(ApiClient.request("GET", path, token, null));
                for (UnattendedItem item : items) {
                    thumbnails.add(loadThumbnail(item));
                }
                return items;
            } catch (ApiClient.ApiException e) {
                unauthorized = e.status == 401;
                error = e.getMessage();
            } catch (Exception e) {
                error = e.getMessage();
            }
            return null;
        }

        private Bitmap loadThumbnail(UnattendedItem item) {
            if (item.imageUrl == null) return null;
            try {
                return ApiClient.downloadBitmap(item.imageUrl);
            } catch (IOException e) {
                return null;
            }
        }

        @Override
        protected void onPostExecute(List<UnattendedItem> items) {
            if (isFinishing() || isDestroyed()) return;
            if (unauthorized) {
                LoginActivity.restart(MainActivity.this);
                return;
            }
            if (items == null) {
                textView.setText("불러오기 실패: " + error);
                return;
            }
            recyclerView.setAdapter(new UnattendedItemAdapter(items, thumbnails, item -> {
                Intent intent = new Intent(MainActivity.this, ItemDetailActivity.class);
                intent.putExtra(ItemDetailActivity.EXTRA_ITEM_ID, item.id);
                startActivity(intent);
            }));
            textView.setText("방치 물품 " + items.size() + "건");
        }
    }

    private String readResponse(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            StringBuilder result = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                result.append(line).append('\n');
            }
            return result.toString();
        }
    }

    private class CuploadImage extends AsyncTask<Uri, Void, Boolean> {
        private String errorMessage = "";

        @Override
        protected Boolean doInBackground(Uri... uris) {
            HttpURLConnection conn = null;
            try {
                Uri uri = uris[0];
                String boundary = "PhotoViewer-" + System.currentTimeMillis();
                String fileName = "upload_image";
                try (Cursor cursor = getContentResolver().query(
                        uri, null, null, null, null)) {
                    if (cursor != null && cursor.moveToFirst()) {
                        int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                        if (index >= 0) {
                            String name = cursor.getString(index);
                            if (name != null && !name.isEmpty()) {
                                fileName = name;
                            }
                        }
                    }
                }
                fileName = fileName
                        .replace("\r", "_")
                        .replace("\n", "_")
                        .replace("\"", "_")
                        .replace("\\", "_");
                String mimeType = getContentResolver().getType(uri);
                if (mimeType == null) {
                    mimeType = "application/octet-stream";
                }

                // 서버에 보낼 글과 이미지 정보
                String data = "";
                data += "--" + boundary + "\r\n"
                        + "Content-Disposition: form-data; name=\"author\"\r\n"
                        + "\r\n"
                        + "1\r\n"; // 작성자 번호
                data += "--" + boundary + "\r\n"
                        + "Content-Disposition: form-data; name=\"title\"\r\n"
                        + "\r\n"
                        + fileName + "\r\n";
                data += "--" + boundary + "\r\n"
                        + "Content-Disposition: form-data; name=\"text\"\r\n"
                        + "\r\n"
                        + "안드로이드에서 업로드한 이미지입니다.\r\n";
                data += "--" + boundary + "\r\n"
                        + "Content-Disposition: form-data; name=\"image\"; "
                        + "filename=\"" + fileName + "\"\r\n"
                        + "Content-Type: " + mimeType + "\r\n"
                        + "\r\n";

                byte[] start = data.getBytes(StandardCharsets.UTF_8);
                byte[] end = ("\r\n--" + boundary + "--\r\n")
                        .getBytes(StandardCharsets.UTF_8);

                // 보내기 전에 이미지 크기 세기
                long imageSize = 0;
                byte[] buffer = new byte[1024];
                try (InputStream input = getContentResolver().openInputStream(uri)) {
                    if (input == null) {
                        throw new IOException("선택한 이미지를 열 수 없습니다.");
                    }
                    int length;
                    while ((length = input.read(buffer)) != -1) {
                        imageSize += length;
                    }
                }

                conn = (HttpURLConnection) new URL(site_url + "/api_root/Post/")
                        .openConnection();
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(30000);
                conn.setFixedLengthStreamingMode(start.length + imageSize + end.length);
                conn.setRequestProperty("Authorization", "Token " + token);
                conn.setRequestProperty("Content-Type",
                        "multipart/form-data; boundary=" + boundary);

                try (InputStream input = getContentResolver().openInputStream(uri);
                     OutputStream output = conn.getOutputStream()) {
                    if (input == null) {
                        throw new IOException("선택한 이미지를 열 수 없습니다.");
                    }
                    output.write(start);

                    // 이미지를 조금씩 읽어서 보내기
                    int length;
                    while ((length = input.read(buffer)) != -1) {
                        output.write(buffer, 0, length);
                    }
                    output.write(end);
                }

                int status = conn.getResponseCode();
                boolean success = status >= 200 && status < 300;
                String response = readResponse(success
                        ? conn.getInputStream() : conn.getErrorStream());
                if (!success) {
                    errorMessage = "HTTP " + status + "\n" + response;
                }
                return success;
            } catch (Exception e) {
                errorMessage = e.getMessage();
                return false;
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }

        @Override
        protected void onPostExecute(Boolean success) {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            findViewById(R.id.btn_save).setEnabled(true);
            if (success) {
                Toast.makeText(MainActivity.this, "업로드 완료!", Toast.LENGTH_SHORT).show();
                onClickDownload(null);
            } else {
                textView.setText("업로드 실패: " + errorMessage);
            }
        }
    }
}
