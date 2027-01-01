package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.MessagesController;
import org.telegram.messenger.OtherFeatures;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.util.ArrayList;

public class DndWhitelistActivity extends BaseFragment {

    private RecyclerListView listView;
    private ListAdapter adapter;
    private final ArrayList<Long> ids = new ArrayList<>();

    private static final int VIEW_TYPE_HEADER = 0;
    private static final int VIEW_TYPE_ROW = 1;
    private static final int VIEW_TYPE_INFO = 2;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);

        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle("免打扰白名单");
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == 1) {
                    confirmClear();
                }
            }
        });
        simpleActionBar.createMenu().addItem(1, "清空");

        fragmentView = new FrameLayout(context);
        FrameLayout frameLayout = (FrameLayout) fragmentView;
        fragmentView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

        listView = new RecyclerListView(context);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setVerticalScrollBarEnabled(false);
        listView.setAdapter(adapter = new ListAdapter());
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        listView.setOnItemClickListener((view, position) -> {
            long dialogId = adapter.getId(position);
            if (dialogId == 0) {
                return;
            }
            try {
                android.content.Intent intent = new android.content.Intent(org.telegram.messenger.ApplicationLoader.applicationContext, LaunchActivity.class);
                intent.setAction("com.tmessages.openchat" + Math.random() + Integer.MAX_VALUE);
                intent.setFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP);
                if (dialogId > 0) {
                    intent.putExtra("userId", dialogId);
                } else {
                    intent.putExtra("chatId", -dialogId);
                }
                intent.putExtra("currentAccount", currentAccount);
                getParentActivity().startActivity(intent);
            } catch (Exception ignore) {
            }
        });

        listView.setOnItemLongClickListener((view, position) -> {
            long dialogId = adapter.getId(position);
            if (dialogId == 0) {
                return false;
            }
            AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
            builder.setTitle("移出免打扰白名单");
            builder.setMessage("将「" + getDialogTitle(dialogId) + "」移出免打扰白名单？移出后该聊天在免打扰时段内不再特殊通知。");
            builder.setPositiveButton("移出", (dialog, which) -> {
                OtherFeatures.setDndWhitelisted(dialogId, false);
                loadIds();
            });
            builder.setNegativeButton("取消", null);
            showDialog(builder.create());
            return true;
        });

        loadIds();
        return fragmentView;
    }

    private void loadIds() {
        ids.clear();
        ids.addAll(OtherFeatures.getDndWhitelistIds());
        adapter.notifyDataSetChanged();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (adapter != null) {
            loadIds();
        }
    }

    private void confirmClear() {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("清空白名单");
        builder.setMessage("确定要移出所有免打扰白名单聊天吗？");
        builder.setPositiveButton("清空", (dialog, which) -> {
            for (Long id : new ArrayList<>(ids)) {
                OtherFeatures.setDndWhitelisted(id, false);
            }
            loadIds();
        });
        builder.setNegativeButton("取消", null);
        showDialog(builder.create());
    }

    private CharSequence getDialogTitle(long dialogId) {
        MessagesController controller = MessagesController.getInstance(currentAccount);
        if (dialogId > 0) {
            TLGen_User user = controller.getUser(dialogId);
            if (user != null) {
                return UserObject.getUserName(user);
            }
            return "用户 " + dialogId;
        } else {
            TLGen_Chat chat = controller.getChat(-dialogId);
            if (chat != null && !TextUtils.isEmpty(chat.title)) {
                return chat.title;
            }
            return "群组 " + (-dialogId);
        }
    }

    private class ListAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view;
            if (viewType == VIEW_TYPE_HEADER) {
                view = new HeaderCell(getContext());
            } else if (viewType == VIEW_TYPE_INFO) {
                view = new TextInfoPrivacyCell(getContext());
            } else {
                view = new TextSettingsCell(getContext());
            }
            return new RecyclerListView.Holder(view);
        }

        public long getId(int position) {
            int index = position - 1;
            if (index < 0 || index >= ids.size()) {
                return 0;
            }
            return ids.get(index);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            int viewType = getItemViewType(position);
            if (viewType == VIEW_TYPE_HEADER) {
                ((HeaderCell) holder.itemView).setText(ids.isEmpty() ? "白名单（空）" : "白名单（" + ids.size() + "）");
            } else if (viewType == VIEW_TYPE_INFO) {
                ((TextInfoPrivacyCell) holder.itemView).setText("白名单里的聊天在免打扰时段内仍会正常通知；点击聊天可进入，长按可在聊天菜单里移出白名单。");
            } else {
                TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                long dialogId = ids.get(position - 1);
                cell.setText(getDialogTitle(dialogId), position - 1 < ids.size() - 1);
            }
        }

        @Override
        public int getItemCount() {
            return 2 + ids.size();
        }

        @Override
        public int getItemViewType(int position) {
            if (position == 0) {
                return VIEW_TYPE_HEADER;
            }
            if (position == getItemCount() - 1) {
                return VIEW_TYPE_INFO;
            }
            return VIEW_TYPE_ROW;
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
