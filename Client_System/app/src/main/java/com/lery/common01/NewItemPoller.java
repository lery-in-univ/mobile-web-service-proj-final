package com.lery.common01;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.AsyncTask;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

final class NewItemPoller {
    interface Listener {
        void onNewItems();

        void onUnauthorized();
    }

    private static final long POLL_INTERVAL_MS = 10_000;
    private static final String CHANNEL_ID = "unattended_items";

    private final Context context;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private PollTask runningTask;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (runningTask == null || runningTask.getStatus() == AsyncTask.Status.FINISHED) {
                runningTask = new PollTask();
                runningTask.execute();
            }
            handler.postDelayed(this, POLL_INTERVAL_MS);
        }
    };

    NewItemPoller(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "방치 물품 알림", NotificationManager.IMPORTANCE_HIGH);
        this.context.getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    void start() {
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    void stop() {
        handler.removeCallbacks(tick);
    }

    private void notifyItem(UnattendedItem item) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        Intent intent = new Intent(context, ItemDetailActivity.class)
                .putExtra(ItemDetailActivity.EXTRA_ITEM_ID, item.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context, (int) item.id, intent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(item.itemLabel + " 방치 감지")
                .setContentText(item.location + " · 방치 " + item.unattendedText())
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true);
        NotificationManagerCompat.from(context).notify((int) item.id, builder.build());
    }

    private class PollTask extends AsyncTask<Void, Void, List<UnattendedItem>> {
        private boolean unauthorized;

        @Override
        protected List<UnattendedItem> doInBackground(Void... ignored) {
            String token = AppPrefs.token(context);
            long lastSeenId = AppPrefs.lastSeenItemId(context);
            try {
                if (lastSeenId == AppPrefs.NO_LAST_SEEN_ITEM_ID) {
                    // 처음 실행할 때 이미 있던 이벤트로는 알림을 띄우지 않는다
                    List<UnattendedItem> latest = UnattendedItem.fromPage(
                            ApiClient.request("GET", "/api_root/UnattendedItem/", token, null));
                    AppPrefs.saveLastSeenItemId(context, latest.isEmpty() ? 0 : latest.get(0).id);
                    return new ArrayList<>();
                }

                List<UnattendedItem> newItems = UnattendedItem.fromPage(ApiClient.request(
                        "GET", "/api_root/UnattendedItem/?since_id=" + lastSeenId, token, null));
                if (!newItems.isEmpty()) {
                    AppPrefs.saveLastSeenItemId(context, newItems.get(newItems.size() - 1).id);
                }
                return newItems;
            } catch (ApiClient.ApiException e) {
                unauthorized = e.status == 401;
            } catch (Exception ignoredError) {
                // 연결 실패는 다음 주기에 다시 시도한다
            }
            return new ArrayList<>();
        }

        @Override
        protected void onPostExecute(List<UnattendedItem> newItems) {
            if (unauthorized) {
                listener.onUnauthorized();
                return;
            }
            for (UnattendedItem item : newItems) {
                notifyItem(item);
            }
            if (!newItems.isEmpty()) {
                listener.onNewItems();
            }
        }
    }
}
