package io.github.greenjoshi.spieleinfach.ui;

import android.text.Editable;
import android.text.TextWatcher;

import java.util.function.Consumer;

final class SimpleTextWatcher implements TextWatcher {
    private final Consumer<String> onChanged;

    SimpleTextWatcher(Consumer<String> onChanged) {
        this.onChanged = onChanged;
    }

    @Override
    public void beforeTextChanged(CharSequence s, int start, int count, int after) {
    }

    @Override
    public void onTextChanged(CharSequence s, int start, int before, int count) {
    }

    @Override
    public void afterTextChanged(Editable text) {
        onChanged.accept(text.toString());
    }
}
