package com.exteragram.messenger.preferences.components;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;

import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLObject;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.UserCell;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

/** List row with the avatar, name and a status line of a user or chat of the selected account. */
public final class PeerRow extends UItem.UItemFactory<UserCell> {

    static {
        setup(new PeerRow());
    }

    /**
     * @param name   shown instead of the peer's own name; required when the peer may be unknown
     * @param status second line; null shows the user's live online status
     */
    public static UItem of(int id, long dialogId, CharSequence name, CharSequence status) {
        UItem item = UItem.ofFactory(PeerRow.class);
        item.id = id;
        item.dialogId = dialogId;
        item.text = name;
        item.subtext = status;
        return item;
    }

    public static TLObject resolve(long dialogId) {
        MessagesController controller = MessagesController.getInstance(UserConfig.selectedAccount);
        return dialogId > 0 ? controller.getUser(dialogId) : controller.getChat(-dialogId);
    }

    @Override
    public UserCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
        return new UserCell(context, 6, 0, false, resourcesProvider);
    }

    @Override
    public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
        TLObject peer = resolve(item.dialogId);
        CharSequence status = item.subtext;
        if (peer == null && status == null) {
            status = "ID " + Math.abs(item.dialogId);
        }
        ((UserCell) view).setData(peer, item.text, status, 0, divider);
    }

    @Override
    public boolean equals(UItem a, UItem b) {
        return a.id == b.id && a.dialogId == b.dialogId;
    }

    @Override
    public boolean contentsEquals(UItem a, UItem b) {
        // A null status is live, so such a row is always bound again.
        return a.subtext != null && TextUtils.equals(a.subtext, b.subtext) && TextUtils.equals(a.text, b.text);
    }
}
