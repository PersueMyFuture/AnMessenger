package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.View.MeasureSpec;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessageReminder;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class ReminderListActivity extends BaseFragment {

    private RecyclerListView listView;
    private ListAdapter adapter;
    private final ArrayList<JSONObject> items = new ArrayList<>();
    private final SimpleDateFormat format = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);

        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle("定时提醒");
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == 1) {
                    showCreateCustomReminder();
                }
            }
        });
        simpleActionBar.createMenu().addItem(1, R.drawable.msg_add).setContentDescription("新建提醒");

        fragmentView = new FrameLayout(context);
        FrameLayout frameLayout = (FrameLayout) fragmentView;
        fragmentView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

        listView = new RecyclerListView(context);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setVerticalScrollBarEnabled(false);
        listView.setAdapter(adapter = new ListAdapter());
        listView.setPadding(0, 0, 0, 0);
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        listView.setOnItemClickListener((view, position) -> {
            if (adapter.isRow(position)) {
                final JSONObject object = adapter.getItem(position);
                if (object.optLong("d") != 0) {
                    openChat(object);
                }
            }
        });
        listView.setOnItemLongClickListener((view, position) -> {
            if (!adapter.isRow(position)) {
                return false;
            }
            final JSONObject object = adapter.getItem(position);
            AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
            builder.setTitle("定时提醒");
            builder.setItems(new CharSequence[]{"修改提醒时间", "删除提醒"}, (dialog, which) -> {
                if (which == 0) {
                    editReminderTime(object);
                } else {
                    MessageReminder.cancel(ApplicationLoader.applicationContext, object.optLong("d"), object.optInt("m"));
                    loadItems();
                }
            });
            builder.setNegativeButton("取消", null);
            showDialog(builder.create());
            return true;
        });

        loadItems();
        return fragmentView;
    }

    private void openChat(JSONObject object) {
        try {
            android.content.Intent intent = new android.content.Intent(ApplicationLoader.applicationContext, org.telegram.ui.LaunchActivity.class);
            intent.setAction("com.tmessages.openchat" + Math.random() + Integer.MAX_VALUE);
            intent.setFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP);
            long dialogId = object.optLong("d");
            if (dialogId > 0) {
                intent.putExtra("userId", dialogId);
            } else {
                intent.putExtra("chatId", -dialogId);
            }
            intent.putExtra("message_id", object.optInt("m"));
            intent.putExtra("currentAccount", object.optInt("a"));
            getParentActivity().startActivity(intent);
        } catch (Exception ignore) {
        }
    }

    private void editReminderTime(JSONObject object) {
        final Context context = getParentActivity();
        if (context == null) {
            return;
        }
        AlertsCreator.createScheduleDatePickerDialog(context, "提醒时间", object.optLong("d"), -1, true, (notify, scheduleDate, repeatPeriod) -> {
            try {
                MessageReminder.schedule(ApplicationLoader.applicationContext, object.optInt("a"), object.optLong("d"), object.optInt("m"), object.optString("x"), scheduleDate * 1000L);
                loadItems();
            } catch (Exception ignore) {
            }
        }, null).show();
    }

    private void loadItems() {
        items.clear();
        final JSONArray list = MessageReminder.getList();
        for (int i = 0; i < list.length(); i++) {
            JSONObject object = list.optJSONObject(i);
            if (object != null) {
                items.add(object);
            }
        }
        items.sort((a, b) -> Long.compare(a.optLong("t"), b.optLong("t")));
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (adapter != null) {
            loadItems();
        }
    }

    private String sourceOf(JSONObject object) {
        final long dialogId = object.optLong("d");
        if (dialogId == 0) {
            return "自定义提醒";
        }
        try {
            final int account = object.optInt("a");
            final MessagesController controller = MessagesController.getInstance(account);
            if (dialogId > 0) {
                final TLGen_User user = controller.getUser(dialogId);
                return user == null ? "私聊" : ContactsController.formatName(user.first_name, user.last_name);
            }
            final TLGen_Chat chat = controller.getChat(-dialogId);
            return chat == null ? "群组" : chat.title;
        } catch (Exception e) {
            return "聊天";
        }
    }

    private void showCreateCustomReminder() {
        final Context context = getParentActivity();
        if (context == null) {
            return;
        }
        final EditText editText = new EditText(context);
        editText.setHint("提醒内容");
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editText.setSingleLine(false);
        editText.setHorizontallyScrolling(false);
        editText.setImeOptions(EditorInfo.IME_FLAG_NO_ENTER_ACTION);
        editText.setMinLines(3);
        editText.setMaxLines(8);
        editText.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        editText.setTextSize(16);
        final FrameLayout container = new FrameLayout(context);
        container.setPadding(dp(20), dp(8), dp(20), 0);
        container.addView(editText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        final AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("自定义提醒");
        builder.setView(container);
        builder.setPositiveButton("下一步", (dialog, which) -> {
            final String text = editText.getText().toString().trim();
            if (TextUtils.isEmpty(text)) {
                return;
            }
            AlertsCreator.createScheduleDatePickerDialog(context, "提醒时间", 0, -1, true, (notify, scheduleDate, repeatPeriod) -> {
                MessageReminder.schedule(ApplicationLoader.applicationContext, 0, 0, 0, text, scheduleDate * 1000L);
                loadItems();
            }, null).show();
        });
        builder.setNegativeButton("取消", null);
        showDialog(builder.create());
    }

    private class ReminderCell extends android.widget.LinearLayout {
        private final TextView textView;
        private final TextView subtitleView;
        private final Paint dividerPaint = new Paint();
        private boolean divider;
        private final Paint backgroundPaint = new Paint();

        ReminderCell(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setWillNotDraw(false);
            setPadding(dp(21), dp(10), dp(21), dp(10));
            backgroundPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            dividerPaint.setColor(Theme.getColor(Theme.key_divider));
            textView = new TextView(context);
            textView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15);
            textView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            textView.setMaxLines(4);
            textView.setEllipsize(TextUtils.TruncateAt.END);
            addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            subtitleView = new TextView(context);
            subtitleView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 12);
            subtitleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText3));
            subtitleView.setSingleLine(true);
            subtitleView.setEllipsize(TextUtils.TruncateAt.END);
            addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 3, 0, 0));
        }

        void set(String text, String subtitle, boolean divider) {
            this.divider = divider;
            textView.setText(text);
            subtitleView.setText(subtitle);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawRect(0, 0, getMeasuredWidth(), getMeasuredHeight(), backgroundPaint);
            if (divider) {
                canvas.drawRect(dp(21), getMeasuredHeight() - 1, getMeasuredWidth(), getMeasuredHeight(), dividerPaint);
            }
        }
    }

    private class ListAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        private static final int VIEW_TYPE_HEADER = 0;
        private static final int VIEW_TYPE_ROW = 1;
        private static final int VIEW_TYPE_INFO = 2;

        boolean isRow(int position) {
            return position >= 1 && position <= items.size();
        }

        JSONObject getItem(int position) {
            return items.get(position - 1);
        }

        @Override
        public int getItemCount() {
            return items.isEmpty() ? 2 : items.size() + 2;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == 0) {
                return VIEW_TYPE_HEADER;
            }
            if (items.isEmpty() || position == items.size() + 1) {
                return VIEW_TYPE_INFO;
            }
            return VIEW_TYPE_ROW;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view;
            switch (viewType) {
                case VIEW_TYPE_HEADER:
                    view = new HeaderCell(parent.getContext());
                    break;
                case VIEW_TYPE_INFO:
                    view = new TextInfoPrivacyCell(parent.getContext());
                    break;
                default:
                    view = new ReminderCell(parent.getContext());
                    break;
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            switch (holder.getItemViewType()) {
                case VIEW_TYPE_HEADER: {
                    HeaderCell cell = (HeaderCell) holder.itemView;
                    cell.setText("已设置的提醒 (" + items.size() + ")");
                    break;
                }
                case VIEW_TYPE_INFO: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    cell.setText(items.isEmpty()
                            ? "还没有定时提醒。在聊天里打开消息菜单，选择「定时提醒」即可添加。"
                            : "点击提醒可跳转到对应消息，长按可删除。");
                    break;
                }
                case VIEW_TYPE_ROW: {
                    JSONObject object = getItem(position);
                    ReminderCell cell = (ReminderCell) holder.itemView;
                    String text = object.optString("x");
                    if (text == null || text.isEmpty()) {
                        text = "这条消息";
                    }
                    cell.set(text, format.format(new Date(object.optLong("t"))) + "    " + sourceOf(object), position < items.size());
                    break;
                }
            }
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
