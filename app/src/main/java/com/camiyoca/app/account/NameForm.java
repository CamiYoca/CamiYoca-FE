package com.camiyoca.app.account;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import com.camiyoca.app.R;
import com.camiyoca.app.ui.DesignLayout;

import java.util.function.Consumer;

/** Kolom nama pemain. Tombol Simpan mati selama nama masih kosong. */
public final class NameForm {
    private NameForm() {
    }

    public static void bind(DesignLayout view, String current, Consumer<String> save) {
        EditText field = view.findViewById(R.id.input_name);
        View button = view.findViewById(R.id.btn_simpan);
        TextView label = view.findViewById(R.id.label_kirim);
        Runnable refresh = () -> setReady(button, label, !nameIn(field).isEmpty());
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                refresh.run();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        if (!current.equals(view.getContext().getString(R.string.default_name))) field.setText(current);
        field.setSelection(field.length());
        refresh.run();
        Runnable submit = () -> {
            String name = nameIn(field);
            if (!name.isEmpty()) save.accept(name);
        };
        button.setOnClickListener(v -> submit.run());
        field.setOnEditorActionListener((v, action, event) -> {
            submit.run();
            return true;
        });
    }

    /** Tombol mati memakai warna abu dari desain dan tidak bisa ditekan. */
    public static void setReady(View button, TextView label, boolean ready) {
        button.setEnabled(ready);
        button.setBackgroundResource(ready ? R.drawable.hotspot : R.drawable.bg_action_disabled);
        label.setTextColor(label.getContext().getColor(ready ? R.color.surface : R.color.disabled_text));
        label.bringToFront();
        if (ready) button.bringToFront();
    }

    private static String nameIn(EditText field) {
        return field.getText().toString().trim();
    }
}
