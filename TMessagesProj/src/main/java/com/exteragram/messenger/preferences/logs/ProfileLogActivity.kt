package com.exteragram.messenger.preferences.logs

import android.content.Context
import android.content.DialogInterface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.exteragram.messenger.logs.ProfileChangeModel
import com.exteragram.messenger.logs.ProfileLogger
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.messenger.UserObject
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EmptyTextProgressView
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.RecyclerListView
import java.text.SimpleDateFormat
import java.util.ArrayList
import java.util.Date
import java.util.Locale

/** Displays logged user profile changes (name, username, phone, bio, birthday, gifts) (8B). */
class ProfileLogActivity(private val userId: Long) : BaseFragment() {

    companion object {
        private const val MENU_CLEAR = 1
    }

    private val entries = ArrayList<ProfileChangeModel.ProfileChangeEntry>()
    private var listView: RecyclerListView? = null
    private var adapter: ChangeAdapter? = null
    private var emptyView: EmptyTextProgressView? = null

    override fun onFragmentCreate(): Boolean {
        super.onFragmentCreate()
        loadEntries()
        return true
    }

    private fun loadEntries() {
        ProfileLogger.getInstance(currentAccount).getProfileChanges(userId, 250) { result ->
            entries.clear()
            if (result != null) {
                entries.addAll(result)
            }
            emptyView?.showTextView()
            adapter?.notifyDataSetChanged()
        }
    }

    override fun createView(context: Context): View {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back)
        actionBar.setAllowOverlayTitle(true)
        actionBar.setTitle(getString(R.string.WgProfileChangeLogTitle))

        val user = messagesController.getUser(userId)
        if (user != null) {
            actionBar.setSubtitle(UserObject.getUserName(user))
        }

        val menu = actionBar.createMenu()
        menu.addItem(MENU_CLEAR, R.drawable.msg_delete)
        actionBar.setActionBarMenuOnItemClick(object : ActionBar.ActionBarMenuOnItemClick() {
            override fun onItemClick(id: Int) {
                if (id == -1) {
                    finishFragment()
                } else if (id == MENU_CLEAR) {
                    confirmClear()
                }
            }
        })

        val root = FrameLayout(context).apply {
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray, resourceProvider))
        }

        val empty = EmptyTextProgressView(context).apply {
            setText(getString(R.string.WgProfileChangeLogEmpty))
            showProgress()
        }
        emptyView = empty
        root.addView(empty, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat()))

        val rv = RecyclerListView(context).apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
            setEmptyView(empty)
            clipToPadding = false
            setPadding(0, dp(8f), 0, dp(16f))
            setOnItemClickListener { view, position ->
                val item = entries.getOrNull(position) ?: return@setOnItemClickListener
                showCopyOptions(view, item)
            }
        }
        adapter = ChangeAdapter(context)
        rv.adapter = adapter
        listView = rv
        root.addView(rv, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat()))

        fragmentView = root
        return root
    }

    private fun showCopyOptions(anchor: View, item: ProfileChangeModel.ProfileChangeEntry) {
        ItemOptions.makeOptions(this, anchor).apply {
            if (!TextUtils.isEmpty(item.newValue)) {
                add(R.drawable.msg_copy, getString(R.string.WgCopyNewValue)) {
                    AndroidUtilities.addToClipboard(item.newValue)
                    BulletinFactory.of(this@ProfileLogActivity).createCopyBulletin(getString(R.string.TextCopied)).show()
                }
            }
            if (!TextUtils.isEmpty(item.oldValue)) {
                add(R.drawable.msg_copy, getString(R.string.WgCopyOldValue)) {
                    AndroidUtilities.addToClipboard(item.oldValue)
                    BulletinFactory.of(this@ProfileLogActivity).createCopyBulletin(getString(R.string.TextCopied)).show()
                }
            }
            setScrimViewBackground(Theme.createRoundRectDrawable(0, Theme.getColor(Theme.key_windowBackgroundWhite, resourceProvider)))
            setDismissOnMoveOutside(true)
            show()
        }
    }

    private fun confirmClear() {
        val act = parentActivity ?: return
        AlertDialog.Builder(act, resourceProvider)
            .setTitle(getString(R.string.WgProfileChangeLogTitle))
            .setMessage(getString(R.string.WgProfileChangeLogClearConfirm))
            .setPositiveButton(getString(R.string.Delete)) { _: DialogInterface?, _: Int ->
                ProfileLogger.getInstance(currentAccount).clearProfileChanges(userId) {
                    entries.clear()
                    adapter?.notifyDataSetChanged()
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_delete, getString(R.string.WgLogsCleared)).show()
                }
            }
            .setNegativeButton(getString(R.string.Cancel), null)
            .show()
    }

    private inner class ChangeAdapter(private val context: Context) : RecyclerListView.SelectionAdapter() {
        private val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())

        override fun isEnabled(holder: RecyclerView.ViewHolder): Boolean = true

        override fun getItemCount(): Int = entries.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val container = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
                background = Theme.getSelectorDrawable(Theme.getColor(Theme.key_windowBackgroundWhite, resourceProvider), false)
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }

            val iconView = ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER
                setColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon, resourceProvider))
            }
            container.addView(iconView, LayoutHelper.createLinear(24, 24, Gravity.TOP, 0, 2, 16, 0))

            val textCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
            }
            val headerRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val fieldView = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f)
                typeface = AndroidUtilities.bold()
                setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueHeader, resourceProvider))
            }
            val dateView = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f)
                setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourceProvider))
            }
            headerRow.addView(fieldView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f))
            headerRow.addView(dateView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT))
            textCol.addView(headerRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

            val diffView = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
                setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourceProvider))
            }
            textCol.addView(diffView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 4f, 0f, 0f))

            container.addView(textCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f))
            return RecyclerListView.Holder(container)
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val container = holder.itemView as LinearLayout
            val iconView = container.getChildAt(0) as ImageView
            val textCol = container.getChildAt(1) as LinearLayout
            val headerRow = textCol.getChildAt(0) as LinearLayout
            val fieldView = headerRow.getChildAt(0) as TextView
            val dateView = headerRow.getChildAt(1) as TextView
            val diffView = textCol.getChildAt(1) as TextView

            val entry = entries[position]
            val (iconRes, label) = when (entry.field) {
                ProfileChangeModel.FIELD_NAME -> R.drawable.msg_contacts to getString(R.string.WgProfileFieldName)
                ProfileChangeModel.FIELD_USERNAME -> R.drawable.msg_mention to getString(R.string.WgProfileFieldUsername)
                ProfileChangeModel.FIELD_PHONE -> R.drawable.msg_calls to getString(R.string.WgProfileFieldPhone)
                ProfileChangeModel.FIELD_BIO -> R.drawable.msg_info to getString(R.string.WgProfileFieldBio)
                ProfileChangeModel.FIELD_BIRTHDAY -> R.drawable.msg_calendar2 to getString(R.string.WgProfileFieldBirthday)
                ProfileChangeModel.FIELD_GIFTS -> R.drawable.msg_gift_premium to getString(R.string.WgProfileFieldGifts)
                else -> R.drawable.msg_edit to entry.field
            }
            iconView.setImageResource(iconRes)
            fieldView.text = label
            dateView.text = dateFormat.format(Date(entry.dateSeconds * 1000L))

            val oldText = entry.oldValue.ifEmpty { "—" }
            val newText = entry.newValue.ifEmpty { "—" }
            val ssb = SpannableStringBuilder()
            if (entry.oldValue.isNotEmpty()) {
                val s = ssb.length
                ssb.append(oldText)
                ssb.setSpan(StrikethroughSpan(), s, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                ssb.setSpan(ForegroundColorSpan(Theme.getColor(Theme.key_text_RedRegular, resourceProvider)), s, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else {
                ssb.append(oldText)
            }
            // Long values such as a bio read better one under another.
            ssb.append(if (oldText.length + newText.length > 40) "\n↓\n" else "  →  ")
            if (entry.newValue.isNotEmpty()) {
                val s = ssb.length
                ssb.append(newText)
                ssb.setSpan(ForegroundColorSpan(Theme.getColor(Theme.key_windowBackgroundWhiteGreenText, resourceProvider)), s, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else {
                ssb.append(newText)
            }
            diffView.text = ssb
        }
    }
}
