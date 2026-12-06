package androidx.preference;

import android.widget.EditText;

/** Preserves device-specific input types and validators in the Compose editor. */
public final class DaytessEditTextBinding {
    private DaytessEditTextBinding() {}

    public static void bind(EditTextPreference preference, EditText editor) {
        EditTextPreference.OnBindEditTextListener listener = preference.getOnBindEditTextListener();
        if (listener != null) listener.onBindEditText(editor);
    }
}
