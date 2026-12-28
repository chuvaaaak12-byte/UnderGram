package com.exteragram.messenger.undergram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.text.TextUtils;
import android.text.util.Linkify;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.exteragram.messenger.undergram.DeletedMessagesArchive.DeletedMessageEntry;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

@SuppressLint("ViewConstructor")
public class DeletedMessageCell extends FrameLayout {

    private static final int MAX_LINES = 8;

    private final TextView titleView;
    private final TextView dateView;
    private final TextView senderView;
    private final TextView mediaView;
    private final TextView textView;

    private boolean needDivider;

    public DeletedMessageCell(@NonNull Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);

        setWillNotDraw(false);

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        addView(container, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 22, 10, 22, 11));

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        container.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setGravity(Gravity.LEFT);
        titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueHeader, resourcesProvider));
        header.addView(titleView, new LinearLayout.LayoutParams(0, LayoutHelper.WRAP_CONTENT, 1f));

        dateView = new TextView(context);
        dateView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        dateView.setSingleLine(true);
        dateView.setGravity(Gravity.RIGHT);
        dateView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider));
        LinearLayout.LayoutParams dateLp = new LinearLayout.LayoutParams(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
        dateLp.leftMargin = dp(8);
        header.addView(dateView, dateLp);

        senderView = new TextView(context);
        senderView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        senderView.setSingleLine(true);
        senderView.setEllipsize(TextUtils.TruncateAt.END);
        senderView.setGravity(Gravity.LEFT);
        senderView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, resourcesProvider));
        container.addView(senderView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        mediaView = new TextView(context);
        mediaView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        mediaView.setSingleLine(true);
        mediaView.setEllipsize(TextUtils.TruncateAt.END);
        mediaView.setGravity(Gravity.LEFT);
        mediaView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider));
        container.addView(mediaView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

        textView = new TextView(context);
        textView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
        textView.setLinkTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteLinkText, resourcesProvider));
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        textView.setGravity(Gravity.LEFT);
        container.addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY), heightMeasureSpec);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        if (needDivider) {
            canvas.drawLine(dp(22), getMeasuredHeight() - 1, getMeasuredWidth() - dp(22), getMeasuredHeight() - 1, Theme.dividerPaint);
        }
    }

    public void set(DeletedMessageEntry entry, boolean needDivider) {
        this.needDivider = needDivider;

        String title = entry.dialogTitle;
        if (TextUtils.isEmpty(title)) {
            title = getString(R.string.UnderGramDeletedUnknownDialog);
        }
        titleView.setText(title);
        dateView.setText(entry.date > 0 ? LocaleController.formatDateTime(entry.date, true) : "");

        if (TextUtils.isEmpty(entry.senderName)) {
            senderView.setVisibility(GONE);
        } else {
            senderView.setVisibility(VISIBLE);
            senderView.setText(entry.senderName);
        }

        String mediaLabel = getMediaLabel(entry.mediaType);
        if (mediaLabel == null) {
            mediaView.setVisibility(GONE);
        } else {
            mediaView.setVisibility(VISIBLE);
            mediaView.setText(mediaLabel);
        }

        CharSequence text = entry.text == null ? "" : entry.text;
        if (TextUtils.isEmpty(text)) {
            if (mediaLabel == null) {
                textView.setVisibility(VISIBLE);
                textView.setText(getString(R.string.UnderGramDeletedMedia));
            } else {
                textView.setVisibility(GONE);
            }
        } else {
            textView.setVisibility(VISIBLE);
            textView.setMaxLines(MAX_LINES);
            textView.setEllipsize(TextUtils.TruncateAt.END);
            textView.setText(Emoji.replaceEmoji(text, textView.getPaint().getFontMetricsInt(), false));
            try {
                Linkify.addLinks(textView, Linkify.WEB_URLS | Linkify.EMAIL_ADDRESSES | Linkify.PHONE_NUMBERS);
            } catch (Throwable ignore) {
            }
        }
    }

    public static String getMediaLabel(int mediaType) {
        switch (mediaType) {
            case DeletedMessagesArchive.MEDIA_NONE:
                return null;
            case DeletedMessagesArchive.MEDIA_PHOTO:
                return getString(R.string.UnderGramMediaPhoto);
            case DeletedMessagesArchive.MEDIA_VIDEO:
                return getString(R.string.UnderGramMediaVideo);
            case DeletedMessagesArchive.MEDIA_AUDIO:
                return getString(R.string.UnderGramMediaAudio);
            case DeletedMessagesArchive.MEDIA_VOICE:
                return getString(R.string.UnderGramMediaVoice);
            case DeletedMessagesArchive.MEDIA_ROUND:
                return getString(R.string.UnderGramMediaRound);
            case DeletedMessagesArchive.MEDIA_DOCUMENT:
                return getString(R.string.UnderGramMediaDocument);
            case DeletedMessagesArchive.MEDIA_STICKER:
                return getString(R.string.UnderGramMediaSticker);
            case DeletedMessagesArchive.MEDIA_GIF:
                return getString(R.string.UnderGramMediaGif);
            case DeletedMessagesArchive.MEDIA_LOCATION:
                return getString(R.string.UnderGramMediaLocation);
            case DeletedMessagesArchive.MEDIA_CONTACT:
                return getString(R.string.UnderGramMediaContact);
            case DeletedMessagesArchive.MEDIA_POLL:
                return getString(R.string.UnderGramMediaPoll);
            case DeletedMessagesArchive.MEDIA_SERVICE:
                return getString(R.string.UnderGramDeletedService);
            default:
                return getString(R.string.UnderGramMediaOther);
        }
    }

    public static class Factory extends UItem.UItemFactory<DeletedMessageCell> {
        static {
            setup(new Factory());
        }

        @Override
        public DeletedMessageCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            return new DeletedMessageCell(context, resourcesProvider);
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            if (view instanceof DeletedMessageCell && item.object instanceof DeletedMessageEntry) {
                ((DeletedMessageCell) view).set((DeletedMessageEntry) item.object, divider);
            }
        }

        @Override
        public boolean equals(UItem a, UItem b) {
            return a.id == b.id;
        }

        @Override
        public boolean contentsEquals(UItem a, UItem b) {
            if (!(a.object instanceof DeletedMessageEntry) || !(b.object instanceof DeletedMessageEntry)) {
                return false;
            }
            return a.id == b.id;
        }

        public static UItem asDeletedCell(int id, DeletedMessageEntry entry) {
            UItem item = UItem.ofFactory(Factory.class);
            item.id = id;
            item.object = entry;
            return item;
        }
    }
}
