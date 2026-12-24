package com.benji.partybell.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.benji.partybell.AppSettings
import com.benji.partybell.Demo

@Composable
internal fun DeveloperSection(settings: AppSettings, paired: Boolean, onCharacter: () -> Unit, onOff: () -> Unit) {
    val context = LocalContext.current
    var demo by remember { mutableStateOf(settings.demo) }
    val character: @Composable (Modifier) -> Unit = { row -> NavRow("Character", "", row, RowPadding, onClick = onCharacter) }
    Group(
        "Developer",
        listOfNotNull(
            { row ->
                SwitchRow("Demo mode", demo, row) {
                    demo = it
                    Demo.set(context, settings, it)
                }
            },
            character.takeIf { demo && !paired },
            { row ->
                NavRow("Turn off developer mode", "", row, RowPadding) {
                    Demo.set(context, settings, false)
                    settings.developer = false
                    onOff()
                }
            },
        ),
    )
}
