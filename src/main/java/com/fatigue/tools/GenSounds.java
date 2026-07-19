package com.fatigue.tools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.io.File;

/**
 * 生成内置报警音效 WAV 文件（一次性工具，用完可删）
 */
public class GenSounds {

    private static final Logger logger = LoggerFactory.getLogger(GenSounds.class);

    static final float SAMPLE_RATE = 44100;
    static final int SAMPLE_SIZE = 2; // 16-bit
    static final int CHANNELS = 1;

    public static void main(String[] args) throws Exception {
        String dir = args.length > 0 ? args[0] : ".";

        // 1. beep.wav — 短促蜂鸣 (800Hz, 0.3s)
        byte[] beep = generateTone(800, 0.3, 0.8);
        writeWav(beep, new File(dir, "beep.wav"));
        logger.info("Created beep.wav");

        // 2. chime.wav — 清脆铃声 (双音 1200Hz+1600Hz, 0.5s)
        byte[] chime = generateDualTone(1200, 1600, 0.5, 0.7);
        writeWav(chime, new File(dir, "chime.wav"));
        logger.info("Created chime.wav");

        // 3. alert.wav — 紧急警报 (交替频率 600↔1200Hz, 0.8s)
        byte[] alert = generateAlert(0.8, 0.9);
        writeWav(alert, new File(dir, "alert.wav"));
        logger.info("Created alert.wav");

        // 4. ding.wav — 温和叮声 (1000Hz, 衰减 0.4s)
        byte[] ding = generateDecayTone(1000, 0.4, 0.7);
        writeWav(ding, new File(dir, "ding.wav"));
        logger.info("Created ding.wav");

        logger.info("All sounds generated successfully!");
    }

    /** 单音 */
    static byte[] generateTone(double freq, double duration, double volume) {
        int numSamples = (int) (SAMPLE_RATE * duration);
        byte[] data = new byte[numSamples * SAMPLE_SIZE * CHANNELS];
        for (int i = 0; i < numSamples; i++) {
            double t = (double) i / SAMPLE_RATE;
            double sample = volume * Math.sin(2 * Math.PI * freq * t);
            // 淡入淡出避免爆音
            double fade = fadeEnvelope(i, numSamples, (int) (SAMPLE_RATE * 0.01));
            sample *= fade;
            short s = (short) (sample * Short.MAX_VALUE);
            data[i * 2] = (byte) (s & 0xFF);
            data[i * 2 + 1] = (byte) ((s >> 8) & 0xFF);
        }
        return data;
    }

    /** 双音叠加 */
    static byte[] generateDualTone(double freq1, double freq2, double duration, double volume) {
        int numSamples = (int) (SAMPLE_RATE * duration);
        byte[] data = new byte[numSamples * SAMPLE_SIZE * CHANNELS];
        for (int i = 0; i < numSamples; i++) {
            double t = (double) i / SAMPLE_RATE;
            double sample = volume * 0.5 * (Math.sin(2 * Math.PI * freq1 * t) + Math.sin(2 * Math.PI * freq2 * t));
            double fade = fadeEnvelope(i, numSamples, (int) (SAMPLE_RATE * 0.015));
            sample *= fade;
            short s = (short) (sample * Short.MAX_VALUE);
            data[i * 2] = (byte) (s & 0xFF);
            data[i * 2 + 1] = (byte) ((s >> 8) & 0xFF);
        }
        return data;
    }

    /** 交替频率警报 */
    static byte[] generateAlert(double duration, double volume) {
        int numSamples = (int) (SAMPLE_RATE * duration);
        byte[] data = new byte[numSamples * SAMPLE_SIZE * CHANNELS];
        double switchTime = 0.1; // 每0.1秒切换
        for (int i = 0; i < numSamples; i++) {
            double t = (double) i / SAMPLE_RATE;
            double freq = ((int) (t / switchTime) % 2 == 0) ? 600 : 1200;
            double sample = volume * Math.sin(2 * Math.PI * freq * t);
            double fade = fadeEnvelope(i, numSamples, (int) (SAMPLE_RATE * 0.005));
            sample *= fade;
            short s = (short) (sample * Short.MAX_VALUE);
            data[i * 2] = (byte) (s & 0xFF);
            data[i * 2 + 1] = (byte) ((s >> 8) & 0xFF);
        }
        return data;
    }

    /** 衰减音（模拟钟声音） */
    static byte[] generateDecayTone(double freq, double duration, double volume) {
        int numSamples = (int) (SAMPLE_RATE * duration);
        byte[] data = new byte[numSamples * SAMPLE_SIZE * CHANNELS];
        for (int i = 0; i < numSamples; i++) {
            double t = (double) i / SAMPLE_RATE;
            double decay = Math.exp(-4.0 * t / duration); // 指数衰减
            double sample = volume * decay * Math.sin(2 * Math.PI * freq * t);
            // 加一个泛音
            sample += volume * 0.3 * decay * Math.sin(2 * Math.PI * freq * 2.5 * t);
            double fade = fadeEnvelope(i, numSamples, (int) (SAMPLE_RATE * 0.005));
            sample *= fade;
            short s = (short) (sample * Short.MAX_VALUE);
            data[i * 2] = (byte) (s & 0xFF);
            data[i * 2 + 1] = (byte) ((s >> 8) & 0xFF);
        }
        return data;
    }

    /** 淡入淡出包络 */
    static double fadeEnvelope(int sample, int total, int fadeSamples) {
        if (sample < fadeSamples)
            return (double) sample / fadeSamples;
        if (sample > total - fadeSamples)
            return (double) (total - sample) / fadeSamples;
        return 1.0;
    }

    /** 写入 WAV 文件 */
    static void writeWav(byte[] pcmData, File file) throws Exception {
        AudioFormat format = new AudioFormat(SAMPLE_RATE, 8 * SAMPLE_SIZE, CHANNELS, true, false);
        ByteArrayInputStream bais = new ByteArrayInputStream(pcmData);
        AudioSystem.write(
                new javax.sound.sampled.AudioInputStream(bais, format, pcmData.length / (SAMPLE_SIZE * CHANNELS)),
                AudioFileFormat.Type.WAVE, file);
    }
}
