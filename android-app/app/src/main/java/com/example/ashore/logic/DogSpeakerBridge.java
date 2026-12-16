package com.example.ashore.logic;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 小岸机械小狗三模式语音喇叭桥接器：
 * 1. 云端中继模式（121.199.31.164:18095）：手机直接发文本到 /api/speak，由云服务器 edge-tts 合成音频并推给实体小狗 3718 喇叭；
 * 2. 手机热点/局域网模式（IP:8088）：手机端离线 TTS 合成 WAV 并直推 /api/play_wav 给小狗 3718 喇叭；
 * 3. 模拟模式（或真机离线自动降级）：由手机喇叭清晰朗读，确保提问/分析后一定能听见小狗回复。
 */
public class DogSpeakerBridge {

    public interface SpeakerCallback {
        void onStatus(String statusText);
    }

    private static final ExecutorService UPLOAD_EXEC = Executors.newSingleThreadExecutor();

    private final Context appContext;
    private final DogCompanionManager dogManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Map<String, PendingHardwareJob> pendingJobs = new ConcurrentHashMap<>();

    private TextToSpeech tts;
    private volatile boolean ready = false;

    private static class PendingHardwareJob {
        final File wavFile;
        final String cleanText;
        final SpeakerCallback callback;

        PendingHardwareJob(File wavFile, String cleanText, SpeakerCallback callback) {
            this.wavFile = wavFile;
            this.cleanText = cleanText;
            this.callback = callback;
        }
    }

    public DogSpeakerBridge(Context context) {
        this.appContext = context.getApplicationContext();
        this.dogManager = new DogCompanionManager(appContext);
        initTts();
    }

    private void initTts() {
        tts = new TextToSpeech(appContext, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int r = tts.setLanguage(Locale.SIMPLIFIED_CHINESE);
                ready = (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED);
                tts.setPitch(1.08f);
                tts.setSpeechRate(1.04f);
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override
                    public void onStart(String utteranceId) {}

                    @Override
                    public void onDone(String utteranceId) {
                        PendingHardwareJob job = pendingJobs.remove(utteranceId);
                        if (job != null) {
                            streamWavToLanOrFallback(job);
                        }
                    }

                    @Override
                    public void onError(String utteranceId) {
                        PendingHardwareJob job = pendingJobs.remove(utteranceId);
                        if (job != null) {
                            cleanup(job.wavFile);
                            speakOnPhone(job.cleanText, "🔊 合成失败，已切回手机喇叭播报", job.callback);
                        }
                    }
                });
            }
        });
    }

    public void speak(String rawText, SpeakerCallback callback) {
        if (!dogManager.isTtsEnabled()) {
            notifyStatus(callback, "🔇 喇叭已静音");
            return;
        }
        String clean = sanitizeForSpeech(rawText);
        if (clean.isEmpty()) return;

        // 1. 模拟模式：直接手机模拟喇叭播报
        if (dogManager.isSimMode()) {
            speakOnPhone(clean, "🔊 模拟小狗喇叭播报中", callback);
            return;
        }

        // 2. 云端中继模式：发文本给阿里云 18095，由云端 edge-tts 合成并下发小狗 3718 喇叭
        if (dogManager.isCloudMode()) {
            notifyStatus(callback, "☁️ 正在由云端合成语音下发小狗喇叭…");
            UPLOAD_EXEC.execute(() -> {
                boolean ok = postCloudSpeak(dogManager.getBaseUrl() + "/api/speak", clean);
                if (ok) {
                    notifyStatus(callback, "🔊 已由阿里云推送至小狗 3718 喇叭播报");
                } else {
                    mainHandler.post(() -> speakOnPhone(
                            clean, "🔊 云端中继未连通，已自动由手机喇叭播报", callback));
                }
            });
            return;
        }

        // 3. 手机热点 / 局域网直连模式：本地合成 WAV 直推 ESP32:8088/api/play_wav
        if (!ready || tts == null) {
            notifyStatus(callback, "🔊 语音引擎准备中，请稍候");
            return;
        }
        String uid = "dog_hw_" + System.currentTimeMillis();
        File wav = new File(appContext.getCacheDir(), uid + ".wav");
        pendingJobs.put(uid, new PendingHardwareJob(wav, clean, callback));
        notifyStatus(callback, "📡 正在通过热点直推语音到小狗喇叭…");
        int res = tts.synthesizeToFile(clean, null, wav, uid);
        if (res != TextToSpeech.SUCCESS) {
            pendingJobs.remove(uid);
            cleanup(wav);
            speakOnPhone(clean, "🔊 已由手机喇叭代播", callback);
        }
    }

    private void streamWavToLanOrFallback(PendingHardwareJob job) {
        UPLOAD_EXEC.execute(() -> {
            boolean ok = uploadWav(dogManager.getBaseUrl() + "/api/play_wav", job.wavFile);
            cleanup(job.wavFile);
            if (ok) {
                notifyStatus(job.callback, "🔊 小狗 3718 喇叭已通过热点播报完成");
            } else {
                mainHandler.post(() -> speakOnPhone(
                        job.cleanText, "🔊 小狗未连热点，已自动由手机喇叭播报", job.callback));
            }
        });
    }

    private void speakOnPhone(String cleanText, String tip, SpeakerCallback callback) {
        if (tts != null && ready) {
            tts.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "dog_phone_" + System.currentTimeMillis());
        }
        notifyStatus(callback, tip);
    }

    public void stop() {
        pendingJobs.clear();
        if (tts != null) tts.stop();
    }

    public void release() {
        stop();
        if (tts != null) {
            tts.shutdown();
            tts = null;
        }
    }

    public static String sanitizeForSpeech(String raw) {
        if (raw == null) return "";
        String s = raw
                .replaceAll("[#*`>\\-]{2,}", " ")
                .replace("*", "")
                .replace("#", "")
                .replace("`", "")
                .replace("•", "，")
                .replace("\r", " ")
                .replace("\n", "。")
                .replaceAll("。{2,}", "。")
                .trim();
        if (s.length() > 320) {
            s = s.substring(0, 320) + "。详细内容已展示在屏幕上。";
        }
        return s;
    }

    private boolean postCloudSpeak(String urlStr, String text) {
        HttpURLConnection conn = null;
        try {
            JSONObject body = new JSONObject();
            body.put("speak_text", text);
            body.put("speak", true);
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(12000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            int code = conn.getResponseCode();
            return code >= 200 && code < 300;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private boolean uploadWav(String urlStr, File wavFile) {
        if (wavFile == null || !wavFile.exists() || wavFile.length() <= 44) return false;
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(2500);
            conn.setReadTimeout(20000);
            conn.setDoOutput(true);
            conn.setFixedLengthStreamingMode((int) wavFile.length());
            conn.setRequestProperty("Content-Type", "audio/wav");
            try (FileInputStream fis = new FileInputStream(wavFile);
                 OutputStream os = conn.getOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = fis.read(buf)) > 0) os.write(buf, 0, n);
            }
            int code = conn.getResponseCode();
            return code >= 200 && code < 300;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private void notifyStatus(SpeakerCallback cb, String status) {
        if (cb != null) mainHandler.post(() -> cb.onStatus(status));
    }

    private static void cleanup(File f) {
        if (f != null && f.exists()) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }
}
