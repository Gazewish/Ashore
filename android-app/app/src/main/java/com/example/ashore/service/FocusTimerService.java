package com.example.ashore.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.example.ashore.MainActivity;
import com.example.ashore.R;

/**
 * 专注前台保活服务：
 * 在专注计时进行时常驻低打扰通知栏，展示当前科目与剩余倒计时，防止切后台/锁屏时被系统回收。
 */
public class FocusTimerService extends Service {

    private static final String CHANNEL_ID = "ashore_focus_channel";
    private static final int NOTIFICATION_ID = 10086;

    public static final String ACTION_UPDATE = "com.example.ashore.action.FOCUS_UPDATE";
    public static final String ACTION_STOP = "com.example.ashore.action.FOCUS_STOP";
    public static final String EXTRA_SUBJECT = "subject";
    public static final String EXTRA_TIME = "time";
    public static final String EXTRA_PAUSED = "paused";

    public static void update(Context context, String subject, String timeText, boolean paused) {
        try {
            Intent intent = new Intent(context, FocusTimerService.class);
            intent.setAction(ACTION_UPDATE);
            intent.putExtra(EXTRA_SUBJECT, subject);
            intent.putExtra(EXTRA_TIME, timeText);
            intent.putExtra(EXTRA_PAUSED, paused);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Exception ignored) {
            // 未授权通知或系统限制时静默降级，不影响专注计时本身
        }
    }

    public static void stop(Context context) {
        try {
            Intent intent = new Intent(context, FocusTimerService.class);
            intent.setAction(ACTION_STOP);
            context.stopService(intent);
        } catch (Exception ignored) {
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || ACTION_STOP.equals(intent.getAction())) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }

        ensureChannel();
        String subject = intent.getStringExtra(EXTRA_SUBJECT);
        String timeText = intent.getStringExtra(EXTRA_TIME);
        boolean paused = intent.getBooleanExtra(EXTRA_PAUSED, false);

        Intent openApp = new Intent(this, MainActivity.class);
        openApp.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
                this, 0, openApp,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title = (paused ? "已暂停 · " : "专注中 · ") + (subject == null ? "考研复习" : subject);
        String content = "剩余时间 " + (timeText == null ? "--:--" : timeText) + " · 点击返回研岸";

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(content)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setContentIntent(pi)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
        } catch (Exception e) {
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID, "专注倒计时保活", NotificationManager.IMPORTANCE_LOW);
                ch.setDescription("专注计时期间在通知栏显示剩余时间");
                ch.setSound(null, null);
                ch.enableVibration(false);
                nm.createNotificationChannel(ch);
            }
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
