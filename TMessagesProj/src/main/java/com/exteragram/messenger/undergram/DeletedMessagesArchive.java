package com.exteragram.messenger.undergram;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.text.TextUtils;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * UnderGram local archive of deleted messages.
 *
 * Messages are captured from the local Telegram message database right before they are
 * removed. Only messages that already reached this device can be archived; nothing is
 * fetched from Telegram servers.
 */
public class DeletedMessagesArchive {

    public static final int MEDIA_NONE = 0;
    public static final int MEDIA_PHOTO = 1;
    public static final int MEDIA_VIDEO = 2;
    public static final int MEDIA_AUDIO = 3;
    public static final int MEDIA_DOCUMENT = 4;
    public static final int MEDIA_STICKER = 5;
    public static final int MEDIA_GIF = 6;
    public static final int MEDIA_LOCATION = 7;
    public static final int MEDIA_CONTACT = 8;
    public static final int MEDIA_POLL = 9;
    public static final int MEDIA_OTHER = 10;
    public static final int MEDIA_VOICE = 11;
    public static final int MEDIA_ROUND = 12;
    public static final int MEDIA_SERVICE = -1;

    private static final String DB_NAME = "undergram_deleted.db";
    private static final int DB_VERSION = 1;
    private static final String TABLE = "deleted_messages";

    private static final String CREATE_TABLE =
            "CREATE TABLE IF NOT EXISTS " + TABLE + " (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "account INTEGER NOT NULL, " +
                    "dialog_id INTEGER NOT NULL, " +
                    "topic_id INTEGER NOT NULL DEFAULT 0, " +
                    "message_id INTEGER NOT NULL, " +
                    "grouped_id INTEGER NOT NULL DEFAULT 0, " +
                    "date INTEGER NOT NULL DEFAULT 0, " +
                    "deleted_date INTEGER NOT NULL DEFAULT 0, " +
                    "sender_id INTEGER NOT NULL DEFAULT 0, " +
                    "dialog_title TEXT, " +
                    "sender_name TEXT, " +
                    "text TEXT, " +
                    "media_type INTEGER NOT NULL DEFAULT 0, " +
                    "raw BLOB)";

    private static final String CREATE_UNIQUE_INDEX =
            "CREATE UNIQUE INDEX IF NOT EXISTS undergram_deleted_unique ON " + TABLE +
                    " (account, dialog_id, message_id, topic_id)";

    private static volatile Helper helper;

    public static class DeletedMessageEntry {
        public int id;
        public long dialogId;
        public long topicId;
        public int messageId;
        public long groupedId;
        public int date;
        public long deletedDate;
        public long senderId;
        public String dialogTitle;
        public String senderName;
        public String text;
        public int mediaType;
    }

    private static final class Helper extends SQLiteOpenHelper {
        Helper(Context context) {
            super(context, DB_NAME, null, DB_VERSION);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL(CREATE_TABLE);
            db.execSQL(CREATE_UNIQUE_INDEX);
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            onCreate(db);
        }
    }

    private static SQLiteDatabase getWritableDb() {
        Helper h = helper;
        if (h == null) {
            synchronized (DeletedMessagesArchive.class) {
                h = helper;
                if (h == null) {
                    h = new Helper(ApplicationLoader.applicationContext);
                    helper = h;
                }
            }
        }
        return h.getWritableDatabase();
    }

    /**
     * Captures messages about to be deleted from the main message database.
     * Must be called on the MessagesStorage database thread before the rows are removed.
     */
    public static void captureFromDatabase(MessagesStorage storage, int account, long dialogId, ArrayList<Integer> messageIds) {
        if (storage == null || messageIds == null || messageIds.isEmpty()) {
            return;
        }
        try {
            if (!ExteraConfig.getSaveDeletedMessages()) {
                return;
            }
        } catch (Throwable ignore) {
        }
        final int chunkSize = 300;
        try {
            org.telegram.SQLite.SQLiteDatabase db = storage.getDatabase();
            if (db == null) {
                return;
            }
            for (int offset = 0; offset < messageIds.size(); offset += chunkSize) {
                int end = Math.min(messageIds.size(), offset + chunkSize);
                ArrayList<Integer> chunk = new ArrayList<>(messageIds.subList(offset, end));
                String ids = TextUtils.join(",", chunk);
                try {
                    SQLiteCursor cursor;
                    if (dialogId != 0) {
                        cursor = db.queryFinalized("SELECT uid, data FROM messages_v2 WHERE mid IN(" + ids + ") AND uid = " + dialogId);
                    } else {
                        cursor = db.queryFinalized("SELECT uid, data FROM messages_v2 WHERE mid IN(" + ids + ") AND is_channel = 0");
                    }
                    captureCursor(account, cursor, false);
                } catch (Throwable e) {
                    FileLog.e(e);
                }
                try {
                    SQLiteCursor cursor;
                    if (dialogId != 0) {
                        cursor = db.queryFinalized("SELECT uid, topic_id, data FROM messages_topics WHERE mid IN(" + ids + ") AND uid = " + dialogId);
                    } else {
                        cursor = db.queryFinalized("SELECT uid, topic_id, data FROM messages_topics WHERE mid IN(" + ids + ") AND uid > 0");
                    }
                    captureCursor(account, cursor, true);
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void captureCursor(int account, SQLiteCursor cursor, boolean topics) {
        if (cursor == null) {
            return;
        }
        try {
            while (cursor.next()) {
                try {
                    long dialogId = cursor.longValue(0);
                    long topicId = topics ? cursor.longValue(1) : 0;
                    int dataColumn = topics ? 2 : 1;
                    NativeByteBuffer data = cursor.byteBufferValue(dataColumn);
                    if (data == null) {
                        continue;
                    }
                    byte[] raw = copyRaw(data);
                    TLRPC.Message message;
                    try {
                        message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                    } catch (Throwable e) {
                        FileLog.e(e);
                        continue;
                    }
                    if (message == null || message.id == 0 || message instanceof TLRPC.TL_messageEmpty) {
                        continue;
                    }
                    saveEntry(account, dialogId, topicId, raw, message);
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            try {
                cursor.dispose();
            } catch (Throwable ignore) {
            }
        }
    }

    private static byte[] copyRaw(NativeByteBuffer data) {
        try {
            ByteBuffer dup = data.buffer.duplicate();
            int len = dup.limit();
            if (len <= 0) {
                return null;
            }
            byte[] raw = new byte[len];
            dup.position(0);
            dup.get(raw, 0, len);
            return raw;
        } catch (Throwable e) {
            return null;
        }
    }

    private static void saveEntry(int account, long dialogId, long topicId, byte[] raw, TLRPC.Message message) {
        try {
            String text = message.message == null ? "" : message.message;
            int mediaType = classifyMedia(message);
            long senderId = 0;
            if (message.from_id != null) {
                senderId = MessageObject.getPeerId(message.from_id);
            } else if (message.post && message.peer_id != null) {
                senderId = MessageObject.getPeerId(message.peer_id);
            }
            String dialogTitle = resolveDialogTitle(account, dialogId);
            if (TextUtils.isEmpty(dialogTitle) && message.peer_id != null) {
                long peerDialogId = MessageObject.getPeerId(message.peer_id);
                if (peerDialogId != 0) {
                    dialogTitle = resolveDialogTitle(account, peerDialogId);
                }
            }
            String senderName = resolveSenderName(account, senderId);
            if (!TextUtils.isEmpty(senderName) && senderName.equals(dialogTitle)) {
                senderName = "";
            }

            ContentValues values = new ContentValues();
            values.put("account", account);
            values.put("dialog_id", dialogId);
            values.put("topic_id", topicId);
            values.put("message_id", message.id);
            values.put("grouped_id", message.grouped_id);
            values.put("date", message.date);
            values.put("deleted_date", System.currentTimeMillis() / 1000L);
            values.put("sender_id", senderId);
            values.put("dialog_title", dialogTitle == null ? "" : dialogTitle);
            values.put("sender_name", senderName == null ? "" : senderName);
            values.put("text", text);
            values.put("media_type", mediaType);
            if (raw != null) {
                values.put("raw", raw);
            }
            getWritableDb().insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static int classifyMedia(TLRPC.Message message) {
        if (message.action != null) {
            return MEDIA_SERVICE;
        }
        TLRPC.MessageMedia media = message.media;
        if (media == null || media instanceof TLRPC.TL_messageMediaEmpty) {
            return MEDIA_NONE;
        }
        if (media instanceof TLRPC.TL_messageMediaPhoto) {
            return MEDIA_PHOTO;
        }
        if (media instanceof TLRPC.TL_messageMediaDocument) {
            TLRPC.TL_messageMediaDocument doc = (TLRPC.TL_messageMediaDocument) media;
            if (doc.voice) {
                return MEDIA_VOICE;
            }
            if (doc.round) {
                return MEDIA_ROUND;
            }
            if (doc.video) {
                return MEDIA_VIDEO;
            }
            TLRPC.Document document = doc.document;
            if (document != null && document.attributes != null) {
                boolean audio = false, sticker = false, animated = false;
                for (TLRPC.DocumentAttribute attribute : document.attributes) {
                    if (attribute instanceof TLRPC.TL_documentAttributeSticker) {
                        sticker = true;
                    } else if (attribute instanceof TLRPC.TL_documentAttributeAnimated) {
                        animated = true;
                    } else if (attribute instanceof TLRPC.TL_documentAttributeAudio) {
                        audio = true;
                    }
                }
                if (sticker) {
                    return MEDIA_STICKER;
                }
                if (animated) {
                    return MEDIA_GIF;
                }
                if (audio) {
                    return MEDIA_AUDIO;
                }
            }
            return MEDIA_DOCUMENT;
        }
        if (media instanceof TLRPC.TL_messageMediaGeo || media instanceof TLRPC.TL_messageMediaGeoLive || media instanceof TLRPC.TL_messageMediaVenue) {
            return MEDIA_LOCATION;
        }
        if (media instanceof TLRPC.TL_messageMediaContact) {
            return MEDIA_CONTACT;
        }
        if (media instanceof TLRPC.TL_messageMediaPoll) {
            return MEDIA_POLL;
        }
        return MEDIA_OTHER;
    }

    private static String resolveDialogTitle(int account, long dialogId) {
        try {
            if (dialogId == 0) {
                return "";
            }
            long selfId = UserConfig.getInstance(account).getClientUserId();
            if (dialogId == selfId) {
                return LocaleController.getString(R.string.SavedMessages);
            }
            MessagesController controller = MessagesController.getInstance(account);
            if (dialogId > 0) {
                TLRPC.User user = controller.getUser(dialogId);
                if (user != null) {
                    String name = UserObject.getUserName(user);
                    if (!TextUtils.isEmpty(name)) {
                        return name;
                    }
                    if (!TextUtils.isEmpty(user.username)) {
                        return "@" + user.username;
                    }
                }
            } else {
                TLRPC.Chat chat = controller.getChat(-dialogId);
                if (chat != null && !TextUtils.isEmpty(chat.title)) {
                    return chat.title;
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return "";
    }

    private static String resolveSenderName(int account, long senderId) {
        try {
            if (senderId == 0) {
                return "";
            }
            MessagesController controller = MessagesController.getInstance(account);
            if (senderId > 0) {
                TLRPC.User user = controller.getUser(senderId);
                if (user != null) {
                    return UserObject.getUserName(user);
                }
            } else {
                TLRPC.Chat chat = controller.getChat(-senderId);
                if (chat != null && !TextUtils.isEmpty(chat.title)) {
                    return chat.title;
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return "";
    }

    public static ArrayList<DeletedMessageEntry> loadEntries(int account) {
        ArrayList<DeletedMessageEntry> entries = new ArrayList<>();
        Cursor cursor = null;
        try {
            cursor = getWritableDb().query(
                    TABLE,
                    new String[]{"id", "dialog_id", "topic_id", "message_id", "grouped_id", "date",
                            "deleted_date", "sender_id", "dialog_title", "sender_name", "text", "media_type"},
                    "account = ?",
                    new String[]{String.valueOf(account)},
                    null, null,
                    "deleted_date DESC, id DESC",
                    "500");
            while (cursor.moveToNext()) {
                DeletedMessageEntry entry = new DeletedMessageEntry();
                entry.id = cursor.getInt(0);
                entry.dialogId = cursor.getLong(1);
                entry.topicId = cursor.getLong(2);
                entry.messageId = cursor.getInt(3);
                entry.groupedId = cursor.getLong(4);
                entry.date = cursor.getInt(5);
                entry.deletedDate = cursor.getLong(6);
                entry.senderId = cursor.getLong(7);
                entry.dialogTitle = cursor.getString(8);
                entry.senderName = cursor.getString(9);
                entry.text = cursor.getString(10);
                entry.mediaType = cursor.getInt(11);
                entries.add(entry);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Throwable ignore) {
                }
            }
        }
        return entries;
    }

    public static void deleteEntry(int id) {
        try {
            getWritableDb().delete(TABLE, "id = ?", new String[]{String.valueOf(id)});
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static void clear(int account) {
        try {
            getWritableDb().delete(TABLE, "account = ?", new String[]{String.valueOf(account)});
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }
}
