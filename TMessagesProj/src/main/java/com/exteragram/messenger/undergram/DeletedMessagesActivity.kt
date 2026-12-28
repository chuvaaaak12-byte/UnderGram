package com.exteragram.messenger.undergram

import android.view.View
import com.exteragram.messenger.preferences.BasePreferencesActivity
import com.exteragram.messenger.undergram.DeletedMessagesArchive.DeletedMessageEntry
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.messenger.Utilities
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

class DeletedMessagesActivity : BasePreferencesActivity() {

    companion object {
        private const val ACTION_CLEAR_ARCHIVE = 1_000_000
    }

    private val entries = ArrayList<DeletedMessageEntry>()
    private var loading = false

    override fun getTitle(): String = getString(R.string.UnderGramDeletedMessages)

    override fun onFragmentCreate(): Boolean {
        reload()
        return super.onFragmentCreate()
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun applyEntries(list: ArrayList<DeletedMessageEntry>) {
        entries.clear()
        entries.addAll(list)
        if (fragmentView != null) {
            listView.adapter?.update(true)
        }
    }

    private fun reload() {
        if (loading) return
        loading = true
        val account = currentAccount
        Utilities.globalQueue.postRunnable {
            val loaded = DeletedMessagesArchive.loadEntries(account)
            AndroidUtilities.runOnUIThread {
                loading = false
                if (parentActivity == null) return@runOnUIThread
                applyEntries(loaded)
            }
        }
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asShadow(getString(R.string.UnderGramDeletedMessagesInfo)))
        if (entries.isEmpty()) {
            items.add(UItem.asHeader(getString(R.string.UnderGramDeletedEmpty)))
            items.add(UItem.asShadow(getString(R.string.UnderGramDeletedEmptyInfo)))
            return
        }
        items.add(UItem.asHeader(LocaleController.formatPluralString("messages", entries.size)))
        for (entry in entries) {
            items.add(DeletedMessageCell.Factory.asDeletedCell(entry.id, entry))
        }
        items.add(UItem.asShadow(null))
        items.add(uButton(ACTION_CLEAR_ARCHIVE, getString(R.string.UnderGramDeletedClear), R.drawable.msg_delete, red = true, searchable = false))
        items.add(UItem.asShadow(null))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id == ACTION_CLEAR_ARCHIVE) {
            confirmClear()
            return
        }
        val entry = entries.firstOrNull { it.id == item.id } ?: return
        showOptions(entry, view)
    }

    override fun onLongClick(item: UItem, view: View, position: Int, x: Float, y: Float): Boolean {
        if (item.id == ACTION_CLEAR_ARCHIVE) return false
        val entry = entries.firstOrNull { it.id == item.id } ?: return false
        showOptions(entry, view)
        return true
    }

    private fun buildCopyText(entry: DeletedMessageEntry): String {
        val parts = ArrayList<String>()
        if (!entry.dialogTitle.isNullOrEmpty()) parts.add(entry.dialogTitle)
        if (!entry.senderName.isNullOrEmpty()) parts.add(entry.senderName)
        if (!entry.text.isNullOrEmpty()) {
            parts.add(entry.text)
        } else {
            val media = DeletedMessageCell.getMediaLabel(entry.mediaType)
            if (media != null) parts.add(media)
        }
        return parts.joinToString("\n")
    }

    private fun showOptions(entry: DeletedMessageEntry, view: View) {
        val copyText = buildCopyText(entry)
        ItemOptions.makeOptions(this, view).apply {
            if (copyText.isNotEmpty()) {
                add(R.drawable.msg_copy, getString(R.string.Copy)) {
                    AndroidUtilities.addToClipboard(copyText)
                    BulletinFactory.of(this@DeletedMessagesActivity).createCopyBulletin(getString(R.string.UnderGramCopied)).show()
                }
            }
            if (entry.dialogId != 0L) {
                add(R.drawable.msg_openin, getString(R.string.Open)) {
                    try {
                        presentFragment(ChatActivity.of(entry.dialogId, entry.messageId))
                    } catch (ignore: Throwable) {
                    }
                }
            }
            add(R.drawable.msg_delete, getString(R.string.UnderGramDelete), true) {
                deleteEntry(entry)
            }
            setScrimViewBackground(listView.getClipBackground(view))
            setDismissOnMoveOutside(true)
            show()
        }
    }

    private fun deleteEntry(entry: DeletedMessageEntry) {
        Utilities.globalQueue.postRunnable {
            DeletedMessagesArchive.deleteEntry(entry.id)
            AndroidUtilities.runOnUIThread {
                if (parentActivity == null) return@runOnUIThread
                entries.removeAll { it.id == entry.id }
                if (fragmentView != null) {
                    listView.adapter?.update(true)
                }
            }
        }
    }

    private fun confirmClear() {
        val context = parentActivity ?: return
        val builder = AlertDialog.Builder(context, resourceProvider).apply {
            setTitle(getString(R.string.UnderGramDeletedClear))
            setMessage(getString(R.string.UnderGramDeletedClearConfirm))
            setPositiveButton(getString(R.string.UnderGramDelete)) { dialog, _ ->
                dialog.dismiss()
                clearArchive()
            }
            setNegativeButton(getString(R.string.Cancel)) { dialog, _ -> dialog.dismiss() }
        }
        showDialog(builder.create())
    }

    private fun clearArchive() {
        val account = currentAccount
        Utilities.globalQueue.postRunnable {
            DeletedMessagesArchive.clear(account)
            val loaded = DeletedMessagesArchive.loadEntries(account)
            AndroidUtilities.runOnUIThread {
                loading = false
                if (parentActivity == null) return@runOnUIThread
                applyEntries(loaded)
            }
        }
    }
}
