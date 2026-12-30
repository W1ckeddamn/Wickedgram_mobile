package com.exteragram.messenger.preferences.appearance

import android.content.Context
import android.view.View
import com.exteragram.messenger.preferences.BasePreferencesActivity
import com.exteragram.messenger.preferences.components.preview.QuickActionsPreviewCell
import com.exteragram.messenger.utils.QuickActions
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.MediaDataController
import org.telegram.messenger.R
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

/** SET12: which actions the app icon offers, and pinning them to the Home screen. */
class QuickActionsPreferencesActivity : BasePreferencesActivity() {

    companion object {
        private const val PREVIEW_ID = 1
        private const val MENU_BASE_ID = 100
        private const val PIN_BASE_ID = 200
    }

    private var previewCell: QuickActionsPreviewCell? = null

    override fun getTitle(): String = getString(R.string.WgQuickActions)

    override fun createView(context: Context): View {
        previewCell = QuickActionsPreviewCell(context)
        return super.createView(context)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val actions = QuickActions.Action.entries.filter { it.isAvailable }
        if (actions.isEmpty()) return

        previewCell?.let { items.add(UItem.asCustom(PREVIEW_ID, it)) }
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(getString(R.string.WgQuickActionsMenu)))
        actions.forEach { items.add(uCheck(MENU_BASE_ID + it.ordinal, getString(it.description), it.isEnabled, icon = it.icon, linkAlias = "quickAction_" + it.id)) }
        items.add(UItem.asShadow(getString(R.string.WgQuickActionsMenuInfo)))

        items.add(UItem.asHeader(getString(R.string.WgQuickActionsPin)))
        actions.forEach { items.add(uButton(PIN_BASE_ID + it.ordinal, getString(it.description), icon = it.icon, searchable = false)) }
        items.add(UItem.asShadow(getString(R.string.WgQuickActionsPinInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        QuickActions.Action.entries.getOrNull(item.id - PIN_BASE_ID)?.let {
            if (!QuickActions.pin(context, it)) {
                BulletinFactory.of(this).createErrorBulletin(getString(R.string.WgQuickActionsPinFailed)).show()
            }
            return
        }
        QuickActions.Action.entries.getOrNull(item.id - MENU_BASE_ID)?.let { action ->
            toggleBooleanSettingAndRefresh(item) { QuickActions.toggle(action) }
            previewCell?.update()
            MediaDataController.getInstance(currentAccount).buildShortcuts()
        }
    }
}
