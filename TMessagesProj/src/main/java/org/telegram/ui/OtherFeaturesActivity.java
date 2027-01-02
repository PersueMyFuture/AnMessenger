package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.TimePickerDialog;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.EditTextBoldCursor;
import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.browser.Browser;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.OtherFeatures;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.TranslateController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ListView.AdapterWithDiffUtils;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.TranslateAlert2;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Objects;

public class OtherFeaturesActivity extends BaseFragment {

    private RecyclerListView listView;
    private ListAdapter adapter;
    private final ArrayList<ItemInner> items = new ArrayList<>();

    private static final int VIEW_TYPE_HEADER = 0;
    private static final int VIEW_TYPE_CHECK = 1;
    private static final int VIEW_TYPE_SETTINGS = 2;
    private static final int VIEW_TYPE_SHADOW = 3;
    private static final int VIEW_TYPE_MULTILINE = 4;

    private static final int ID_DND = 1;
    private static final int ID_START = 2;
    private static final int ID_END = 3;
    private static final int ID_MODE_SILENT = 4;
    private static final int ID_MODE_DEFER = 5;
    private static final int ID_SPEED = 6;
    private static final int ID_STORIES = 7;
    private static final int ID_MANUAL = 8;
    private static final int ID_REMIND = 9;
    private static final int ID_WHITELIST = 10;
    private static final int ID_WHITELIST_HEADER = 11;
    private static final int ID_SEND_AS = 12;
    private static final int ID_GIF = 13;
    private static final int ID_GITHUB = 21;
    private static final int ID_HASHTAG = 14;
    private static final int ID_MX = 15;
    private static final int ID_PULL = 16;
    private static final int ID_UNARCHIVE_SWIPE = 17;
    private static final int ID_READ_TIME = 18;
    private static final int ID_LANG = 19;
    private static final int ID_HIDE_NAV = 20;
    private static final int ID_DOWNLOAD_BUILTIN_PLAYER = 22;
    private static final int ID_STREAM_ALL_VIDEO = 23;
    private static final int ID_BUBBLE_AVATARS = 24;
    private static final int ID_DOUBLE_TAP_TEXT = 25;
    private static final int ID_HIDE_REACTIONS = 26;
    private static final int ID_ALWAYS_SHOW_PAGEDOWN = 27;
    private static final int ID_ONLINE_DOT = 28;
    private static final int ID_CONFIRM_OPEN_LINK = 30;
    private static final int ID_HIDE_PREMIUM_PROFILE = 31;
    private static final int ID_SEND_ERROR_DIALOG = 32;
    private static final int ID_STORY_DATE_IN_LIST = 33;
    private static final int ID_MEDIA_LIST_DATE = 34;
    private static final int ID_HIDE_PROFILE_STORIES = 35;
    private static final int ID_STORIES_NO_BACKGROUND = 36;
    private static final int ID_HIDE_NAME_BADGES = 37;
    private static final int ID_PROFILE_SANITIZE = 38;
    private static final int ID_HIDE_CHATLIST_HOT_BANNER = 39;
    private static final int ID_FAST_SCROLLBAR = 40;
    private static final int ID_VIDEO_PREVIEW_QUALITY = 41;
    private static final int ID_VIDEO_DOWNLOAD_QUALITY = 42;
    private static final int ID_SHOW_WATERMARK = 43;
    private static final int ID_HIDE_CHANNEL_FORWARD_ARROW = 44;
    private static final int ID_HIDE_CHANNEL_FORWARD_QUICK_SHARE = 45;
    private static final int ID_CHANNEL_JOIN_BUTTON = 46;
    private static final int ID_VKUI_ICONS = 47;
    private static final int ID_FORWARD_MENU_INTERFACE = 48;
    private static final int ID_FORWARD_ARROW_INTERFACE = 49;
    private static final int ID_SHOW_ALL_FORWARD_ARROW = 50;
    private static final int ID_SHOW_PROXY_BUTTON = 51;
    private static final int ID_CHAT_LIST_TYPE_ICONS = 52;
    private static final int ID_CHAT_SHARED_ISLAND = 53;
    private static final int ID_HIDE_FORWARD_DELETED = 54;
    private static final int ID_RICH_TOGGLE = 55;
    private static final int ID_SHOW_LINK_PREVIEW = 56;
    private static final int[] VIDEO_QUALITY_VALUES = {0, 144, 240, 360, 480, 720, 1080, 1440, 2160, -1};
    private static final String[] VIDEO_QUALITY_TITLES = {"自动", "144p", "240p", "360p", "480p", "720p", "1080p", "1440p", "2160p", "原画"};

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);

        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle("其他功能");
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        fragmentView = new FrameLayout(context);
        FrameLayout frameLayout = (FrameLayout) fragmentView;
        fragmentView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

        listView = new RecyclerListView(context);
        listView.setSections();
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false) {
            @Override
            public boolean supportsPredictiveItemAnimations() {
                return false;
            }
        });
        listView.setVerticalScrollBarEnabled(false);
        listView.setSectionsDrawBackground(true);
        listView.setLayoutAnimation(null);
        listView.setAdapter(adapter = new ListAdapter());
        DefaultItemAnimator itemAnimator = new DefaultItemAnimator();
        itemAnimator.setDurations(350);
        itemAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        itemAnimator.setDelayAnimations(false);
        itemAnimator.setSupportsChangeAnimations(false);
        listView.setItemAnimator(itemAnimator);
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        listView.setOnItemClickListener((view, position) -> {
            if (position < 0 || position >= items.size()) {
                return;
            }
            ItemInner item = items.get(position);
            if (item.id == ID_MANUAL) {
                OtherFeatures.setDndManual(!OtherFeatures.isDndManual());
                ((TextCheckCell) view).setChecked(OtherFeatures.isDndManual());
                rebuild();
            } else if (item.id == ID_DND) {
                OtherFeatures.setDndEnabled(!OtherFeatures.isDndEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isDndEnabled());
                rebuild();
            } else if (item.id == ID_MODE_SILENT) {
                OtherFeatures.setDndMode(OtherFeatures.MODE_SILENT);
                rebuild();
            } else if (item.id == ID_MODE_DEFER) {
                OtherFeatures.setDndMode(OtherFeatures.MODE_DEFER);
                rebuild();
            } else if (item.id == ID_SPEED) {
                OtherFeatures.setShowSpeed(!OtherFeatures.isShowSpeed());
                ((TextCheckCell) view).setChecked(OtherFeatures.isShowSpeed());
            } else if (item.id == ID_STORIES) {
                OtherFeatures.setStoriesTouch(!OtherFeatures.isStoriesTouch());
                ((TextCheckCell) view).setChecked(OtherFeatures.isStoriesTouch());
            } else if (item.id == ID_GIF) {
                OtherFeatures.setGifVideoUi(!OtherFeatures.isGifVideoUi());
                ((TextCheckCell) view).setChecked(OtherFeatures.isGifVideoUi());
            } else if (item.id == ID_MX) {
                OtherFeatures.setMxPlayerGestures(!OtherFeatures.isMxPlayerGestures());
                ((TextCheckCell) view).setChecked(OtherFeatures.isMxPlayerGestures());
            } else if (item.id == ID_PULL) {
                OtherFeatures.setPullDownNext(!OtherFeatures.isPullDownNext());
                ((TextCheckCell) view).setChecked(OtherFeatures.isPullDownNext());
            } else if (item.id == ID_UNARCHIVE_SWIPE) {
                OtherFeatures.setDisableUnarchiveSwipe(!OtherFeatures.isDisableUnarchiveSwipe());
                ((TextCheckCell) view).setChecked(OtherFeatures.isDisableUnarchiveSwipe());
            } else if (item.id == ID_HIDE_NAV) {
                OtherFeatures.setHideMediaNav(!OtherFeatures.isHideMediaNav());
                ((TextCheckCell) view).setChecked(OtherFeatures.isHideMediaNav());
            } else if (item.id == ID_STREAM_ALL_VIDEO) {
                SharedConfig.toggleStreamAllVideo();
                ((TextCheckCell) view).setChecked(SharedConfig.streamAllVideo);
            } else if (item.id == ID_DOUBLE_TAP_TEXT) {
                OtherFeatures.setDoubleTapFullTextEnabled(!OtherFeatures.isDoubleTapFullTextEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isDoubleTapFullTextEnabled());
            } else if (item.id == ID_BUBBLE_AVATARS) {
                OtherFeatures.setBubbleAvatarsEnabled(!OtherFeatures.isBubbleAvatarsEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isBubbleAvatarsEnabled());
                if (getParentActivity() != null) getParentActivity().recreate();
            } else if (item.id == ID_ONLINE_DOT) {
                OtherFeatures.setOnlineDotEnabled(!OtherFeatures.isOnlineDotEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isOnlineDotEnabled());
                if (getParentActivity() != null) getParentActivity().recreate();
            } else if (item.id == ID_HIDE_REACTIONS) {
                OtherFeatures.setHideReactionsEnabled(!OtherFeatures.isHideReactionsEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isHideReactionsEnabled());
                if (getParentActivity() != null) getParentActivity().recreate();
            } else if (item.id == ID_ALWAYS_SHOW_PAGEDOWN) {
                OtherFeatures.setAlwaysShowPagedownEnabled(!OtherFeatures.isAlwaysShowPagedownEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isAlwaysShowPagedownEnabled());
            } else if (item.id == ID_CONFIRM_OPEN_LINK) {
                OtherFeatures.setConfirmOpenLinkEnabled(!OtherFeatures.isConfirmOpenLinkEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isConfirmOpenLinkEnabled());
            } else if (item.id == ID_PROFILE_SANITIZE) {
                showProfileSanitizeDialog();
            } else if (item.id == ID_SEND_ERROR_DIALOG) {
                OtherFeatures.setSendErrorDialogEnabled(!OtherFeatures.isSendErrorDialogEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isSendErrorDialogEnabled());
            } else if (item.id == ID_STORY_DATE_IN_LIST) {
                OtherFeatures.setStoryDateInListEnabled(!OtherFeatures.isStoryDateInListEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isStoryDateInListEnabled());
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.storiesUpdated);
            } else if (item.id == ID_MEDIA_LIST_DATE) {
                OtherFeatures.setMediaListDateEnabled(!OtherFeatures.isMediaListDateEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isMediaListDateEnabled());
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.storiesUpdated);
            } else if (item.id == ID_HIDE_PROFILE_STORIES) {
                OtherFeatures.setHideProfileStories(!OtherFeatures.isHideProfileStories());
                ((TextCheckCell) view).setChecked(OtherFeatures.isHideProfileStories());
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.storiesUpdated);
            } else if (item.id == ID_STORIES_NO_BACKGROUND) {
                OtherFeatures.setStoriesNoBackground(!OtherFeatures.isStoriesNoBackground());
                ((TextCheckCell) view).setChecked(OtherFeatures.isStoriesNoBackground());
            } else if (item.id == ID_HIDE_CHATLIST_HOT_BANNER) {
                OtherFeatures.setHideChatListHotBanner(!OtherFeatures.isHideChatListHotBanner());
                ((TextCheckCell) view).setChecked(OtherFeatures.isHideChatListHotBanner());
            } else if (item.id == ID_SHOW_WATERMARK) {
                OtherFeatures.setWatermarkEnabled(!OtherFeatures.isWatermarkEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isWatermarkEnabled());
                if (getParentActivity() != null) {
                    org.telegram.ui.Components.AnMsgDebugWatermarkView.apply(getParentActivity());
                }
            } else if (item.id == ID_HIDE_CHANNEL_FORWARD_ARROW) {
                OtherFeatures.setHideChannelForwardArrowEnabled(!OtherFeatures.isHideChannelForwardArrowEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isHideChannelForwardArrowEnabled());
            } else if (item.id == ID_HIDE_CHANNEL_FORWARD_QUICK_SHARE) {
                OtherFeatures.setHideChannelForwardQuickShareEnabled(!OtherFeatures.isHideChannelForwardQuickShareEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isHideChannelForwardQuickShareEnabled());
            } else if (item.id == ID_SHOW_ALL_FORWARD_ARROW) {
                OtherFeatures.setShowAllForwardArrowEnabled(!OtherFeatures.isShowAllForwardArrowEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isShowAllForwardArrowEnabled());
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
            } else if (item.id == ID_CHANNEL_JOIN_BUTTON) {
                OtherFeatures.setChannelJoinButtonEnabled(!OtherFeatures.isChannelJoinButtonEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isChannelJoinButtonEnabled());
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_CHAT);
            } else if (item.id == ID_SHOW_PROXY_BUTTON) {
                OtherFeatures.setShowProxyButton(!OtherFeatures.isShowProxyButtonEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isShowProxyButtonEnabled());
                if (getParentActivity() != null) getParentActivity().recreate();
            } else if (item.id == ID_CHAT_LIST_TYPE_ICONS) {
                OtherFeatures.setChatListTypeIconsEnabled(!OtherFeatures.isChatListTypeIconsEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isChatListTypeIconsEnabled());
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
            } else if (item.id == ID_CHAT_SHARED_ISLAND) {
                OtherFeatures.setChatSharedIslandEnabled(!OtherFeatures.isChatSharedIslandEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isChatSharedIslandEnabled());
                if (getParentActivity() != null) getParentActivity().recreate();
            } else if (item.id == ID_HIDE_FORWARD_DELETED) {
                OtherFeatures.setHideForwardDeletedEnabled(!OtherFeatures.isHideForwardDeletedEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isHideForwardDeletedEnabled());
            } else if (item.id == ID_RICH_TOGGLE) {
                OtherFeatures.setRichToggleEnabled(!OtherFeatures.isRichToggleEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isRichToggleEnabled());
            } else if (item.id == ID_SHOW_LINK_PREVIEW) {
                OtherFeatures.setShowLinkPreviewEnabled(!OtherFeatures.isShowLinkPreviewEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isShowLinkPreviewEnabled());
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
            } else if (item.id == ID_VKUI_ICONS) {
                boolean enabled = !OtherFeatures.isVkuiIconsEnabled();
                OtherFeatures.setVkuiIconsEnabled(enabled);
                ((TextCheckCell) view).setChecked(enabled);
                if (getParentActivity() != null) {
                    final android.app.Activity activity = getParentActivity();
                    view.postDelayed(() -> org.telegram.messenger.TgxApiCredentials.restartApp(activity), 250);
                }
            } else if (item.id == ID_FORWARD_MENU_INTERFACE) {
                showForwardInterfaceDialog(true);
            } else if (item.id == ID_FORWARD_ARROW_INTERFACE) {
                showForwardInterfaceDialog(false);
            } else if (item.id == ID_FAST_SCROLLBAR) {
                OtherFeatures.setFastScrollbarEnabled(!OtherFeatures.isFastScrollbarEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isFastScrollbarEnabled());
                if (getParentActivity() != null) getParentActivity().recreate();
            } else if (item.id == ID_VIDEO_PREVIEW_QUALITY) {
                showVideoQualityDialog(true);
            } else if (item.id == ID_VIDEO_DOWNLOAD_QUALITY) {
                showVideoQualityDialog(false);
            } else if (item.id == ID_HIDE_NAME_BADGES) {
                OtherFeatures.setHideNameBadges(!OtherFeatures.isHideNameBadges());
                ((TextCheckCell) view).setChecked(OtherFeatures.isHideNameBadges());
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_NAME | MessagesController.UPDATE_MASK_CHAT_NAME | MessagesController.UPDATE_MASK_EMOJI_STATUS);
                if (getParentActivity() != null) getParentActivity().recreate();
            } else if (item.id == ID_DOWNLOAD_BUILTIN_PLAYER) {
                OtherFeatures.setDownloadBuiltinPlayer(!OtherFeatures.isDownloadBuiltinPlayer());
                ((TextCheckCell) view).setChecked(OtherFeatures.isDownloadBuiltinPlayer());
            } else if (item.id == ID_READ_TIME) {
                OtherFeatures.setReadTimeEnabled(!OtherFeatures.isReadTimeEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isReadTimeEnabled());
                rebuild();
            } else if (item.id == ID_WHITELIST) {
                presentFragment(new DndWhitelistActivity());
            } else if (item.id == ID_SEND_AS) {
                OtherFeatures.setShowSendAsButton(!OtherFeatures.showSendAsButton());
                ((TextCheckCell) view).setChecked(OtherFeatures.showSendAsButton());
            } else if (item.id == ID_HASHTAG) {
                OtherFeatures.setHashtagSearchInChat(!OtherFeatures.isHashtagSearchInChat());
                ((TextCheckCell) view).setChecked(OtherFeatures.isHashtagSearchInChat());
            } else if (item.id == ID_REMIND) {
                OtherFeatures.setRemindersEnabled(!OtherFeatures.isRemindersEnabled());
                ((TextCheckCell) view).setChecked(OtherFeatures.isRemindersEnabled());
            } else if (item.id == ID_GITHUB) {
                if (getParentActivity() != null) {
                    Browser.openUrl(getParentActivity(), "https://github.com/PersueMyFuture/AnMessenger");
                }
            } else if (item.id == ID_LANG) {
                showLangCodeDialog();
            } else if (item.id == ID_START) {
                showTimePicker(true, (TextSettingsCell) view);
            } else if (item.id == ID_END) {
                showTimePicker(false, (TextSettingsCell) view);
            }
        });

        rebuild();
        return fragmentView;
    }


    private void showLangCodeDialog() {
        if (getParentActivity() == null) {
            return;
        }
        String curCode = TranslateAlert2.getToLanguage();
        if (TextUtils.isEmpty(curCode)) {
            curCode = TranslateController.currentLanguage();
        }
        EditTextBoldCursor edit = new EditTextBoldCursor(getParentActivity());
        edit.setSingleLine(true);
        edit.setText(curCode != null ? curCode : "");
        edit.setSelection(edit.getText().length());
        edit.setTextSize(18);
        edit.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        edit.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText));
        edit.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        edit.setCursorSize(dp(20));
        edit.setBackgroundDrawable(Theme.createEditTextDrawable(getParentActivity(), true));
        FrameLayout container = new FrameLayout(getParentActivity());
        container.setPadding(dp(21), dp(12), dp(21), 0);
        container.addView(edit, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        new AlertDialog.Builder(getParentActivity())
                .setTitle("翻译输出语言代码")
                .setMessage("仅改变翻译/输入输出的目标语言代码，不改变软件界面显示语言。")
                .setView(container)
                .setNegativeButton("取消", null)
                .setPositiveButton("应用", (d, w) -> {
                    String code = edit.getText().toString().trim().toLowerCase(Locale.US);
                    if (TextUtils.isEmpty(code)) {
                        return;
                    }
                    TranslateAlert2.setToLanguage(code);
                    Toast.makeText(getParentActivity(), "翻译输出语言已设为: " + code, Toast.LENGTH_SHORT).show();
                    rebuild();
                })
                .show();
    }

    private static String videoQualityLabel(int value, boolean preview) {
        for (int i = 0; i < VIDEO_QUALITY_VALUES.length; i++) {
            if (VIDEO_QUALITY_VALUES[i] == value) {
                return i == 0 ? (preview ? "自动" : "每次询问") : VIDEO_QUALITY_TITLES[i];
            }
        }
        return preview ? "自动" : "每次询问";
    }

    private void showVideoQualityDialog(boolean preview) {
        if (getParentActivity() == null) {
            return;
        }
        int current = preview ? OtherFeatures.getVideoPreviewQuality() : OtherFeatures.getVideoDownloadQuality();
        int checked = 0;
        for (int i = 0; i < VIDEO_QUALITY_VALUES.length; i++) {
            if (VIDEO_QUALITY_VALUES[i] == current) {
                checked = i;
                break;
            }
        }
        String[] options = new String[VIDEO_QUALITY_TITLES.length];
        for (int i = 0; i < options.length; i++) {
            String title = i == 0 ? (preview ? "自动" : "每次询问") : VIDEO_QUALITY_TITLES[i];
            options[i] = title + (i == checked ? "  ✓" : "");
        }
        new AlertDialog.Builder(getParentActivity())
                .setTitle(preview ? "视频预览默认画质" : "视频下载默认画质")
                .setItems(options, (dialog, which) -> {
                    int value = VIDEO_QUALITY_VALUES[which];
                    if (preview) {
                        OtherFeatures.setVideoPreviewQuality(value);
                    } else {
                        OtherFeatures.setVideoDownloadQuality(value);
                    }
                    rebuild();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private String forwardInterfaceLabel(boolean menu) {
        if (menu) {
            return OtherFeatures.isForwardMenuHalfScreenEnabled() ? "半屏弹窗" : "全屏列表";
        }
        return OtherFeatures.isForwardArrowFullScreenEnabled() ? "全屏列表" : "半屏弹窗";
    }

    private void showForwardInterfaceDialog(boolean menu) {
        if (getParentActivity() == null) {
            return;
        }
        boolean alternate = menu ? OtherFeatures.isForwardMenuHalfScreenEnabled() : OtherFeatures.isForwardArrowFullScreenEnabled();
        String[] options = menu ? new String[]{"全屏列表", "半屏弹窗"} : new String[]{"半屏弹窗", "全屏列表"};
        for (int i = 0; i < options.length; i++) {
            if ((i == 1) == alternate) {
                options[i] = options[i] + "  ✓";
            }
        }
        new AlertDialog.Builder(getParentActivity())
                .setTitle(menu ? "消息菜单转发界面" : "消息右侧转发箭头界面")
                .setItems(options, (dialog, which) -> {
                    boolean chooseAlternate = which == 1;
                    if (menu) {
                        OtherFeatures.setForwardMenuHalfScreenEnabled(chooseAlternate);
                    } else {
                        OtherFeatures.setForwardArrowFullScreenEnabled(chooseAlternate);
                    }
                    rebuild();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private String profileSanitizeSummary() {
        int count = 0;
        if (OtherFeatures.isHideProfileCollectibleStatus()) count++;
        if (OtherFeatures.isHideProfilePremiumColors()) count++;
        if (OtherFeatures.isHideProfileBackgroundEmoji()) count++;
        if (OtherFeatures.isHideProfileGifts()) count++;
        if (OtherFeatures.isHideProfileTonBalance()) count++;
        if (OtherFeatures.isHideProfileMusic()) count++;
        if (OtherFeatures.isHideProfileActivityRating()) count++;
        if (OtherFeatures.isHideProfileBusinessHours()) count++;
        if (OtherFeatures.isHideProfileBirthday()) count++;
        if (OtherFeatures.isHideProfileLocation()) count++;
        if (OtherFeatures.isHideProfilePersonalChannel()) count++;
        if (OtherFeatures.isHideProfileAffiliate()) count++;
        if (OtherFeatures.isHideProfileCommunity()) count++;
        if (OtherFeatures.isHideProfileUsernames()) count++;
        return count == 0 ? "未启用" : "已启用 " + count + " 项";
    }

    private void showProfileSanitizeDialog() {
        if (getParentActivity() == null) {
            return;
        }
        String[] titles = {"屏蔽收藏品状态气泡", "会员配色", "背景表情", "礼物列表", "TON余额", "资料音乐", "活跃度评级标识", "营业时间", "生日", "定位", "个人频道", "联盟计划", "社群聊天", "隐藏典藏 @username 别名"};
        LinearLayout layout = new LinearLayout(getParentActivity());
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        final TextCheckCell[] cells = new TextCheckCell[titles.length];
        final Runnable[] toggles = new Runnable[] {
                () -> OtherFeatures.setHideProfileCollectibleStatus(!OtherFeatures.isHideProfileCollectibleStatus()),
                () -> OtherFeatures.setHideProfilePremiumColors(!OtherFeatures.isHideProfilePremiumColors()),
                () -> OtherFeatures.setHideProfileBackgroundEmoji(!OtherFeatures.isHideProfileBackgroundEmoji()),
                () -> OtherFeatures.setHideProfileGifts(!OtherFeatures.isHideProfileGifts()),
                () -> OtherFeatures.setHideProfileTonBalance(!OtherFeatures.isHideProfileTonBalance()),
                () -> OtherFeatures.setHideProfileMusic(!OtherFeatures.isHideProfileMusic()),
                () -> OtherFeatures.setHideProfileActivityRating(!OtherFeatures.isHideProfileActivityRating()),
                () -> OtherFeatures.setHideProfileBusinessHours(!OtherFeatures.isHideProfileBusinessHours()),
                () -> OtherFeatures.setHideProfileBirthday(!OtherFeatures.isHideProfileBirthday()),
                () -> OtherFeatures.setHideProfileLocation(!OtherFeatures.isHideProfileLocation()),
                () -> OtherFeatures.setHideProfilePersonalChannel(!OtherFeatures.isHideProfilePersonalChannel()),
                () -> OtherFeatures.setHideProfileAffiliate(!OtherFeatures.isHideProfileAffiliate()),
                () -> OtherFeatures.setHideProfileCommunity(!OtherFeatures.isHideProfileCommunity()),
                () -> OtherFeatures.setHideProfileUsernames(!OtherFeatures.isHideProfileUsernames())
        };
        final boolean[] values = new boolean[] {
                OtherFeatures.isHideProfileCollectibleStatus(),
                OtherFeatures.isHideProfilePremiumColors(),
                OtherFeatures.isHideProfileBackgroundEmoji(),
                OtherFeatures.isHideProfileGifts(),
                OtherFeatures.isHideProfileTonBalance(),
                OtherFeatures.isHideProfileMusic(),
                OtherFeatures.isHideProfileActivityRating(),
                OtherFeatures.isHideProfileBusinessHours(),
                OtherFeatures.isHideProfileBirthday(),
                OtherFeatures.isHideProfileLocation(),
                OtherFeatures.isHideProfilePersonalChannel(),
                OtherFeatures.isHideProfileAffiliate(),
                OtherFeatures.isHideProfileCommunity(),
                OtherFeatures.isHideProfileUsernames()
        };
        for (int i = 0; i < titles.length; i++) {
            final int idx = i;
            TextCheckCell cell = new TextCheckCell(getParentActivity());
            cell.setTextAndCheck(titles[i], values[i], i != titles.length - 1);
            cell.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            cell.setOnClickListener(v -> {
                toggles[idx].run();
                boolean nv = !values[idx];
                values[idx] = nv;
                ((TextCheckCell) v).setChecked(nv);
            });
            cells[i] = cell;
            layout.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }
        new AlertDialog.Builder(getParentActivity())
                .setTitle("个人资料页净化")
                .setView(layout)
                .setPositiveButton("完成", null)
                .setOnDismissListener(d -> {
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.updateInterfaces,
                            MessagesController.UPDATE_MASK_NAME | MessagesController.UPDATE_MASK_CHAT_NAME | MessagesController.UPDATE_MASK_EMOJI_STATUS);
                    rebuild();
                })
                .show();
    }

    private void showTimePicker(boolean start, TextSettingsCell cell) {
        int minutes = start ? OtherFeatures.getDndStart() : OtherFeatures.getDndEnd();
        TimePickerDialog dialog = new TimePickerDialog(getParentActivity(), (view, hourOfDay, minute) -> {
            int value = hourOfDay * 60 + minute;
            if (start) {
                OtherFeatures.setDndStart(value);
            } else {
                OtherFeatures.setDndEnd(value);
            }
            rebuild();
        }, minutes / 60, minutes % 60, true);
        dialog.show();
    }

    private static String formatMinutes(int minutes) {
        return String.format(Locale.US, "%02d:%02d", minutes / 60, minutes % 60);
    }

    private void rebuild() {
        items.clear();
        items.add(new ItemInner(VIEW_TYPE_HEADER, 0, "免打扰"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_MANUAL, "手动免打扰", "开启后立即进入免打扰，不受时段限制。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_DND, "免打扰时段", "仅对当前账号生效。在设定时段内自动进入免打扰，按手机本地时间生效，跨天（如 23:00–07:00）自动处理。"));
        items.add(new ItemInner(VIEW_TYPE_SETTINGS, ID_START, "开始时间", formatMinutes(OtherFeatures.getDndStart())));
        items.add(new ItemInner(VIEW_TYPE_SETTINGS, ID_END, "结束时间", formatMinutes(OtherFeatures.getDndEnd())));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_MODE_SILENT, "静默通知", "时段内通知照常出现，但没有声音和震动。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_MODE_DEFER, "延迟推送", "时段内不推送通知，免打扰结束后汇总为一条通知。"));
        items.add(new ItemInner(VIEW_TYPE_MULTILINE, ID_WHITELIST, "免打扰白名单", OtherFeatures.getDndWhitelistCount() + " 个聊天 · 在聊天右上角菜单里可加入或移出白名单"));
        items.add(new ItemInner(VIEW_TYPE_SHADOW, 0, null));
        items.add(new ItemInner(VIEW_TYPE_HEADER, 0, "消息"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_REMIND, "消息定时提醒", "开启后，长按聊天中的消息可在菜单里设置「定时提醒」，到点弹出通知，点击通知跳转到该消息。长按输入框添加附件按钮可打开全部提醒列表。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_SEND_ERROR_DIALOG, "发送失败显示弹窗", "默认关闭。开启后消息或转发失败时弹窗显示失败原因，支持忽略、复制或重发。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_SEND_AS, "显示切换发言身份按钮", "关闭后输入框左侧不显示发言身份头像。重新进入聊天生效。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_HASHTAG, "标签搜索在当前聊天", "点击消息里的 #标签 时，直接在当前聊天的搜索页里查找；关闭后恢复为打开公开帖子搜索。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_READ_TIME, "显示已读时间", "开启后在已发送消息的气泡时间后显示本机收到已读回执的大致时间（服务端不提供精确阅读时间；仅记录开启后收到的回执）。"));
        items.add(new ItemInner(VIEW_TYPE_SHADOW, 0, null));
        items.add(new ItemInner(VIEW_TYPE_HEADER, 0, "显示"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_GIF, "GIF 左右翻页", "开启后 GIF 查看器内可左右滑切换上一个/下一个（相册和聊天预览都生效）。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_DOWNLOAD_BUILTIN_PLAYER, "下载列表使用内置播放器", "开启后在下载列表点击已下载的视频优先用软件内置播放器打开；关闭恢复用外部应用打开。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_STREAM_ALL_VIDEO, "流式播放所有视频", "默认开启。文件格式发送的视频也支持边下边看（需要服务器允许流式传输，或文件本身是视频格式）。"));
        items.add(new ItemInner(VIEW_TYPE_SETTINGS, ID_VIDEO_PREVIEW_QUALITY, "视频预览默认画质", videoQualityLabel(OtherFeatures.getVideoPreviewQuality(), true)));
        items.add(new ItemInner(VIEW_TYPE_SETTINGS, ID_VIDEO_DOWNLOAD_QUALITY, "视频下载默认画质", videoQualityLabel(OtherFeatures.getVideoDownloadQuality(), false)));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_MX, "视频手势增强 (MX Player)", "开启后视频播放支持 MX Player 风格手势：左右滑快进/快退、左半屏上下滑调亮度、右半屏上下滑调音量、长按 2 倍速；关闭恢复默认触控。媒体切换按钮由「隐藏媒体预览器切换按钮」单独控制。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_PULL, "下拉切换频道/话题", "开启后在频道/话题页顶部继续下拉会跳到下一个未读频道/话题；关闭后不再触发。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_UNARCHIVE_SWIPE, "禁用归档列表滑动取消归档", "开启后在归档聊天列表里左右滑动不会再取消归档，只能通过菜单操作。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_HIDE_NAV, "隐藏媒体预览器切换按钮", "默认关闭。关闭时图片/视频查看器显示左右切换按钮；视频播放时只能通过按钮切换上一个/下一个，点按屏幕左右边缘不会切换（图片仍可点按边缘切换）。开启后隐藏这些切换按钮，图片和视频均可点按屏幕左右边缘切换。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_SPEED, "传输速度显示", "在文件气泡、下载列表和视频播放器日期旁显示当前上传/下载速度。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_DOUBLE_TAP_TEXT, "双击消息查看全文", "开启后双击带文字的消息进入全屏文本页（类似微信），取代默认的双击回应。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_BUBBLE_AVATARS, "消息气泡显示头像", "开启后所有聊天的消息气泡旁都显示头像，对方在左、自己在右（类似微信）；关闭恢复默认。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_ONLINE_DOT, "头像显示在线状态", "开启后在群员列表和消息气泡头像右下角显示绿色在线圆点。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_HIDE_REACTIONS, "隐藏消息回应", "隐藏消息气泡下方的回应数统计和回应按钮。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_ALWAYS_SHOW_PAGEDOWN, "始终显示跳转最新消息按钮", "开启后聊天页右下角始终显示跳转到最新消息的悬浮按钮，不再仅在离开底部时出现。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_CONFIRM_OPEN_LINK, "打开链接时确认", "默认关闭。开启后，打开链接前先弹窗确认并显示目标地址；若已启用应用内浏览器，可在弹窗中选择应用内或外部浏览器打开。"));
        items.add(new ItemInner(VIEW_TYPE_SETTINGS, ID_PROFILE_SANITIZE, "个人资料页净化", profileSanitizeSummary()));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_HIDE_CHATLIST_HOT_BANNER, "屏蔽聊天列表横幅热推送", "默认关闭。开启后隐藏聊天列表顶部由服务器推送的活动/推广横幅（如 Time to celebrate），不影响本地缓存/免打扰等提示。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_SHOW_WATERMARK, "全局水印", "默认关闭；debug 包默认开启以保持原有水印。开启后在所有界面平铺显示两行半透明水印：普通包为 AnMessenger 与 版本号#构建号，debug 包保持 AnMsgDebug 水印。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_HIDE_CHANNEL_FORWARD_ARROW, "隐藏频道消息转发箭头", "默认关闭。开启后频道消息右侧的转发箭头不显示，同时隐藏对应的长按转发头像入口。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_HIDE_CHANNEL_FORWARD_QUICK_SHARE, "隐藏长按转发箭头的头像菜单", "默认关闭。开启后长按频道消息右侧转发箭头不再弹出可转发到私聊的头像快捷菜单。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_SHOW_ALL_FORWARD_ARROW, "所有聊天消息显示转发箭头", "默认关闭。开启后在所有聊天气泡右侧显示转发箭头（频道隐藏转发箭头开关优先生效）。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_HIDE_FORWARD_DELETED, "转发列表隐藏已注销账号", "默认关闭。开启后转发消息时的聊天列表不显示已注销的账号。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_RICH_TOGGLE, "富文本 / 纯文本切换按钮", "默认开启。开启后输入框检测到文本时显示富文本与纯文本切换按钮；关闭后隐藏该按钮。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_SHOW_LINK_PREVIEW, "显示消息链接预览", "默认开启。开启后已发送消息中的链接预览卡片正常显示；关闭后仅隐藏显示，不影响发送消息时的链接预览生成。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_CHANNEL_JOIN_BUTTON, "未加入频道底栏显示加入频道", "默认关闭。开启后，未加入的频道底栏默认按钮由「添加到新闻」改为「加入频道」，点击后按普通加入频道处理；不在新闻中的频道使用普通静音按钮。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_SHOW_PROXY_BUTTON, "常驻显示代理按钮", "默认关闭。开启后在聊天列表顶栏和频道底栏常驻显示代理按钮，长按输入框表情按钮可跳转代理设置；关闭恢复原版样式。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_CHAT_LIST_TYPE_ICONS, "聊天列表显示类型图标", "默认关闭。开启后在聊天列表昵称前显示频道/群组/机器人图标。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_CHAT_SHARED_ISLAND, "桌面风格全宽栏", "默认关闭。开启后聊天顶栏、置顶列表、频道底栏、聊天列表顶栏/底栏和横幅使用全宽直角背景，背景色延伸到状态栏与系统导航栏；切换后部分界面需重启或重进生效。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_FAST_SCROLLBAR, "快速滚动条", "默认开启。开启后在聊天列表、聊天记录和缓存列表显示可拖动的快速滚动条，并隐藏原版滚动条；关闭恢复原版滚动条。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_VKUI_ICONS, "VKUI 图标包", "默认关闭。开启后使用 Catogram 风格的 VKUI 图标包替换部分应用图标，切换后自动重启应用生效。"));
        items.add(new ItemInner(VIEW_TYPE_SETTINGS, ID_FORWARD_MENU_INTERFACE, "消息菜单转发界面", forwardInterfaceLabel(true)));
        items.add(new ItemInner(VIEW_TYPE_SETTINGS, ID_FORWARD_ARROW_INTERFACE, "消息右侧转发箭头界面", forwardInterfaceLabel(false)));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_HIDE_NAME_BADGES, "昵称旁定制emoji替换为会员星号", "默认关闭。开启后昵称旁的自定义emoji状态替换为会员星号标识，会员星标正常显示，已验证/官方标识保留。"));
        items.add(new ItemInner(VIEW_TYPE_SETTINGS, ID_LANG, "软件语言代码", TranslateAlert2.getToLanguage()));
        items.add(new ItemInner(VIEW_TYPE_SHADOW, 0, null));
        items.add(new ItemInner(VIEW_TYPE_HEADER, 0, "Stories"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_STORIES, "Stories 触控增强", "开启后单击显示/隐藏界面，视频双击切换播放/暂停，并支持双指缩放拖动。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_STORY_DATE_IN_LIST, "Stories 列表显示发布时间", "默认开启。在资料页等 Stories 缩略图左上角显示发布时间，避让右下角阅读量。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_MEDIA_LIST_DATE, "媒体列表显示发送时间", "默认开启。在聊天/资料页的媒体列表缩略图左上角显示消息发送时间。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_HIDE_PROFILE_STORIES, "资料页屏蔽故事和头像标记位置", "默认关闭。开启后资料页不显示故事列表，也不显示头像上的故事标记位置。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_STORIES_NO_BACKGROUND, "Stories 不填充背景", "默认关闭。开启后故事图片按原始比例上传和显示，不再自动在空白处填充模糊背景；旧故事不受影响。"));
        items.add(new ItemInner(VIEW_TYPE_SHADOW, 0, null));
        items.add(new ItemInner(VIEW_TYPE_HEADER, 0, "关于"));
        items.add(new ItemInner(VIEW_TYPE_SETTINGS, ID_GITHUB, "GitHub 源码", "PersueMyFuture/AnMessenger"));
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    private static class ItemInner extends AdapterWithDiffUtils.Item {
        public CharSequence text;
        public CharSequence value;
        public int id;

        public ItemInner(int viewType, int id, CharSequence text) {
            this(viewType, id, text, null);
        }

        public ItemInner(int viewType, int id, CharSequence text, CharSequence value) {
            super(viewType, false);
            this.id = id;
            this.text = text;
            this.value = value;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            ItemInner item = (ItemInner) o;
            return id == item.id && viewType == item.viewType && Objects.equals(text, item.text) && Objects.equals(value, item.value);
        }
    }

    private class ListAdapter extends AdapterWithDiffUtils {
        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view;
            if (viewType == VIEW_TYPE_HEADER) {
                view = new HeaderCell(getContext());
            } else if (viewType == VIEW_TYPE_CHECK || viewType == VIEW_TYPE_MULTILINE) {
                view = new TextCheckCell(getContext());
            } else if (viewType == VIEW_TYPE_SETTINGS) {
                view = new TextSettingsCell(getContext());
            } else {
                view = new TextInfoPrivacyCell(getContext());
            }
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (position < 0 || position >= items.size()) return;
            ItemInner item = items.get(position);
            final boolean divider = position + 1 < items.size() && items.get(position + 1).viewType == item.viewType;
            if (holder.getItemViewType() == VIEW_TYPE_HEADER) {
                ((HeaderCell) holder.itemView).setText(item.text);
            } else if (holder.getItemViewType() == VIEW_TYPE_SHADOW) {
                TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                cell.setFixedSize(12);
                cell.setText(null);
            } else if (holder.getItemViewType() == VIEW_TYPE_MULTILINE) {
                TextCheckCell cell = (TextCheckCell) holder.itemView;
                cell.setTextAndValue(item.text.toString(), item.value != null ? item.value.toString() : "", true, divider);
            } else if (holder.getItemViewType() == VIEW_TYPE_SETTINGS) {
                TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                cell.setTextAndValue(item.text, item.value, divider);
            } else if (holder.getItemViewType() == VIEW_TYPE_CHECK) {
                TextCheckCell cell = (TextCheckCell) holder.itemView;
                boolean checked;
                if (item.id == ID_MANUAL) {
                    checked = OtherFeatures.isDndManual();
                } else if (item.id == ID_DND) {
                    checked = OtherFeatures.isDndEnabled();
                } else if (item.id == ID_MODE_SILENT) {
                    checked = OtherFeatures.getDndMode() == OtherFeatures.MODE_SILENT;
                } else if (item.id == ID_MODE_DEFER) {
                    checked = OtherFeatures.getDndMode() == OtherFeatures.MODE_DEFER;
                } else if (item.id == ID_SPEED) {
                    checked = OtherFeatures.isShowSpeed();
                } else if (item.id == ID_STORIES) {
                    checked = OtherFeatures.isStoriesTouch();
                } else if (item.id == ID_GIF) {
                    checked = OtherFeatures.isGifVideoUi();
                } else if (item.id == ID_MX) {
                    checked = OtherFeatures.isMxPlayerGestures();
                } else if (item.id == ID_PULL) {
                    checked = OtherFeatures.isPullDownNext();
                } else if (item.id == ID_UNARCHIVE_SWIPE) {
                    checked = OtherFeatures.isDisableUnarchiveSwipe();
                } else if (item.id == ID_HIDE_NAV) {
                    checked = OtherFeatures.isHideMediaNav();
                } else if (item.id == ID_STREAM_ALL_VIDEO) {
                    checked = SharedConfig.streamAllVideo;
                } else if (item.id == ID_DOWNLOAD_BUILTIN_PLAYER) {
                    checked = OtherFeatures.isDownloadBuiltinPlayer();
                } else if (item.id == ID_REMIND) {
                    checked = OtherFeatures.isRemindersEnabled();
                } else if (item.id == ID_SEND_AS) {
                    checked = OtherFeatures.showSendAsButton();
                } else if (item.id == ID_HASHTAG) {
                    checked = OtherFeatures.isHashtagSearchInChat();
                } else if (item.id == ID_READ_TIME) {
                    checked = OtherFeatures.isReadTimeEnabled();
                } else if (item.id == ID_DOUBLE_TAP_TEXT) {
                    checked = OtherFeatures.isDoubleTapFullTextEnabled();
                } else if (item.id == ID_BUBBLE_AVATARS) {
                    checked = OtherFeatures.isBubbleAvatarsEnabled();
                } else if (item.id == ID_ONLINE_DOT) {
                    checked = OtherFeatures.isOnlineDotEnabled();
                } else if (item.id == ID_HIDE_REACTIONS) {
                    checked = OtherFeatures.isHideReactionsEnabled();
                } else if (item.id == ID_ALWAYS_SHOW_PAGEDOWN) {
                    checked = OtherFeatures.isAlwaysShowPagedownEnabled();
                } else if (item.id == ID_CONFIRM_OPEN_LINK) {
                    checked = OtherFeatures.isConfirmOpenLinkEnabled();
                } else if (item.id == ID_PROFILE_SANITIZE) {
                    return;
                } else if (item.id == ID_SEND_ERROR_DIALOG) {
                    checked = OtherFeatures.isSendErrorDialogEnabled();
                } else if (item.id == ID_STORY_DATE_IN_LIST) {
                    checked = OtherFeatures.isStoryDateInListEnabled();
                } else if (item.id == ID_MEDIA_LIST_DATE) {
                    checked = OtherFeatures.isMediaListDateEnabled();
                } else if (item.id == ID_HIDE_PROFILE_STORIES) {
                    checked = OtherFeatures.isHideProfileStories();
                } else if (item.id == ID_STORIES_NO_BACKGROUND) {
                    checked = OtherFeatures.isStoriesNoBackground();
                } else if (item.id == ID_HIDE_CHATLIST_HOT_BANNER) {
                    checked = OtherFeatures.isHideChatListHotBanner();
                } else if (item.id == ID_SHOW_WATERMARK) {
                    checked = OtherFeatures.isWatermarkEnabled();
                } else if (item.id == ID_HIDE_CHANNEL_FORWARD_ARROW) {
                    checked = OtherFeatures.isHideChannelForwardArrowEnabled();
                } else if (item.id == ID_HIDE_CHANNEL_FORWARD_QUICK_SHARE) {
                    checked = OtherFeatures.isHideChannelForwardQuickShareEnabled();
                } else if (item.id == ID_SHOW_ALL_FORWARD_ARROW) {
                    checked = OtherFeatures.isShowAllForwardArrowEnabled();
                } else if (item.id == ID_CHANNEL_JOIN_BUTTON) {
                    checked = OtherFeatures.isChannelJoinButtonEnabled();
                } else if (item.id == ID_SHOW_PROXY_BUTTON) {
                    checked = OtherFeatures.isShowProxyButtonEnabled();
                } else if (item.id == ID_CHAT_LIST_TYPE_ICONS) {
                    checked = OtherFeatures.isChatListTypeIconsEnabled();
                } else if (item.id == ID_CHAT_SHARED_ISLAND) {
                    checked = OtherFeatures.isChatSharedIslandEnabled();
                } else if (item.id == ID_HIDE_FORWARD_DELETED) {
                    checked = OtherFeatures.isHideForwardDeletedEnabled();
                } else if (item.id == ID_RICH_TOGGLE) {
                    checked = OtherFeatures.isRichToggleEnabled();
                } else if (item.id == ID_SHOW_LINK_PREVIEW) {
                    checked = OtherFeatures.isShowLinkPreviewEnabled();
                } else if (item.id == ID_VKUI_ICONS) {
                    checked = OtherFeatures.isVkuiIconsEnabled();
                } else if (item.id == ID_FAST_SCROLLBAR) {
                    checked = OtherFeatures.isFastScrollbarEnabled();
                } else if (item.id == ID_HIDE_NAME_BADGES) {
                    checked = OtherFeatures.isHideNameBadges();
                } else {
                    return;
                }
                if (!TextUtils.isEmpty(item.value)) {
                    cell.setTextAndValueAndCheck(item.text.toString(), item.value.toString(), checked, true, divider);
                } else {
                    cell.setTextAndCheck(item.text, checked, divider);
                }
            }
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return holder.getItemViewType() == VIEW_TYPE_CHECK || holder.getItemViewType() == VIEW_TYPE_MULTILINE || holder.getItemViewType() == VIEW_TYPE_SETTINGS;
        }

        @Override
        public int getItemViewType(int position) {
            if (position < 0 || position >= items.size()) return 0;
            return items.get(position).viewType;
        }
    }

    @Nullable
    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }
}
