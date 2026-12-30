package com.exteragram.messenger.preferences.chats

import android.content.Context
import android.graphics.drawable.Drawable
import android.view.View
import androidx.core.content.ContextCompat
import com.exteragram.messenger.groupMessageMenu
import com.exteragram.messenger.preferences.BasePreferencesActivity
import com.exteragram.messenger.preferences.components.preview.MessageMenuPreviewCell
import com.exteragram.messenger.utils.chats.MessageMenuItem
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

/** UX28: order of the message menu items. */
class MessageMenuOrderActivity : BasePreferencesActivity() {

    companion object {
        private const val PREVIEW_ID = 1
        private const val RESET_ID = 2
        private const val ITEM_BASE_ID = 100
    }

    private lateinit var previewCell: MessageMenuPreviewCell
    private var reorderIcon: Drawable? = null

    override fun getTitle(): String = getString(R.string.WgMessageMenuOrder)

    override fun createView(context: Context): View {
        previewCell = MessageMenuPreviewCell(context)
        val view = super.createView(context)
        listView.allowReorder(true)
        listView.listenReorder(this::onReorder)
        return view
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        reorderIcon = reorderIcon ?: ContextCompat.getDrawable(context, R.drawable.list_reorder)
        items.add(UItem.asCustom(PREVIEW_ID, previewCell))
        items.add(UItem.asShadow(if (groupMessageMenu) getString(R.string.WgMessageMenuOrderGrouped) else null))

        adapter.whiteSectionStart()
        items.add(UItem.asHeader(getString(R.string.WgMessageMenuOrderItems)))
        adapter.reorderSectionStart()
        MessageMenuItem.ordered().filter { it.isShown }.forEach {
            items.add(uButton(ITEM_BASE_ID + it.ordinal, getString(it.title), it.icon, searchable = false).apply {
                object2 = reorderIcon
            })
        }
        adapter.reorderSectionEnd()
        adapter.whiteSectionEnd()
        items.add(UItem.asShadow(getString(R.string.WgMessageMenuOrderInfo)))

        if (MessageMenuItem.isCustom()) {
            items.add(uButton(RESET_ID, getString(R.string.WgMessageMenuOrderReset), R.drawable.msg_reset, searchable = false))
            items.add(UItem.asShadow(null))
        }
    }

    private fun onReorder(sectionId: Int, uItems: ArrayList<UItem>) {
        if (sectionId != 0) return
        MessageMenuItem.setOrder(uItems.mapNotNull { MessageMenuItem.entries.getOrNull(it.id - ITEM_BASE_ID) })
        refresh()
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id != RESET_ID) return
        MessageMenuItem.resetOrder()
        refresh()
    }

    private fun refresh() {
        previewCell.update()
        listView.adapter?.update(true)
    }
}
