package com.camiyoca.app.ui;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.core.content.res.ResourcesCompat;

import com.camiyoca.app.R;

/** Pesan kesalahan di bawah kolom. Hilang sendiri saat pemain mulai mengetik. */
public final class FieldError {
    private FieldError() {
    }

    public static void show(DesignLayout screen, EditText field, @StringRes int message) {
        TextView label = (TextView) field.getTag(R.id.field_error);
        if (label == null) {
            label = new AppCompatTextView(screen.getContext());
            label.setTypeface(ResourcesCompat.getFont(screen.getContext(), R.font.nunito_sans_bold));
            label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 13);
            label.setTextColor(screen.getContext().getColor(R.color.error));
            label.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            label.setGravity(field.getGravity());
            boolean centered = (field.getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.CENTER_HORIZONTAL;
            screen.addAt(label, -1, screen.leftOf(field) + (centered ? 0 : 2), screen.bottomOf(field) + 2,
                    centered ? screen.widthOf(field) : 346, 0);
            field.setTag(R.id.field_error, label);
            field.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    clear(field);
                }

                @Override
                public void afterTextChanged(Editable s) {
                }
            });
        }
        label.setText(message);
        field.setActivated(true);
        field.requestFocus();
        Effects.shake(screen, label);
    }

    private static void clear(EditText field) {
        TextView label = (TextView) field.getTag(R.id.field_error);
        if (label != null) label.setText("");
        field.setActivated(false);
    }
}
