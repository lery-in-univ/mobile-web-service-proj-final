package com.lery.common01;

import android.graphics.Bitmap;
import android.os.AsyncTask;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

public class ItemDetailActivity extends AppCompatActivity {
    static final String EXTRA_ITEM_ID = "item_id";

    private TextView title, info, status, message;
    private ImageView image;
    private String detailPath;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (AppPrefs.token(this) == null) {
            LoginActivity.restart(this);
            return;
        }
        setContentView(R.layout.activity_item_detail);

        title = findViewById(R.id.itemDetailTitle);
        info = findViewById(R.id.itemDetailInfo);
        status = findViewById(R.id.itemDetailStatus);
        message = findViewById(R.id.itemDetailMessage);
        image = findViewById(R.id.itemDetailImage);
        detailPath = "/api_root/UnattendedItem/" + getIntent().getLongExtra(EXTRA_ITEM_ID, 0) + "/";
        findViewById(R.id.itemDetailBack).setOnClickListener(v -> finish());

        new ItemTask().execute();
    }

    private void render(UnattendedItem item) {
        title.setText(item.title());
        info.setText("물품: " + item.itemLabel
                + "\n장소: " + item.location
                + "\n처음 발견: " + UnattendedItem.formatTime(item.firstSeenAt)
                + "\n방치 시간: " + item.unattendedText()
                + "\n상태 변경: " + UnattendedItem.formatTime(item.statusUpdatedAt));
        status.setText(UnattendedItem.statusLabel(item.status));
        status.setBackgroundColor(UnattendedItem.statusColor(item.status));
    }

    private class ItemTask extends AsyncTask<Void, Void, UnattendedItem> {
        private Bitmap bitmap;
        private boolean unauthorized;
        private String error;

        @Override
        protected UnattendedItem doInBackground(Void... ignored) {
            String token = AppPrefs.token(ItemDetailActivity.this);
            try {
                UnattendedItem item = UnattendedItem.from(ApiClient.request("GET", detailPath, token, null));
                if (item.imageUrl != null) {
                    bitmap = ApiClient.downloadBitmap(item.imageUrl);
                }
                return item;
            } catch (ApiClient.ApiException e) {
                unauthorized = e.status == 401;
                error = e.getMessage();
            } catch (Exception e) {
                error = e.getMessage();
            }
            return null;
        }

        @Override
        protected void onPostExecute(UnattendedItem item) {
            if (isFinishing() || isDestroyed()) return;
            if (unauthorized) {
                LoginActivity.restart(ItemDetailActivity.this);
                return;
            }
            if (item == null) {
                message.setText("불러오기 실패: " + error);
                return;
            }
            render(item);
            image.setImageBitmap(bitmap);
            message.setText("");
        }
    }
}
