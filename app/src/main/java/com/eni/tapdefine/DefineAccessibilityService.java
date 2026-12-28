package com.eni.tapdefine;

import android.accessibilityservice.AccessibilityService;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

/**
 * Watches for text-selection changes across ALL apps, then shows a small
 * floating "Define" chip near the highlighted text. Tapping it opens a card
 * with the definition.
 *
 * Why an AccessibilityService instead of the ACTION_PROCESS_TEXT toolbar?
 *  - ACTION_PROCESS_TEXT is per-app and unreliable on Samsung One UI.
 *  - Accessibility events are system-wide and identical on old + new Android,
 *    so this works everywhere: browser, messaging, PDFs, e-readers, etc.
 */
public class DefineAccessibilityService extends AccessibilityService {

    private WindowManager wm;
    private View chipView;
    private View cardView;
    private WindowManager.LayoutParams chipParams;
    private WindowManager.LayoutParams cardParams;
    private DictionaryClient dict;
    private String pendingWord = "";
    private int lastSelStart = -1;
    private int lastSelEnd = -1;

    @Override
    public void onServiceConnected() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        dict = new DictionaryClient(this);
        LayoutInflater inflater = LayoutInflater.from(this);

        chipView = inflater.inflate(R.layout.overlay_chip, null);
        chipView.setOnClickListener(v -> {
            if (!pendingWord.isEmpty()) {
                hideChip();
                showDefinition(pendingWord);
            }
        });

        cardView = inflater.inflate(R.layout.overlay_card, null);
        cardView.findViewById(R.id.card_close).setOnClickListener(v -> hideCard());
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() != AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) {
            return;
        }

        AccessibilityNodeInfo node = event.getSource();
        if (node == null) {
            hideChip();
            return;
        }

        int start = node.getTextSelectionStart();
        int end = node.getTextSelectionEnd();

        // If selection collapsed (user just placed a cursor), hide the chip.
        if (start < 0 || end < 0 || start == end) {
            hideChip();
            return;
        }
        // Ignore repeats of the same selection.
        if (start == lastSelStart && end == lastSelEnd) return;
        lastSelStart = start;
        lastSelEnd = end;

        CharSequence fullText = node.getText();
        if (fullText == null) {
            hideChip();
            return;
        }
        int len = fullText.length();
        int s = Math.max(0, Math.min(start, end));
        int e = Math.min(len, Math.max(start, end));
        if (s >= e) {
            hideChip();
            return;
        }

        String selected = fullText.subSequence(s, e).toString().trim();
        // Cap absurdly long selections (whole paragraph); take first chunk.
        if (selected.length() > 60) {
            selected = selected.substring(0, 60);
        }
        // Must contain at least one letter.
        if (!selected.matches(".*[\\p{L}].*")) {
            hideChip();
            return;
        }

        pendingWord = selected;

        // Position the chip just above the selected text.
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        showChip(bounds);
    }

    // ---- Chip overlay ----

    private void showChip(Rect textBounds) {
        if (chipView == null || wm == null) return;

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int chipW = (int) (86 * dm.density);   // approx width for positioning clamp
        int chipH = (int) (40 * dm.density);

        int x = textBounds.left;
        int y = textBounds.top - chipH - (int) (8 * dm.density);
        if (y < 0) y = textBounds.bottom + (int) (8 * dm.density);
        if (x < 0) x = 0;
        if (x + chipW > dm.widthPixels) x = dm.widthPixels - chipW;

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        chipParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        chipParams.gravity = Gravity.TOP | Gravity.START;
        chipParams.x = x;
        chipParams.y = Math.max(0, y);

        if (chipView.getParent() == null) {
            try {
                wm.addView(chipView, chipParams);
            } catch (Exception ignored) {
                // Overlay permission may not be granted yet.
            }
        } else {
            try {
                wm.updateViewLayout(chipView, chipParams);
            } catch (Exception ignored) {}
        }
    }

    private void hideChip() {
        pendingWord = "";
        if (chipView != null && chipView.getParent() != null) {
            try { wm.removeView(chipView); } catch (Exception ignored) {}
        }
    }

    // ---- Definition card ----

    private void showDefinition(String word) {
        if (cardView == null || wm == null) return;

        TextView wordTv = cardView.findViewById(R.id.card_word);
        TextView posTv = cardView.findViewById(R.id.card_pos);
        TextView defTv = cardView.findViewById(R.id.card_definition);

        wordTv.setText(word);
        posTv.setText("");
        defTv.setText("Looking up\u2026");

        // Show the card in the middle-top area of the screen.
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        cardParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        cardParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        cardParams.y = (int) (dm.heightPixels * 0.18f);

        if (cardView.getParent() == null) {
            try { wm.addView(cardView, cardParams); } catch (Exception ignored) {}
        }

        dict.define(word, (result, error) -> {
            if (result != null) {
                wordTv.setText(result.word);
                posTv.setText(result.offline ? "offline dictionary" : "online");
                defTv.setText(result.body);
            } else {
                posTv.setText("");
                defTv.setText(error != null ? error : "No definition found");
            }
        });
    }

    private void hideCard() {
        if (cardView != null && cardView.getParent() != null) {
            try { wm.removeView(cardView); } catch (Exception ignored) {}
        }
    }

    @Override
    public void onInterrupt() {
        hideChip();
        hideCard();
    }
}
