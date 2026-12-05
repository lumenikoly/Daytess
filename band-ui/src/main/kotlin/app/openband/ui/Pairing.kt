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
                ActionIcon(R.drawable.band_close, "Отменить подключение", { finish() })
                Text("Ключ браслета", style = MaterialTheme.typography.headlineLarge)
                Text("Введите ключ, с которым этот Xiaomi Smart Band 10 подключался к Gadgetbridge.")
                OutlinedTextField(text, { text = it; invalid = false }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("Ключ подключения") }, singleLine = true, isError = invalid, shape = DaytessSpace.control,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    supportingText = { Text(if (invalid) "Проверьте ключ: нужны 32 символа 0–9 и A–F. Допустим префикс 0x."
                        else "32 символа · можно вставить из буфера обмена") })
                LinkAction(if (visible) "Скрыть ключ" else "Показать ключ") { visible = !visible }
                Button(onClick = {
                    val key = pairingKey(text)
                    if (key == null) invalid = true else onSubmit(key)
                }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth(),
                    shape = DaytessSpace.control) { Text("Подключить") }
            }
        }
    }
}
