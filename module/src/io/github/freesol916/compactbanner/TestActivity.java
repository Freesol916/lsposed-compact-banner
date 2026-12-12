package io.github.freesol916.compactbanner;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Bundle;

/** 仅用于自测：发一条高优先级通知，验证简洁横幅是否生效。 */
public class TestActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            String ch = "cb_test";
            NotificationChannel channel = new NotificationChannel(ch, "简洁横幅测试",
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setShowBadge(true);
            nm.createNotificationChannel(channel);
            Notification n = new Notification.Builder(this, ch)
                    .setSmallIcon(android.R.drawable.stat_notify_chat)
                    .setContentTitle("简洁横幅测试")
                    .setContentText("这条如果是小小一条，就说明全局简洁横幅生效了")
                    .setWhen(System.currentTimeMillis())
                    .setAutoCancel(true)
                    .build();
            nm.notify(1001, n);
        } catch (Throwable ignored) {
        }
        finish();
    }
}
