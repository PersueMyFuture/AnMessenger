package org.telegram.messenger;

import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.util.DisplayMetrics;

import java.lang.ref.WeakReference;

public final class VkuiIconResources extends Resources {
    private static WeakReference<Resources> lastBaseRef;
    private static VkuiIconResources lastWrapped;
    private static Configuration lastConfig;

    private final Resources base;

    private VkuiIconResources(Resources base) {
        super(base.getAssets(), base.getDisplayMetrics(), new Configuration(base.getConfiguration()));
        this.base = base;
    }

    public static Resources wrap(Resources base) {
        if (base == null || base instanceof VkuiIconResources) {
            return base;
        }
        Resources lastBase = lastBaseRef != null ? lastBaseRef.get() : null;
        Configuration config = base.getConfiguration();
        synchronized (VkuiIconResources.class) {
            if (lastBase == base && lastWrapped != null) {
                if (lastConfig == null || !lastConfig.equals(config)) {
                    DisplayMetrics metrics = new DisplayMetrics();
                    metrics.setTo(base.getDisplayMetrics());
                    lastWrapped.updateConfiguration(new Configuration(config), metrics);
                    lastConfig = new Configuration(config);
                }
                return lastWrapped;
            }
            VkuiIconResources wrapped = new VkuiIconResources(base);
            lastBaseRef = new WeakReference<>(base);
            lastWrapped = wrapped;
            lastConfig = new Configuration(config);
            return wrapped;
        }
    }

    @Override
    public Drawable getDrawable(int id) throws NotFoundException {
        return base.getDrawable(VkuiIconPack.replace(id));
    }

    @Override
    public Drawable getDrawable(int id, Theme theme) throws NotFoundException {
        return base.getDrawable(VkuiIconPack.replace(id), theme);
    }

    @Override
    @SuppressWarnings("deprecation")
    public Drawable getDrawableForDensity(int id, int density) throws NotFoundException {
        return base.getDrawableForDensity(VkuiIconPack.replace(id), density);
    }

    @Override
    @SuppressWarnings("deprecation")
    public Drawable getDrawableForDensity(int id, int density, Theme theme) {
        return base.getDrawableForDensity(VkuiIconPack.replace(id), density, theme);
    }
}
