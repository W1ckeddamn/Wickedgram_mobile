package com.exteragram.messenger.preferences.vault

import android.content.DialogInterface
import android.text.TextUtils
import com.exteragram.messenger.vault.BackgroundArchiver
import com.exteragram.messenger.vault.VaultManager
import com.exteragram.messenger.vault.VaultPolicy
import com.exteragram.messenger.vault.VaultPreferences
import org.telegram.messenger.ContactsController
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BottomSheetWithRecyclerListView
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.RecyclerListView
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

/** Per-chat Vault & Anti-Delete override sheet (mode, media types, max size, never expire lock, deep scan, reset) (8A). */
class ChatVaultBottomSheet(
    private val fragment: BaseFragment,
    private val dialogId: Long,
    private val onChanged: (() -> Unit)? = null,
) : BottomSheetWithRecyclerListView(fragment, false, false, ActionBarType.SLIDING) {

    private companion object {
        const val ID_MODE = 1
        const val ID_PHOTO = 2
        const val ID_VIDEO = 3
        const val ID_VOICE = 4
        const val ID_DOC = 5
        const val ID_MAX_SIZE = 6
        const val ID_NEVER_EXPIRE = 7
        const val ID_DEEP_SCAN = 8
        const val ID_CLEAR_CHAT = 9
        const val ID_RESET = 10
    }

    private var adapter: UniversalAdapter? = null

    init {
        topPadding = 0.30f
        fixNavigationBar()
        setBackgroundColor(Theme.getColor(Theme.key_dialogBackgroundGray, resourcesProvider))
        setSlidingActionBar()
        setShowHandle(true)
        updateTitle()
        adapter?.update(false)

        recyclerListView.setOnItemClickListener { _, position ->
            val u = adapter ?: return@setOnItemClickListener
            val item = u.getItem(position - 1) ?: return@setOnItemClickListener
            handleItemClick(item.id)
        }
    }

    override fun getTitle(): CharSequence {
        if (dialogId == 0L) return getString(R.string.WgChatVaultTitle)
        val mc = MessagesController.getInstance(currentAccount)
        val name = if (dialogId > 0L) {
            val user = mc.getUser(dialogId)
            if (user != null) ContactsController.formatName(user.first_name, user.last_name) else null
        } else {
            mc.getChat(-dialogId)?.title
        }
        return if (!TextUtils.isEmpty(name)) name!! else getString(R.string.WgChatVaultTitle)
    }

    override fun createAdapter(listView: RecyclerListView): RecyclerListView.SelectionAdapter {
        return UniversalAdapter(
            listView,
            context,
            currentAccount,
            baseFragment.classGuid,
            false,
            this::fillItems,
            resourcesProvider,
        ).also { adapter = it }
    }

    private fun fillItems(items: ArrayList<UItem>, universalAdapter: UniversalAdapter) {
        if (dialogId == 0L) return
        val prefs = VaultPreferences.getInstance(currentAccount)
        val o = prefs.getChatOverride(dialogId)
        val modeLabel = when (o.mode) {
            VaultPolicy.MODE_ALWAYS -> getString(R.string.WgChatVaultModeAlways)
            VaultPolicy.MODE_NEVER -> getString(R.string.WgChatVaultModeNever)
            else -> getString(R.string.WgChatVaultModeDefault)
        }
        val sizeLabel = when {
            o.maxSizeMb == -1 -> getString(R.string.WgVaultUnlimited)
            o.maxSizeMb == 0 -> getString(R.string.WgChatVaultModeDefault)
            else -> "${o.maxSizeMb} MB"
        }

        items.add(UItem.asHeader(getString(R.string.WgChatVaultTitle)))
        items.add(UItem.asButton(ID_MODE, R.drawable.msg_folders, getString(R.string.WgChatVaultMode), modeLabel))
        items.add(UItem.asButton(ID_MAX_SIZE, R.drawable.msg_download_settings, getString(R.string.WgVaultMaxSizeMb), sizeLabel))
        items.add(UItem.asCheck(ID_NEVER_EXPIRE, getString(R.string.WgChatVaultNeverExpire)).setChecked(o.neverExpire))
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(getString(R.string.WgVaultMediaHeader)))
        items.add(UItem.asCheck(ID_PHOTO, getString(R.string.WgVaultSavePhotos)).setChecked(o.allowPhoto))
        items.add(UItem.asCheck(ID_VIDEO, getString(R.string.WgVaultSaveVideos)).setChecked(o.allowVideo))
        items.add(UItem.asCheck(ID_VOICE, getString(R.string.WgVaultSaveVoiceRounds)).setChecked(o.allowVoiceRound))
        items.add(UItem.asCheck(ID_DOC, getString(R.string.WgVaultSaveFiles)).setChecked(o.allowDocument))
        items.add(UItem.asShadow(null))

        items.add(UItem.asButton(ID_DEEP_SCAN, R.drawable.msg_search, getString(R.string.WgVaultDeepScan)))
        items.add(UItem.asButton(ID_CLEAR_CHAT, R.drawable.msg_delete, getString(R.string.WgVaultClearChat)).red())
        items.add(UItem.asButton(ID_RESET, R.drawable.msg_reset, getString(R.string.WgChatVaultReset)))
    }

    private fun handleItemClick(id: Int) {
        val prefs = VaultPreferences.getInstance(currentAccount)
        val o = prefs.getChatOverride(dialogId)
        val ctx = context ?: return
        when (id) {
            ID_MODE -> {
                val labels = arrayOf<CharSequence>(
                    getString(R.string.WgChatVaultModeDefault),
                    getString(R.string.WgChatVaultModeAlways),
                    getString(R.string.WgChatVaultModeNever),
                )
                AlertDialog.Builder(ctx, resourcesProvider)
                    .setTitle(getString(R.string.WgChatVaultMode))
                    .setItems(labels) { _, which ->
                        prefs.setChatMode(dialogId, which)
                        notifyAndRefresh()
                    }
                    .show()
            }
            ID_MAX_SIZE -> {
                val values = intArrayOf(0, 5, 20, 50, 100, -1)
                val labels = arrayOf<CharSequence>(
                    getString(R.string.WgChatVaultModeDefault),
                    "5 MB",
                    "20 MB",
                    "50 MB",
                    "100 MB",
                    getString(R.string.WgVaultUnlimited),
                )
                AlertDialog.Builder(ctx, resourcesProvider)
                    .setTitle(getString(R.string.WgVaultMaxSizeMb))
                    .setItems(labels) { _, which ->
                        prefs.setChatMaxSizeMb(dialogId, values[which])
                        notifyAndRefresh()
                    }
                    .show()
            }
            ID_NEVER_EXPIRE -> {
                prefs.setChatNeverExpire(dialogId, !o.neverExpire)
                notifyAndRefresh()
            }
            ID_PHOTO -> {
                prefs.setChatTypeAllowed(dialogId, VaultPolicy.MediaKind.PHOTO, !o.allowPhoto)
                notifyAndRefresh()
            }
            ID_VIDEO -> {
                prefs.setChatTypeAllowed(dialogId, VaultPolicy.MediaKind.VIDEO, !o.allowVideo)
                notifyAndRefresh()
            }
            ID_VOICE -> {
                prefs.setChatTypeAllowed(dialogId, VaultPolicy.MediaKind.VOICE_ROUND, !o.allowVoiceRound)
                notifyAndRefresh()
            }
            ID_DOC -> {
                prefs.setChatTypeAllowed(dialogId, VaultPolicy.MediaKind.DOCUMENT, !o.allowDocument)
                notifyAndRefresh()
            }
            ID_DEEP_SCAN -> {
                val limits = intArrayOf(500, 1000, 5000, 0)
                val labels = arrayOf<CharSequence>(
                    getString(R.string.WgVaultScan500),
                    getString(R.string.WgVaultScan1000),
                    getString(R.string.WgVaultScan5000),
                    getString(R.string.WgVaultScanAll),
                )
                AlertDialog.Builder(ctx, resourcesProvider)
                    .setTitle(getString(R.string.WgVaultDeepScan))
                    .setItems(labels) { _, which ->
                        if (BulletinFactory.canShowBulletin(fragment)) {
                            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.chats_infotip, getString(R.string.WgVaultScanStarted)).show()
                        }
                        BackgroundArchiver.getInstance(currentAccount).forceScanDialog(dialogId, limits[which]) { count ->
                            if (BulletinFactory.canShowBulletin(fragment)) {
                                BulletinFactory.of(fragment).createSimpleBulletin(R.raw.chats_infotip, formatString(R.string.WgVaultScanDone, count ?: 0)).show()
                            }
                        }
                    }
                    .show()
            }
            ID_CLEAR_CHAT -> {
                AlertDialog.Builder(ctx, resourcesProvider)
                    .setTitle(getString(R.string.WgVaultClearChat))
                    .setMessage(getString(R.string.WgVaultClearConfirm))
                    .setPositiveButton(getString(R.string.Delete)) { _: DialogInterface?, _: Int ->
                        VaultManager.getInstance(currentAccount).clearChatVault(dialogId) {
                            if (BulletinFactory.canShowBulletin(fragment)) {
                                BulletinFactory.of(fragment).createSimpleBulletin(R.raw.ic_delete, getString(R.string.WgLogsCleared)).show()
                            }
                        }
                    }
                    .setNegativeButton(getString(R.string.Cancel), null)
                    .show()
            }
            ID_RESET -> {
                prefs.clearChatOverride(dialogId)
                notifyAndRefresh()
            }
        }
    }

    private fun notifyAndRefresh() {
        adapter?.update(true)
        onChanged?.invoke()
    }
}
