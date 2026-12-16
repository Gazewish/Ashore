package com.example.ashore.service;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import com.example.ashore.MainActivity;
import com.example.ashore.R;
import com.example.ashore.logic.DogCompanionManager;

/**
 * 定时督学提醒广播接收器：
 * 1. 推送含“距考研倒计时天数 + 今日未完成待办 + 最新便签”的通知；
 * 2. 若在局域网内已连接桌面机器小狗，同步触发摇摆 + 呼吸灯提醒。
 */
public class DogReminderReceiver extends BroadcastReceiver {

    public static final String CHANNEL_ID = "ashore_dog_study_reminder";
    private static final int NOTIF_ID = 8088;

    @Override
    public void onReceive(Context context, Intent intent) {
        postReminderNow(context);
    }

    public static void postReminderNow(Context context) {
        DogCompanionManager manager = new DogCompanionManager(context);
        DogCompanionManager.StudyBriefing briefing = manager.buildStudyBriefing();

        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID, "小岸桌宠考研督学提醒", NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("定时播报考研倒计时、未完成学习待办与便签提醒");
                nm.createNotificationChannel(ch);
            }

            Intent launch = new Intent(context, MainActivity.class);
            launch.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(
                    context, 1001, launch,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            String title = "🐾 小岸桌宠提醒 · " + briefing.examLabel + " " + briefing.daysLeft + " 天";
            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(title)
                    .setContentText(briefing.notificationBody)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(briefing.spokenScript))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(pi);

            try {
                nm.notify(NOTIF_ID, builder.build());
            } catch (SecurityException ignored) {
                // Android 13+ 未授予通知权限时静默降级，仅执行桌宠联动
            }
        }

        // 同步联动桌面小狗摇摆 + 开启呼吸灯
        manager.onReminderTriggered(briefing, null);
    }
}
