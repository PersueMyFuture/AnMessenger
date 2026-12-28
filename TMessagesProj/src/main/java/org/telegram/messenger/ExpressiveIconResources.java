package org.telegram.messenger;

import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.util.DisplayMetrics;

import java.lang.ref.WeakReference;

public final class ExpressiveIconResources extends Resources {
    private static WeakReference<Resources> lastBaseRef;
    private static ExpressiveIconResources lastWrapped;
    private static Configuration lastConfig;

    private final Resources base;

    private ExpressiveIconResources(Resources base) {
        super(base.getAssets(), base.getDisplayMetrics(), new Configuration(base.getConfiguration()));
        this.base = base;
    }

    public static Resources wrap(Resources base) {
        if (base == null || base instanceof ExpressiveIconResources) {
            return base;
        }
        Resources lastBase = lastBaseRef != null ? lastBaseRef.get() : null;
        Configuration config = base.getConfiguration();
        synchronized (ExpressiveIconResources.class) {
            if (lastBase == base && lastWrapped != null) {
                if (lastConfig == null || !lastConfig.equals(config)) {
                    DisplayMetrics metrics = new DisplayMetrics();
                    metrics.setTo(base.getDisplayMetrics());
                    lastWrapped.updateConfiguration(new Configuration(config), metrics);
                    lastConfig = new Configuration(config);
                }
                return lastWrapped;
            }
            ExpressiveIconResources wrapped = new ExpressiveIconResources(base);
            lastBaseRef = new WeakReference<>(base);
            lastWrapped = wrapped;
            lastConfig = new Configuration(config);
            return wrapped;
        }
    }

    @Override
    public Drawable getDrawable(int id) throws NotFoundException {
        Drawable icon = ExpressiveIconPack.getDrawable(base, id);
        return icon != null ? icon : base.getDrawable(id);
    }

    @Override
    public Drawable getDrawable(int id, Theme theme) throws NotFoundException {
        Drawable icon = ExpressiveIconPack.getDrawable(base, id);
        return icon != null ? icon : base.getDrawable(id, theme);
    }

    @Override
    @SuppressWarnings("deprecation")
    public Drawable getDrawableForDensity(int id, int density) throws NotFoundException {
        Drawable icon = ExpressiveIconPack.getDrawable(base, id);
        return icon != null ? icon : base.getDrawableForDensity(id, density);
    }

    @Override
    @SuppressWarnings("deprecation")
    public Drawable getDrawableForDensity(int id, int density, Theme theme) {
        Drawable icon = ExpressiveIconPack.getDrawable(base, id);
        return icon != null ? icon : base.getDrawableForDensity(id, density, theme);
    }
}
