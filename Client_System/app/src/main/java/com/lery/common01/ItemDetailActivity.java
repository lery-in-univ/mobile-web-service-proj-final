package com.lery.common01;

import android.graphics.Bitmap;
import android.os.AsyncTask;
import android.os.Bundle;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONObject;

public class ItemDetailActivity extends AppCompatActivity {
    static final String EXTRA_ITEM_ID = "item_id";

    private TextView title, info, status, message;
    private ImageView image;
    private Button[] statusButtons;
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

        Button confirm = findViewById(R.id.confirmButton);
        Button recover = findViewById(R.id.recoverButton);
        Button falsePositive = findViewById(R.id.falsePositiveButton);
        statusButtons = new Button[]{confirm, recover, falsePositive};
        confirm.setOnClickListener(v -> changeStatus("CONFIRMED"));
        recover.setOnClickListener(v -> changeStatus("RECOVERED"));
        falsePositive.setOnClickListener(v -> changeStatus("FALSE_POSITIVE"));
        findViewById(R.id.itemDetailBack).setOnClickListener(v -> finish());

        new ItemTask(null).execute();
    }

    private void changeStatus(String newStatus) {
        setButtonsEnabled(false);
        message.setText("상태 변경 중...");
        new ItemTask(newStatus).execute();
    }

    private void setButtonsEnabled(boolean enabled) {
        for (Button button : statusButtons) {
            button.setEnabled(enabled);
        }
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
        private final String newStatus;
        private Bitmap bitmap;
        private boolean unauthorized;
        private String error;

        ItemTask(String newStatus) {
            this.newStatus = newStatus;
        }

        @Override
        protected UnattendedItem doInBackground(Void... ignored) {
            String token = AppPrefs.token(ItemDetailActivity.this);
            try {
                if (newStatus != null) {
                    JSONObject body = new JSONObject().put("status", newStatus);
                    return UnattendedItem.from(ApiClient.request("POST", detailPath + "status/", token, body));
                }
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
            setButtonsEnabled(true);
            if (item == null) {
                message.setText((newStatus == null ? "불러오기 실패: " : "상태 변경 실패: ") + error);
                return;
            }
            render(item);
            if (newStatus == null) {
                image.setImageBitmap(bitmap);
                message.setText("");
            } else {
                message.setText(UnattendedItem.statusLabel(item.status) + "(으)로 변경했습니다.");
            }
        }
    }
}
