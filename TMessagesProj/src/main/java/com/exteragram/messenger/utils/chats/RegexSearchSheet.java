package com.exteragram.messenger.utils.chats;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.preferences.components.ChipsRow;
import com.exteragram.messenger.preferences.components.PeerRow;
import com.google.re2j.Matcher;
import com.google.re2j.Pattern;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.OutlineTextContainerView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Pattern search over the loaded messages of one chat: results follow the text while it is typed. */
@SuppressLint("ViewConstructor")
final class RegexSearchSheet extends BottomSheet {

    private static final int MAX_ROWS = 300;
    private static final int SNIPPET_BEFORE = 24;
    private static final int SNIPPET_LENGTH = 140;
    private static final int[] EXAMPLE_LABELS = {R.string.WgRegexLinks, R.string.WgRegexMentions, R.string.WgRegexPhones,
            R.string.WgRegexMail, R.string.WgRegexTags};

    private record Result(ChatTools.Row row, CharSequence snippet) {
    }

    private final ChatTools tools;
    private final List<ChatTools.Row> messages;
    private final OutlineTextContainerView outline;
    private final EditTextBoldCursor field;
    private final ImageView saveButton;
    private final ChipsRow chips;
    private final TextView status;
    private final UniversalRecyclerView list;
    private final List<String> patterns = new ArrayList<>();
    private List<Result> results = new ArrayList<>();
    private int generation;
    private final Runnable searchRunnable = this::runSearch;

    RegexSearchSheet(Context context, Theme.ResourcesProvider resourcesProvider, ChatTools tools) {
        super(context, true, resourcesProvider);
        this.tools = tools;
        messages = tools.loadedMessages();
        waitingKeyboard = true;
        smoothKeyboardAnimationEnabled = true;
        fixNavigationBar();
        setTitle(getString(R.string.WgRegexSearch), true);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);

        outline = new OutlineTextContainerView(context, resourcesProvider);
        outline.setText(getString(R.string.WgRegexHint));
        field = new EditTextBoldCursor(context) {
            @Override
            protected void onFocusChanged(boolean focused, int direction, Rect previouslyFocusedRect) {
                super.onFocusChanged(focused, direction, previouslyFocusedRect);
                outline.animateSelection(focused ? 1f : 0f);
            }
        };
        field.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        field.setTextColor(getThemedColor(Theme.key_dialogTextBlack));
        field.setCursorColor(getThemedColor(Theme.key_windowBackgroundWhiteInputFieldActivated));
        field.setCursorSize(dp(20));
        field.setCursorWidth(1.5f);
        field.setBackground(null);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(256)});
        field.setPadding(dp(15), 0, dp(52), 0);
        outline.attachEditText(field);
        outline.addView(field, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));

        saveButton = new ImageView(context);
        saveButton.setScaleType(ImageView.ScaleType.CENTER);
        saveButton.setBackground(Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector), 1));
        saveButton.setOnClickListener(v -> toggleSaved());
        outline.addView(saveButton, LayoutHelper.createFrame(48, 48, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 4, 0));
        content.addView(outline, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 56, 16, 6, 16, 4));

        chips = new ChipsRow(context, resourcesProvider, index -> {
            field.setText(patterns.get(index));
            field.setSelection(field.length());
        }).setOnLongClick(this::askDelete);
        content.addView(chips, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        status = new TextView(context);
        status.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        status.setPadding(dp(20), dp(4), dp(20), dp(8));
        content.addView(status, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        list = new UniversalRecyclerView(context, currentAccount, 0, true, this::fillItems, (item, view, position, x, y) -> {
            if (item.object instanceof ChatTools.Row row) {
                tools.open(row);
            }
        }, null, resourcesProvider);
        final int height = Math.min(dp(400), (int) (AndroidUtilities.displaySize.y * 0.42f));
        content.addView(list, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height));
        setCustomView(content);

        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updateChips();
                AndroidUtilities.cancelRunOnUIThread(searchRunnable);
                AndroidUtilities.runOnUIThread(searchRunnable, 200);
            }
        });
        field.setOnEditorActionListener((v, action, event) -> {
            AndroidUtilities.hideKeyboard(field);
            return true;
        });
        updateChips();
        runSearch();
        setOnShowListener(d -> AndroidUtilities.runOnUIThread(() -> {
            field.requestFocus();
            AndroidUtilities.showKeyboard(field);
        }, 80));
    }

    private String query() {
        return field.getText().toString();
    }

    private static List<String> saved() {
        return ChatPattern.presets(ExteraConfig.getChatRegexPresets());
    }

    private void updateChips() {
        patterns.clear();
        patterns.addAll(Arrays.asList(ChatPattern.EXAMPLES));
        patterns.addAll(saved());
        List<CharSequence> titles = new ArrayList<>();
        for (int i = 0; i < patterns.size(); i++) {
            titles.add(i < EXAMPLE_LABELS.length ? getString(EXAMPLE_LABELS[i]) : patterns.get(i));
        }
        final String query = query();
        chips.setChips(titles, patterns.indexOf(query));
        final boolean isSaved = saved().contains(query);
        saveButton.setVisibility(query.isEmpty() || !isSaved && patterns.contains(query) ? View.GONE : View.VISIBLE);
        saveButton.setImageResource(isSaved ? R.drawable.msg_unfave : R.drawable.msg_fave);
        saveButton.setContentDescription(getString(isSaved ? R.string.Delete : R.string.Save));
        saveButton.setColorFilter(new PorterDuffColorFilter(getThemedColor(isSaved ? Theme.key_featuredStickers_addButton : Theme.key_dialogIcon), PorterDuff.Mode.SRC_IN));
    }

    private void toggleSaved() {
        if (!tools.live()) return;
        final String query = query();
        final List<String> saved = saved();
        if (!saved.remove(query)) {
            if (ChatPattern.compile(query) == null) {
                showError(getString(R.string.WgRegexInvalid));
                return;
            }
            if (saved.size() >= ChatPattern.LIMIT) {
                showError(getString(R.string.WgRegexFull));
                return;
            }
            saved.add(query);
        }
        store(saved);
    }

    private void askDelete(int index) {
        if (index < EXAMPLE_LABELS.length) return;
        final String pattern = patterns.get(index);
        new AlertDialog.Builder(getContext(), resourcesProvider)
                .setTitle(pattern)
                .setMessage(getString(R.string.WgRegexDeleteAsk))
                .setPositiveButton(getString(R.string.Delete), (d, w) -> {
                    List<String> saved = saved();
                    saved.remove(pattern);
                    store(saved);
                })
                .setNegativeButton(getString(R.string.Cancel), null)
                .makeRed(AlertDialog.BUTTON_POSITIVE)
                .show();
    }

    private void store(List<String> saved) {
        ExteraConfig.setChatRegexPresets(String.join("\n", saved));
        updateChips();
    }

    private void showStatus(CharSequence text, boolean error) {
        status.setText(text);
        status.setTextColor(getThemedColor(error ? Theme.key_text_RedRegular : Theme.key_dialogTextGray3));
        outline.animateError(error ? 1f : 0f);
    }

    private void showError(CharSequence text) {
        showStatus(text, true);
        AndroidUtilities.shakeView(outline);
    }

    private void runSearch() {
        final int current = ++generation;
        final String query = query();
        final Pattern pattern = ChatPattern.compile(query);
        if (pattern == null) {
            showStatus(query.isEmpty() ? formatString(R.string.WgRegexScope, messages.size()) : getString(R.string.WgRegexInvalid), !query.isEmpty());
            show(new ArrayList<>());
            return;
        }
        final int color = getThemedColor(Theme.key_windowBackgroundWhiteBlueText);
        Utilities.searchQueue.postRunnable(() -> {
            List<Result> found = new ArrayList<>();
            int count = 0;
            for (ChatTools.Row row : messages) {
                Matcher matcher = pattern.matcher(row.text());
                if (matcher.find() && ++count <= MAX_ROWS) {
                    found.add(new Result(row, snippet(row.text(), matcher.start(), matcher.end(), color)));
                }
            }
            final int total = count;
            AndroidUtilities.runOnUIThread(() -> {
                if (current != generation || !isShowing() || !tools.live()) return;
                showStatus(total == 0 ? getString(R.string.NoResult) : formatString(R.string.WgRegexFound, total), false);
                show(found);
            });
        });
    }

    /** One line around the match, with the match coloured. */
    private static CharSequence snippet(String text, int start, int end, int color) {
        final int from = Math.max(0, start - SNIPPET_BEFORE);
        final int to = Math.min(text.length(), from + SNIPPET_LENGTH);
        SpannableStringBuilder line = new SpannableStringBuilder(from > 0 ? "…" : "");
        final int shift = line.length() - from;
        line.append(text.substring(from, to).replace('\n', ' '));
        final int last = Math.min(end, to);
        if (last > start) {
            line.setSpan(new ForegroundColorSpan(color), start + shift, last + shift, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return line;
    }

    private void show(List<Result> found) {
        results = found;
        list.adapter.update(false);
        list.scrollToPosition(0);
    }

    private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (results == null) return;
        for (int i = 0; i < results.size(); i++) {
            final ChatTools.Row row = results.get(i).row();
            final String title = DialogObject.getShortName(row.sender()) + " · " + LocaleController.formatShortDateTime(row.date());
            UItem item = PeerRow.of(i + 1, row.sender(), title, results.get(i).snippet());
            item.object = row;
            items.add(item);
        }
    }

    @Override
    public void dismiss() {
        generation++;
        AndroidUtilities.cancelRunOnUIThread(searchRunnable);
        AndroidUtilities.hideKeyboard(field);
        super.dismiss();
    }
}
