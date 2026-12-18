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
import org.telegram.messenger.OtherFeatures;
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
    private static final int ID_GITHUB = 13;
    private static final int ID_GIF = 13;
    private static final int ID_HASHTAG = 14;
    private static final int ID_MX = 15;
    private static final int ID_PULL = 16;
    private static final int ID_UNARCHIVE_SWIPE = 17;
    private static final int ID_READ_TIME = 18;
    private static final int ID_LANG = 19;
    private static final int ID_USERID = 20;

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
                    Browser.openUrl(getParentActivity(), "https://github.com/PersueMyFuture/TelegramWeb");
                }
            } else if (item.id == ID_LANG) {
                showLangCodeDialog();
            } else if (item.id == ID_USERID) {
                showUserIdOverrideDialog();
            } else if (item.id == ID_START) {
                showTimePicker(true, (TextSettingsCell) view);
            } else if (item.id == ID_END) {
                showTimePicker(false, (TextSettingsCell) view);
            }
        });

        rebuild();
        return fragmentView;
    }


    private void showUserIdOverrideDialog() {
        if (getParentActivity() == null) {
            return;
        }
        EditTextBoldCursor edit = new EditTextBoldCursor(getParentActivity());
        edit.setText(MessagesController.getGlobalMainSettings().getString("other_manual_peer_ids", ""));
        edit.setSelection(edit.getText().length());
        edit.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText));
        edit.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        edit.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        edit.setCursorSize(dp(20));
        edit.setBackgroundDrawable(Theme.createEditTextDrawable(getParentActivity(), true));
        edit.setMinLines(3);
        edit.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        FrameLayout container = new FrameLayout(getParentActivity());
        container.setPadding(dp(21), dp(12), dp(21), 0);
        container.addView(edit, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        new AlertDialog.Builder(getParentActivity())
                .setTitle("用户名识别ID覆盖")
                .setMessage("每行一条：username=用户/聊天ID（例如 alice=-1001234567890）。优先于在线识别结果。")
                .setView(container)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (d, w) -> {
                    MessagesController.getGlobalMainSettings().edit().putString("other_manual_peer_ids", edit.getText().toString()).apply();
                    Toast.makeText(getParentActivity(), "已保存", Toast.LENGTH_SHORT).show();
                })
                .show();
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
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_REMIND, "消息定时提醒", "开启后，长按聊天中的消息可在菜单里设置「定时提醒」，到点弹出通知，点击通知跳转到该消息。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_SEND_AS, "显示切换发言身份按钮", "关闭后输入框左侧不显示发言身份头像。重新进入聊天生效。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_HASHTAG, "标签搜索在当前聊天", "点击消息里的 #标签 时，直接在当前聊天的搜索页里查找；关闭后恢复为打开公开帖子搜索。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_READ_TIME, "显示已读时间", "开启后在已发送消息的气泡时间后显示本机收到已读回执的大致时间（服务端不提供精确阅读时间；仅记录开启后收到的回执）。"));
        items.add(new ItemInner(VIEW_TYPE_SHADOW, 0, null));
        items.add(new ItemInner(VIEW_TYPE_HEADER, 0, "显示"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_GIF, "GIF 左右翻页", "开启后 GIF 查看器内可左右滑切换上一个/下一个（相册和聊天预览都生效）。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_MX, "视频手势增强 (MX Player)", "开启后视频播放支持：左右滑跳进度、左半屏上下滑调亮度、右半屏上下滑调音量、长按 2 倍速、进度条旁上/下一个按钮；关闭恢复默认。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_PULL, "下拉切换频道/话题", "开启后在频道/话题页顶部继续下拉会跳到下一个未读频道/话题；关闭后不再触发。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_UNARCHIVE_SWIPE, "禁用归档列表滑动取消归档", "开启后在归档聊天列表里左右滑动不会再取消归档，只能通过菜单操作。"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_SPEED, "传输速度显示", "在文件气泡、下载列表和视频播放器日期旁显示当前上传/下载速度。"));
        items.add(new ItemInner(VIEW_TYPE_SETTINGS, ID_LANG, "软件语言代码", TranslateAlert2.getToLanguage()));
        items.add(new ItemInner(VIEW_TYPE_SETTINGS, ID_USERID, "用户名识别ID覆盖", "手动覆盖在线识别结果"));
        items.add(new ItemInner(VIEW_TYPE_SHADOW, 0, null));
        items.add(new ItemInner(VIEW_TYPE_HEADER, 0, "Stories"));
        items.add(new ItemInner(VIEW_TYPE_CHECK, ID_STORIES, "Stories 触控增强", "关闭后 Stories 不支持双指缩放、单击暂停和双击切换播放。"));
        items.add(new ItemInner(VIEW_TYPE_SHADOW, 0, null));
        items.add(new ItemInner(VIEW_TYPE_HEADER, 0, "关于"));
        items.add(new ItemInner(VIEW_TYPE_SETTINGS, ID_GITHUB, "GitHub 源码", "PersueMyFuture/TelegramWeb"));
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
                } else if (item.id == ID_REMIND) {
                    checked = OtherFeatures.isRemindersEnabled();
                } else if (item.id == ID_SEND_AS) {
                    checked = OtherFeatures.showSendAsButton();
                } else if (item.id == ID_HASHTAG) {
                    checked = OtherFeatures.isHashtagSearchInChat();
                } else if (item.id == ID_READ_TIME) {
                    checked = OtherFeatures.isReadTimeEnabled();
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
