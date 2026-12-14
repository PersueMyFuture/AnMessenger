package org.telegram.messenger;

import android.os.SystemClock;

import java.util.HashMap;
import java.util.Locale;

// Per-transfer speed measurement shared by bubbles, downloads list and player.
public class TransferSpeed {

    private static final HashMap<String, double[]> samples = new HashMap<>();

    public static String format(long dialogId, int messageId, long bytes) {
        return format(dialogId, messageId, bytes, 500, 0.4);
    }

    // Streaming media reports progress per cache segment, so a longer window and softer smoothing are needed
    public static String formatStreaming(long dialogId, int messageId, long bytes) {
        return format(dialogId, messageId, bytes, 2000, 0.3);
    }

    public static String format(long dialogId, int messageId, long bytes, long windowMs, double weight) {
        return formatKey("m" + dialogId + "_" + messageId, bytes, windowMs, weight);
    }

    public static String formatKey(String key, long bytes) {
        return formatKey(key, bytes, 500, 0.4);
    }

    public static synchronized String formatKey(String key, long bytes, long windowMs, double weight) {
        if (!OtherFeatures.isShowSpeed()) {
            return null;
        }
        long now = SystemClock.elapsedRealtime();
        double[] entry = samples.get(key);
        if (entry == null) {
            samples.put(key, new double[]{bytes, now, 0, windowMs, weight});
            return null;
        }
        if (entry.length < 5) {
            double[] grown = new double[5];
            System.arraycopy(entry, 0, grown, 0, entry.length);
            grown[3] = windowMs;
            grown[4] = weight;
            entry = grown;
            samples.put(key, entry);
        }
        entry[3] = windowMs;
        entry[4] = weight;
        long dt = now - (long) entry[1];
        if (dt >= windowMs) {
            double speed = (bytes - entry[0]) * 1000.0 / dt;
            if (speed < 0) {
                speed = 0;
            }
            entry[2] = entry[2] == 0 ? speed : entry[2] * (1 - weight) + speed * weight;
            entry[0] = bytes;
            entry[1] = now;
            if (bytes <= 0) {
                entry[2] = 0;
            }
        }
        if (now - (long) entry[1] > 8000) {
            entry[2] = 0;
        }
        return format((long) entry[2]);
    }


    private static long networkBytes;
    private static long networkLastTime;
    private static double networkSpeed;

    public static synchronized void addNetworkBytes(long bytes) {
        if (bytes <= 0) {
            return;
        }
        networkBytes += bytes;
        final long now = SystemClock.elapsedRealtime();
        final long dt = now - networkLastTime;
        if (networkLastTime == 0) {
            networkLastTime = now;
            return;
        }
        if (dt >= 500) {
            final double speed = networkBytes * 1000.0 / dt;
            networkSpeed = networkSpeed == 0 ? speed : networkSpeed * 0.5 + speed * 0.5;
            networkBytes = 0;
            networkLastTime = now;
        }
    }

    public static synchronized String networkSpeed() {
        if (!OtherFeatures.isShowSpeed()) {
            return null;
        }
        if (networkLastTime == 0 || SystemClock.elapsedRealtime() - networkLastTime > 2500) {
            return null;
        }
        return networkSpeed > 0 ? format((long) networkSpeed) : null;
    }

    public static String format(long bitsPerSecond) {
        if (bitsPerSecond <= 0) {
            return null;
        }
        if (bitsPerSecond >= 1024 * 1024) {
            return String.format(Locale.US, "%.1f MB/s", bitsPerSecond / 1048576.0);
        }
        if (bitsPerSecond >= 1024) {
            return String.format(Locale.US, "%.0f KB/s", bitsPerSecond / 1024.0);
        }
        return String.format(Locale.US, "%d B/s", bitsPerSecond);
    }
}
