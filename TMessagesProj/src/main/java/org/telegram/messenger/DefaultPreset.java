package org.telegram.messenger;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.TextUtils;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.RestrictedLanguagesSelectActivity;
import org.telegram.utils.wallpaper.WallpaperFiles;

import java.io.File;
import java.util.HashSet;

/**
 * One-time default settings preset applied on first launch after login:
 * bubble radius 10, translate button on with Chinese not translated,
 * language pack moecn, theme SepiaBlues, wallpaper gkl? blur+motion.
 */
public class DefaultPreset {
    private static final String PREF_KEY = "default_preset_v1_applied";
    private static final String PROMPT_KEY = "default_preset_v1_prompted";
    private static final String LANG_PACK = "moecn";
    private static final String THEME_SLUG = "SepiaBlues";
    private static final String WALLPAPER_SLUG = "gMAQ3fjoYVYKAAAANc8RggKbmkg";
    private static boolean started;
    private static boolean promptScheduled;
    private static boolean promptShowing;

    public static void maybePrompt() {
        if (promptScheduled || promptShowing) return;
        final int account = UserConfig.selectedAccount;
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) return;
        if (!UserConfig.getInstance(account).isClientActivated()) return;
        SharedPreferences prefs = MessagesController.getGlobalMainSettings();
        if (prefs.getBoolean(PROMPT_KEY, false)) return;
        final LaunchActivity activity = LaunchActivity.instance;
        if (activity == null) return;
        promptScheduled = true;
        AndroidUtilities.runOnUIThread(() -> {
            promptScheduled = false;
            try {
                if (promptShowing || MessagesController.getGlobalMainSettings().getBoolean(PROMPT_KEY, false)) return;
                if (activity.isFinishing() || activity.isDestroyed()) return;
                promptShowing = true;
                new AlertDialog.Builder(activity)
                        .setTitle("默认预设")
                        .setMessage("是否应用预设设置？\n· 消息圆角 10\n· 开启翻译按钮，不翻译简体中文（繁体可翻译为简体）\n· 语言包 moecn\n· 主题 SepiaBlues\n· 聊天背景（模糊+动态）")
                        .setPositiveButton("应用", (dialog, which) -> {
                            promptShowing = false;
                            MessagesController.getGlobalMainSettings().edit().putBoolean(PROMPT_KEY, true).apply();
                            applyOnce();
                        })
                        .setNegativeButton("取消", (dialog, which) -> {
                            promptShowing = false;
                            MessagesController.getGlobalMainSettings().edit().putBoolean(PROMPT_KEY, true).apply();
                        })
                        .setOnCancelListener(dialog -> {
                            promptShowing = false;
                            MessagesController.getGlobalMainSettings().edit().putBoolean(PROMPT_KEY, true).apply();
                        })
                        .show();
            } catch (Throwable e) {
                promptShowing = false;
                FileLog.e(e);
            }
        }, 800);
    }

    private static final String ZH_TRAD_FIX_KEY = "translate_zh_trad_fix_v2";

    /** allow Traditional Chinese to be translated into Simplified Chinese */
    public static void allowTraditionalChineseOnce() {
        SharedPreferences prefs = MessagesController.getGlobalMainSettings();
        if (prefs.getBoolean(ZH_TRAD_FIX_KEY, false)) return;
        prefs.edit().putBoolean(ZH_TRAD_FIX_KEY, true).apply();
        try {
            HashSet<String> set = new HashSet<>(RestrictedLanguagesSelectActivity.getRestrictedLanguages());
            boolean removed = set.remove("zh") | set.remove("zh-cn") | set.remove("zh-hans") | set.remove("zh-tw") | set.remove("zh-hant") | set.remove("zh-hk");
            if (removed) {
                RestrictedLanguagesSelectActivity.updateRestrictedLanguages(set, true);
                for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; ++i) {
                    try {
                        MessagesController.getInstance(i).getTranslateController().checkRestrictedLanguagesUpdate();
                    } catch (Throwable ignore) {}
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static final String BLUR_FIX_KEY = "default_preset_blur_fix_v1";

    /** re-generate the blurred wallpaper file for installs that applied the preset before blur was implemented */
    public static void fixWallpaperBlurOnce() {
        SharedPreferences prefs = MessagesController.getGlobalMainSettings();
        if (prefs.getBoolean(BLUR_FIX_KEY, false)) return;
        prefs.edit().putBoolean(BLUR_FIX_KEY, true).apply();
        try {
            Theme.ThemeInfo active = Theme.getActiveTheme();
            if (active == null || active.overrideWallpaper == null) return;
            Theme.OverrideWallpaperInfo info = active.overrideWallpaper;
            if (!info.isBlurred || !WALLPAPER_SLUG.equals(info.slug) || TextUtils.isEmpty(info.fileName)) return;
            File cur = WallpaperFiles.userPicture(info.fileName);
            File orig = TextUtils.isEmpty(info.originalFileName) ? cur : WallpaperFiles.userPicture(info.originalFileName);
            File from = orig.exists() ? orig : cur;
            if (!from.exists()) return;
            Bitmap bmp = BitmapFactory.decodeFile(from.getAbsolutePath());
            if (bmp == null) return;
            Bitmap blurred = Utilities.blurWallpaper(bmp);
            if (blurred != null) {
                WallpaperFiles.saveBitmap(blurred, Bitmap.CompressFormat.JPEG, 87, cur);
                if (blurred != bmp) blurred.recycle();
                bmp.recycle();
                Theme.reloadWallpaper(false);
            } else {
                bmp.recycle();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static void applyOnce() {
        if (started) return;
        final int account = UserConfig.selectedAccount;
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) return;
        if (!UserConfig.getInstance(account).isClientActivated()) return;
        SharedPreferences prefs = MessagesController.getGlobalMainSettings();
        if (prefs.getBoolean(PREF_KEY, false)) {
            started = true;
            return;
        }
        started = true;
        prefs.edit().putBoolean(PREF_KEY, true).apply();
        applyLocal(account);
        applyLanguage(account);
        applyTheme(account);
        applyWallpaper(account);
    }

    private static void applyLocal(int account) {
        try {
            SharedConfig.bubbleRadius = 10;
            MessagesController.getGlobalMainSettings().edit().putInt("bubbleRadius", SharedConfig.bubbleRadius).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
        try {
            TranslateController tc = MessagesController.getInstance(account).getTranslateController();
            tc.setContextTranslateEnabled(true);
            MessagesController.getGlobalMainSettings().edit().putBoolean("translate_button", true).apply();
            HashSet<String> set = new HashSet<>(RestrictedLanguagesSelectActivity.getRestrictedLanguages());
            boolean changed = set.remove("zh") | set.remove("zh-cn") | set.remove("zh-hans") | set.remove("zh-tw") | set.remove("zh-hant") | set.remove("zh-hk");
            if (changed) {
                RestrictedLanguagesSelectActivity.updateRestrictedLanguages(set, true);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void applyLanguage(final int account) {
        try {
            TLMethod_langpack_getLanguage req = new TLMethod_langpack_getLanguage();
            req.lang_code = LANG_PACK;
            req.lang_pack = "android";
            ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                try {
                    if (!(response instanceof TLGen_LangPackLanguage)) return;
                    TLGen_LangPackLanguage language = (TLGen_LangPackLanguage) response;
                    language.lang_code = language.lang_code.replace('-', '_').toLowerCase();
                    language.plural_code = language.plural_code.replace('-', '_').toLowerCase();
                    if (language.base_lang_code != null) {
                        language.base_lang_code = language.base_lang_code.replace('-', '_').toLowerCase();
                    }
                    String key = (language.official ? "remote_" : "unofficial_") + language.lang_code;
                    LocaleController.LocaleInfo localeInfo = LocaleController.getInstance().getLanguageFromDict(key);
                    if (localeInfo == null) {
                        localeInfo = new LocaleController.LocaleInfo();
                        localeInfo.name = language.native_name;
                        localeInfo.nameEnglish = language.name;
                        localeInfo.shortName = language.lang_code;
                        localeInfo.baseLangCode = language.base_lang_code;
                        localeInfo.pluralLangCode = language.plural_code;
                        localeInfo.isRtl = language.rtl;
                        localeInfo.pathToFile = language.official ? "remote" : "unofficial";
                    }
                    LocaleController.getInstance().applyLanguage(localeInfo, true, false, false, true, account, null);
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }));
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void waitForFile(File file, int account, int attempt, Runnable onReady) {
        if (file.exists() || attempt >= 60) {
            AndroidUtilities.runOnUIThread(onReady);
            return;
        }
        if (attempt == 0) {
            // loaded by caller
        }
        AndroidUtilities.runOnUIThread(() -> waitForFile(file, account, attempt + 1, onReady), 500);
    }

    private static void applyTheme(final int account) {
        try {
            TLMethod_account_getTheme req = new TLMethod_account_getTheme();
            req.format = "android";
            TLGen_InputTheme_inputThemeSlug inputThemeSlug = new TLGen_InputTheme_inputThemeSlug();
            inputThemeSlug.slug = THEME_SLUG;
            req.theme = inputThemeSlug;
            ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                try {
                    if (!(response instanceof TLRPC.TL_theme)) return;
                    TLRPC.TL_theme t = (TLRPC.TL_theme) response;
                    if (t.settings == null || t.settings.isEmpty()) return;
                    TLGen_ThemeSettings settings = t.settings.get(0);
                    if (settings == null) return;
                    String key = Theme.getBaseThemeKey(settings);
                    final Theme.ThemeInfo info = Theme.getTheme(key);
                    if (info == null) return;
                    final TLGen_WallPaper_wallPaper wp = settings.wallpaper instanceof TLGen_WallPaper_wallPaper ? (TLGen_WallPaper_wallPaper) settings.wallpaper : null;
                    final Runnable apply = () -> {
                        try {
                            Theme.ThemeAccent accent = info.createNewAccent(t, account);
                            info.prevAccentId = info.currentAccentId;
                            info.setCurrentAccentId(accent.id);
                            accent.pattern = wp;
                            Theme.saveThemeAccents(info, true, false, false, true);
                            Theme.clearPreviousTheme();
                            Theme.applyTheme(info, false);
                        } catch (Throwable e) {
                            FileLog.e(e);
                        }
                    };
                    if (wp != null && wp.document != null) {
                        File f = FileLoader.getInstance(account).getPathToAttach(wp.document, true);
                        if (!f.exists()) {
                            FileLoader.getInstance(account).loadFile(wp.document, wp, FileLoader.PRIORITY_NORMAL, 1);
                            waitForFile(f, account, 0, apply);
                        } else {
                            apply.run();
                        }
                    } else {
                        apply.run();
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }));
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void applyWallpaper(final int account) {
        try {
            TLMethod_account_getWallPaper req = new TLMethod_account_getWallPaper();
            TLGen_InputWallPaper_inputWallPaperSlug inputWallPaperSlug = new TLGen_InputWallPaper_inputWallPaperSlug();
            inputWallPaperSlug.slug = WALLPAPER_SLUG;
            req.wallpaper = inputWallPaperSlug;
            ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                try {
                    if (!(response instanceof TLGen_WallPaper_wallPaper)) return;
                    final TLGen_WallPaper_wallPaper res = (TLGen_WallPaper_wallPaper) response;
                    if (res.document == null) return;
                    final File src = FileLoader.getInstance(account).getPathToAttach(res.document, true);
                    final Runnable apply = () -> {
                        try {
                            Theme.ThemeInfo active = Theme.getActiveTheme();
                            String originalFileName = active.generateWallpaperName(null, true);
                            String fileName = active.generateWallpaperName(null, false);
                            WallpaperFiles.copy(src, WallpaperFiles.userPicture(originalFileName));
                            boolean blurredDone = false;
                            try {
                                Bitmap bmp = BitmapFactory.decodeFile(src.getAbsolutePath());
                                if (bmp != null) {
                                    Bitmap blurred = Utilities.blurWallpaper(bmp);
                                    if (blurred != null) {
                                        WallpaperFiles.saveBitmap(blurred, Bitmap.CompressFormat.JPEG, 87, WallpaperFiles.userPicture(fileName));
                                        blurredDone = true;
                                        if (blurred != bmp) blurred.recycle();
                                    }
                                    bmp.recycle();
                                }
                            } catch (Throwable e) {
                                FileLog.e(e);
                            }
                            if (!blurredDone) {
                                WallpaperFiles.copy(src, WallpaperFiles.userPicture(fileName));
                            }
                            Theme.OverrideWallpaperInfo info = new Theme.OverrideWallpaperInfo();
                            info.fileName = fileName;
                            info.originalFileName = originalFileName;
                            info.slug = res.slug;
                            info.isBlurred = true;
                            info.isMotion = true;
                            info.wallpaperId = res.id;
                            info.accessHash = res.access_hash;
                            if (res.settings != null && (res.settings.flags & 8) != 0) {
                                info.intensity = res.settings.intensity / 100f;
                            } else {
                                info.intensity = 0.5f;
                            }
                            active.setOverrideWallpaper(info);
                            Theme.reloadWallpaper(false);
                            MessagesController.getInstance(account).saveWallpaperToServer(null, info, true, 0);
                        } catch (Throwable e) {
                            FileLog.e(e);
                        }
                    };
                    if (!src.exists()) {
                        FileLoader.getInstance(account).loadFile(res.document, res, FileLoader.PRIORITY_NORMAL, 1);
                        waitForFile(src, account, 0, apply);
                    } else {
                        apply.run();
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }));
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }
}
