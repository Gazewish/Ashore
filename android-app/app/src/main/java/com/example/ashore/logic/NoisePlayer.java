package com.example.ashore.logic;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

import java.util.Random;

/**
 * 白噪音播放器：不打包任何音频文件，用 AudioTrack 实时合成三种声景：
 * - TYPE_BROWN：布朗噪声（能量集中在低频，听感像下雨 / 远处海浪）
 * - TYPE_PINK ：粉红噪声（Paul Kellet 滤波近似，听感像自然风声 / 图书馆底噪）
 * - TYPE_WHITE：轻柔白噪声（衰减幅度的均匀高频底噪）
 *
 * 支持运行中无缝切换声景；任何一步失败都静默降级为「无声」，绝不影响专注计时本身。
 */
public class NoisePlayer {

    public static final int TYPE_NONE = 0;
    public static final int TYPE_BROWN = 1;
    public static final int TYPE_PINK = 2;
    public static final int TYPE_WHITE = 3;

    private static final int SAMPLE_RATE = 44100;

    private AudioTrack track;
    private Thread worker;
    private volatile boolean running;
    private volatile int type = TYPE_BROWN;

    public boolean isPlaying() {
        return running;
    }

    public int getType() {
        return type;
    }

    public void setType(int newType) {
        this.type = newType;
        if (newType == TYPE_NONE && running) {
            stop();
        }
    }

    public void start() {
        if (running || type == TYPE_NONE) {
            return;
        }
        try {
            int minBuffer = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            if (minBuffer <= 0) {
                return;
            }
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(minBuffer * 4)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
            track.play();
            running = true;

            final int frames = minBuffer;
            worker = new Thread(() -> {
                short[] buffer = new short[frames];
                Random random = new Random();
                float brown = 0f;
                float b0 = 0f, b1 = 0f, b2 = 0f, b3 = 0f, b4 = 0f, b5 = 0f, b6 = 0f;
                while (running) {
                    int currentType = type;
                    for (int i = 0; i < buffer.length; i++) {
                        float white = random.nextFloat() * 2f - 1f;
                        float sample;
                        if (currentType == TYPE_PINK) {
                            b0 = 0.99886f * b0 + white * 0.0555179f;
                            b1 = 0.99332f * b1 + white * 0.0750759f;
                            b2 = 0.96900f * b2 + white * 0.1538520f;
                            b3 = 0.86650f * b3 + white * 0.3104856f;
                            b4 = 0.55000f * b4 + white * 0.5329522f;
                            b5 = -0.7616f * b5 - white * 0.0168980f;
                            sample = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362f) * 0.11f;
                            b6 = white * 0.115926f;
                        } else if (currentType == TYPE_WHITE) {
                            sample = white * 0.18f;
                        } else {
                            brown = (brown + 0.02f * white) / 1.02f;
                            sample = brown * 3.2f;
                        }
                        if (sample > 1f) {
                            sample = 1f;
                        } else if (sample < -1f) {
                            sample = -1f;
                        }
                        buffer[i] = (short) (sample * Short.MAX_VALUE);
                    }
                    try {
                        if (track == null || !running) {
                            break;
                        }
                        track.write(buffer, 0, buffer.length);
                    } catch (Exception e) {
                        break;
                    }
                }
            }, "ashore-noise");
            worker.start();
        } catch (Exception e) {
            release();
        }
    }

    public void stop() {
        running = false;
        if (worker != null) {
            worker.interrupt();
            worker = null;
        }
        release();
    }

    private void release() {
        try {
            if (track != null) {
                if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop();
                }
                track.release();
            }
        } catch (Exception ignored) {
            // 释放失败不影响主流程
        }
        track = null;
    }
}
