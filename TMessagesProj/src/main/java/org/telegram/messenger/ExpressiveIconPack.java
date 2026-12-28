package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.DisplayMetrics;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class ExpressiveIconPack {
    private static final String PREFS_NAME = "other_features_global";
    private static final String ASSET_ZIP = "ExpressivePixel/icons.zip";
    private static final int SOURCE_DENSITY = 420;

    private static boolean initialized;
    private static boolean enabled;
    private static boolean entriesLoaded;
    private static Map<String, byte[]> entries;
    private static final Map<String, Bitmap> bitmaps = new HashMap<>();

    private ExpressiveIconPack() {
    }

    public static void init(Context context) {
        if (context == null) {
            return;
        }
        try {
            SharedPreferences sp = context.getApplicationContext()
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            enabled = sp.getBoolean(OtherFeatures.KEY_EXPRESSIVE_ICONS, false);
            initialized = true;
        } catch (Throwable ignore) {
        }
    }

    public static boolean isEnabled() {
        if (!initialized) {
            Context context = ApplicationLoader.applicationContext;
            if (context != null) {
                init(context);
            }
        }
        return initialized && enabled;
    }

    public static void setEnabled(Context context, boolean value) {
        enabled = value;
        initialized = true;
        if (context == null) {
            return;
        }
        try {
            context.getApplicationContext()
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putBoolean(OtherFeatures.KEY_EXPRESSIVE_ICONS, value).apply();
        } catch (Throwable ignore) {
        }
    }

    public static Drawable getDrawable(Resources res, int resId) {
        if (res == null || !isEnabled()) {
            return null;
        }
        String name;
        try {
            name = res.getResourceEntryName(resId);
        } catch (Throwable ignore) {
            return null;
        }
        if (name == null) {
            return null;
        }
        byte[] data = entries(res).get(name);
        if (data == null) {
            return null;
        }
        DisplayMetrics dm = res.getDisplayMetrics();
        int targetDensity = dm != null ? dm.densityDpi : SOURCE_DENSITY;
        String key = name + "@" + targetDensity;
        Bitmap bitmap = bitmaps.get(key);
        if (bitmap == null) {
            try {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inDensity = SOURCE_DENSITY;
                options.inTargetDensity = targetDensity;
                options.inScaled = targetDensity > 0;
                options.inPreferredConfig = Bitmap.Config.ARGB_8888;
                bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, options);
            } catch (Throwable ignore) {
                bitmap = null;
            }
            if (bitmap == null) {
                return null;
            }
            bitmaps.put(key, bitmap);
        }
        BitmapDrawable drawable = new BitmapDrawable(res, bitmap);
        drawable.setFilterBitmap(true);
        return drawable;
    }

    private static Map<String, byte[]> entries(Resources res) {
        if (entriesLoaded) {
            return entries;
        }
        synchronized (ExpressiveIconPack.class) {
            if (entriesLoaded) {
                return entries;
            }
            Map<String, byte[]> map = new HashMap<>();
            AssetManager assets = res.getAssets();
            try (InputStream is = assets.open(ASSET_ZIP);
                 ZipInputStream zis = new ZipInputStream(is)) {
                ZipEntry entry;
                byte[] buffer = new byte[8192];
                while ((entry = zis.getNextEntry()) != null) {
                    if (entry.isDirectory()) {
                        continue;
                    }
                    String entryName = entry.getName();
                    int slash = entryName.lastIndexOf('/');
                    if (slash >= 0) {
                        entryName = entryName.substring(slash + 1);
                    }
                    if (!entryName.endsWith(".png")) {
                        continue;
                    }
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    int len;
                    while ((len = zis.read(buffer)) > 0) {
                        out.write(buffer, 0, len);
                    }
                    map.put(entryName.substring(0, entryName.length() - 4), out.toByteArray());
                }
            } catch (Throwable ignore) {
                map.clear();
            }
            entries = map;
            entriesLoaded = true;
            return entries;
        }
    }
}
