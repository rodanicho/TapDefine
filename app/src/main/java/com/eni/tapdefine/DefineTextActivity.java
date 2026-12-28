package com.eni.tapdefine;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

/**
 * This Activity is what makes "Define" appear in Android's native text-selection
 * toolbar. Android discovers it because it declares an ACTION_PROCESS_TEXT intent
 * filter (see the manifest). When the user highlights text and taps Define, the
 * system launches this Activity with the selected text in EXTRA_PROCESS_TEXT.
 */
public class DefineTextActivity extends Activity {

    private TextView wordTv;
    private TextView sourceTv;
    private TextView bodyTv;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_define);   // Define result screen

        View card = findViewById(R.id.card_root);
        card.setBackgroundResource(R.drawable.card_background);

        wordTv = findViewById(R.id.card_word);
        sourceTv = findViewById(R.id.card_pos);
        bodyTv = findViewById(R.id.card_definition);

        findViewById(R.id.card_close).setOnClickListener(v -> finish());

        CharSequence selected = getIntent().getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
        if (selected == null) {
            wordTv.setText("Nothing selected");
            bodyTv.setText("Highlight a word, then tap Define.");
            return;
        }

        final String text = selected.toString().trim();
        wordTv.setText(text);
        sourceTv.setText("");
        bodyTv.setText("Looking up\u2026");

        new DictionaryClient(this).define(text, (def, error) -> {
            if (def != null) {
                wordTv.setText(def.word);
                sourceTv.setText(def.offline ? "offline dictionary" : "online");
                bodyTv.setText(def.body);
            } else {
                sourceTv.setText("");
                bodyTv.setText(error != null ? error : "No definition found");
            }
        });
    }
}
