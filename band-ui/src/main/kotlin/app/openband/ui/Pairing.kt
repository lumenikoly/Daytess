package app.openband.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.openband.api.pairingKey

fun ComponentActivity.showPairingKey(previous: String, onSubmit: (String) -> Unit) = setContent {
    BandTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            var text by remember { mutableStateOf(previous) }
            var invalid by remember { mutableStateOf(false) }
            var visible by remember { mutableStateOf(false) }
            Column(Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ActionIcon(R.drawable.band_close, l(R.string.daytess_cancel_connection), { finish() })
                Text(l(R.string.daytess_band_key), style = MaterialTheme.typography.headlineLarge)
                Text(l(R.string.daytess_paste_your_band_s_connection_key))
                OutlinedTextField(text, { text = it; invalid = false }, modifier = Modifier.fillMaxWidth(),
                    label = { Text(l(R.string.daytess_connection_key)) }, singleLine = true, isError = invalid, shape = DaytessSpace.control,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    supportingText = { Text(if (invalid) l(R.string.daytess_check_the_key_enter_32_characters_using_digits_0_9_and_letters_a)
                        else l(R.string.daytess_text_32_characters)) })
                LinkAction(if (visible) l(R.string.daytess_hide_key) else l(R.string.daytess_show_key)) { visible = !visible }
                Button(onClick = {
                    val key = pairingKey(text)
                    if (key == null) invalid = true else onSubmit(key)
                }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth(),
                    shape = DaytessSpace.control) { Text(l(R.string.daytess_connect_0388)) }
            }
        }
    }
}
