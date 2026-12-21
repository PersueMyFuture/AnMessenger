package org.telegram.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

public class FullTextFragment extends BaseFragment {
    private final CharSequence text;
    private final Runnable onForward;
    private final Runnable onCopy;
    private final Runnable onSave;
    private final Runnable onTranslate;
    private final Runnable onRemind;

    public FullTextFragment(CharSequence text, Runnable onForward, Runnable onCopy, Runnable onSave, Runnable onTranslate, Runnable onRemind) {
        this.text = text;
        this.onForward = onForward;
        this.onCopy = onCopy;
        this.onSave = onSave;
        this.onTranslate = onTranslate;
        this.onRemind = onRemind;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle("全文");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));

        ScrollView scrollView = new ScrollView(context);
        scrollView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        TextView textView = new TextView(context);
        textView.setText(text);
        textView.setTextIsSelectable(true);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        textView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        textView.setTypeface(Typeface.DEFAULT);
        textView.setLineSpacing(AndroidUtilities.dp(4), 1.0f);
        textView.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(16), AndroidUtilities.dp(18), AndroidUtilities.dp(18));
        scrollView.addView(textView, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scrollView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        View divider = new View(context);
        divider.setBackgroundColor(Theme.getColor(Theme.key_divider));
        root.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(1)));
        String[] labels = {"转发", "复制", "收藏", "翻译", "定时提醒"};
        Runnable[] actions = {onForward, onCopy, onSave, onTranslate, onRemind};
        for (int i = 0; i < labels.length; i++) {
            final Runnable action = actions[i];
            TextView btn = new TextView(context);
            btn.setText(labels[i]);
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            btn.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
            btn.setGravity(Gravity.CENTER);
            btn.setPadding(AndroidUtilities.dp(4), AndroidUtilities.dp(14), AndroidUtilities.dp(4), AndroidUtilities.dp(14));
            btn.setOnClickListener(v -> {
                if (action != null) action.run();
            });
            bar.addView(btn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        fragmentView = root;
        return root;
    }
}
