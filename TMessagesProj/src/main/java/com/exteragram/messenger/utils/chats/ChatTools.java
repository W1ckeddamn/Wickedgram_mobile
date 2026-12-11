package com.exteragram.messenger.utils.chats;

import static org.telegram.messenger.LocaleController.getString;
import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.Dialog;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.EditText;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.utils.StealthMode;
import com.google.re2j.Pattern;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import javax.net.ssl.HttpsURLConnection;

/** Local search never enters Telegram's server-side search field. */
public final class ChatTools {
    private static final org.telegram.messenger.DispatchQueue LOOKUPS = new org.telegram.messenger.DispatchQueue("wgIpLookup");
    private final ChatActivity chat;
    private final int account;
    private final long owner;
    private final long dialog;
    private AlertDialog active;

    public ChatTools(ChatActivity chat) {
        this.chat = chat;
        account = chat.getCurrentAccount();
        owner = UserConfig.getInstance(account).getClientUserId();
        dialog = chat.getDialogId();
    }

    private boolean live() {
        return !chat.isFinished && chat.getParentActivity() != null && !chat.isPaused()
                && StealthMode.isUnlocked() && dialog == chat.getDialogId() && account == chat.getCurrentAccount()
                && UserConfig.selectedAccount == account && owner != 0 && UserConfig.getInstance(account).getClientUserId() == owner;
    }

    public void close() {
        if (active != null) active.dismiss();
        active = null;
    }

    private AlertDialog.Builder builder(int title) {
        return new AlertDialog.Builder(chat.getContext(), chat.getResourceProvider()).setTitle(getString(title));
    }

    private void show(AlertDialog.Builder builder) {
        if (!live()) return;
        AlertDialog next = builder.create();
        active = next;
        if (chat.showDialog(next, ignored -> {
            if (active == next) active = null;
        }) == null) active = null;
    }

    public void search(String value) {
        if (!live() || !ExteraConfig.getChatRegexSearch()) return;
        EditText field = new EditText(chat.getContext());
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setHint(getString(R.string.WgRegexHint));
        field.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, chat.getResourceProvider()));
        field.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText, chat.getResourceProvider()));
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(256)});
        field.setPadding(dp(22), dp(12), dp(22), dp(12));
        field.setText(value);
        field.setSelection(field.length());
        show(builder(R.string.WgRegexSearch).setView(field)
                .setPositiveButton(getString(R.string.Search), null)
                .setNeutralButton(getString(R.string.WgRegexPresets), (d, i) -> presets())
                .setNegativeButton(getString(R.string.Save), null));
        if (active == null) return;
        for (int button : new int[]{Dialog.BUTTON_POSITIVE, Dialog.BUTTON_NEGATIVE}) {
            active.getButton(button).setOnClickListener(v -> {
                if (!live() || !ExteraConfig.getChatRegexSearch()) return;
                String query = field.getText().toString();
                Pattern compiled = ChatPattern.compile(query);
                if (compiled == null) {
                    field.setError(getString(R.string.WgRegexInvalid));
                    return;
                }
                if (button == Dialog.BUTTON_POSITIVE) {
                    find(query, compiled);
                } else {
                    var saved = ChatPattern.presets(ExteraConfig.getChatRegexPresets());
                    if (!saved.contains(query)) {
                        if (saved.size() >= ChatPattern.LIMIT) {
                            field.setError(getString(R.string.WgRegexFull));
                            return;
                        }
                        saved.add(query);
                        ExteraConfig.setChatRegexPresets(String.join("\n", saved));
                    }
                    presets();
                }
            });
        }
    }

    private void presets() {
        if (!live() || !ExteraConfig.getChatRegexSearch()) return;
        List<String> names = new ArrayList<>();
        for (int label : new int[]{R.string.WgRegexLinks, R.string.WgRegexMentions, R.string.WgRegexPhones,
                R.string.WgRegexMail, R.string.WgRegexTags}) names.add(getString(label));
        int count = names.size();
        var saved = ChatPattern.presets(ExteraConfig.getChatRegexPresets());
        names.addAll(saved);
        show(builder(R.string.WgRegexPresets).setItems(names.toArray(new String[0]), (d, i) -> {
            if (i < count) {
                search(ChatPattern.EXAMPLES[i]);
                return;
            }
            String selected = saved.get(i - count);
            show(builder(R.string.WgRegexPresets).setMessage(selected)
                    .setPositiveButton(getString(R.string.Search), (a, b) -> search(selected))
                    .setNegativeButton(getString(R.string.Delete), (a, b) -> {
                        if (!live() || !ExteraConfig.getChatRegexSearch()) return;
                        var updated = ChatPattern.presets(ExteraConfig.getChatRegexPresets());
                        updated.remove(selected);
                        ExteraConfig.setChatRegexPresets(String.join("\n", updated));
                        presets();
                    }));
        }).setNegativeButton(getString(R.string.Back), (d, i) -> search("")));
    }

    private record Row(int id, long peer, String text) {}

    private void find(String query, Pattern compiled) {
        var snapshot = new ArrayList<Row>();
        for (MessageObject m : chat.messages) {
            if (m == null || m.currentAccount != account || m.messageOwner == null || m.deleted || m.isSponsored()
                    || m.getId() == 0 || m.messageOwner.message == null || m.messageOwner.message.isEmpty()) continue;
            if (m.getDialogId() == dialog || m.getDialogId() == chat.getMergeDialogId()) {
                snapshot.add(new Row(m.getId(), m.getDialogId(), m.messageOwner.message));
            }
        }
        show(builder(R.string.WgRegexSearch).setMessage(getString(R.string.Search) + "…")
                .setNegativeButton(getString(R.string.Cancel), null));
        AlertDialog pending = active;
        if (pending == null) return;
        Utilities.searchQueue.postRunnable(() -> {
            List<Row> matches = new ArrayList<>();
            for (Row row : snapshot) {
                if (compiled.matcher(row.text).find()) matches.add(row);
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (live() && pending == active && pending.isShowing()) results(query, matches, 0);
            });
        });
    }

    private void results(String query, List<Row> rows, int start) {
        if (!live() || !ExteraConfig.getChatRegexSearch()) return;
        int end = Math.min(rows.size(), start + 20);
        var list = builder(R.string.WgRegexSearch).setNegativeButton(getString(R.string.Edit), (d, i) -> search(query));
        if (rows.isEmpty()) {
            show(list.setMessage(getString(R.string.NoResult)));
            return;
        }
        String[] labels = new String[end - start];
        for (int i = start; i < end; i++) {
            String text = rows.get(i).text;
            labels[i - start] = (i + 1) + ". " + text.substring(0, Math.min(100, text.length())).replace('\n', ' ');
        }
        list.setTitle((start + 1) + "–" + end + " / " + rows.size());
        list.setItems(labels, (d, i) -> {
            if (!live() || !ExteraConfig.getChatRegexSearch()) return;
            Row row = rows.get(start + i);
            for (MessageObject message : chat.messages) {
                if (message != null && !message.deleted && message.getId() == row.id && message.getDialogId() == row.peer) {
                    chat.scrollToMessageId(row.id, 0, false, row.peer == dialog ? 0 : 1, true, 0);
                    break;
                }
            }
        });
        if (end < rows.size()) list.setPositiveButton(getString(R.string.Next), (d, i) -> results(query, rows, end));
        if (start > 0) list.setNeutralButton(getString(R.string.Back), (d, i) -> results(query, rows, start - 20));
        show(list);
    }

    public void ip(String text) {
        if (!live() || !ExteraConfig.getChatIpInfo()) return;
        List<String> ips = ChatPattern.addresses(text);
        if (ips.size() == 1) confirm(ips.get(0));
        else if (!ips.isEmpty()) show(builder(R.string.WgIpInfo).setItems(ips.toArray(new String[0]), (d, i) -> confirm(ips.get(i))));
    }

    private void confirm(String ip) {
        show(builder(R.string.WgIpInfo).setMessage(ip + "\n\n" + getString(R.string.WgIpAsk))
                .setNeutralButton(getString(R.string.Copy), (d, i) -> {
                    if (live()) AndroidUtilities.addToClipboard(ip);
                })
                .setNegativeButton(getString(R.string.Cancel), null)
                .setPositiveButton(getString(R.string.WgIpLookup), (d, i) -> lookup(ip)));
    }

    private void lookup(String ip) {
        if (!live() || !ExteraConfig.getChatIpInfo()) return;
        show(builder(R.string.WgIpInfo).setMessage(ip + "…").setNegativeButton(getString(R.string.Cancel), null));
        AlertDialog pending = active;
        if (pending == null) return;
        LOOKUPS.postRunnable(() -> {
            JSONObject response = request(ip);
            AndroidUtilities.runOnUIThread(() -> {
                if (!live() || !ExteraConfig.getChatIpInfo() || pending != active || !pending.isShowing()) return;
                List<String> labels = new ArrayList<>(), values = new ArrayList<>();
                labels.add(ip);
                values.add(ip);
                if (response != null && response.optBoolean("success")) {
                    List<String> location = new ArrayList<>();
                    for (String field : new String[]{"country", "region", "city"}) {
                        if (!response.optString(field).isEmpty()) location.add(response.optString(field));
                    }
                    JSONObject network = response.optJSONObject("connection"), zone = response.optJSONObject("timezone");
                    int[] keys = {R.string.WgIpLocation, R.string.WgIpProvider, R.string.WgIpOrg, R.string.WgIpDomain, R.string.WgIpZone};
                    String[] info = {String.join(", ", location), network == null ? "" : network.optString("isp"),
                            network == null ? "" : network.optString("org"), network == null ? "" : network.optString("domain"),
                            zone == null ? "" : zone.optString("id")};
                    for (int i = 0; i < keys.length; i++) {
                        if (!info[i].isEmpty() && !"null".equals(info[i])) {
                            labels.add(getString(keys[i]) + " · " + info[i]);
                            values.add(info[i]);
                        }
                    }
                }
                show(builder(values.size() == 1 ? R.string.WgIpFailed : R.string.WgIpInfo)
                        .setItems(labels.toArray(new String[0]), (d, i) -> {
                            if (live()) AndroidUtilities.addToClipboard(values.get(i));
                        }));
            });
        });
    }

    private static JSONObject request(String ip) {
        HttpsURLConnection connection = null;
        try {
            connection = (HttpsURLConnection) new URL("https://ipwho.is/" + ip).openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setInstanceFollowRedirects(false);
            if (connection.getResponseCode() != 200) return null;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder body = new StringBuilder();
                char[] data = new char[2048];
                for (int n; (n = reader.read(data)) != -1;) {
                    if (body.length() + n > 65536) return null;
                    body.append(data, 0, n);
                }
                return new JSONObject(body.toString());
            }
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
