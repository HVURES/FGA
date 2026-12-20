package io.github.fate_grand_automata.configui

import androidx.compose.material3.Text
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

fun main() = application {
    Window(onCloseRequest = { exitApplication() }, title = "FGA Battle Config") {
        Text("scaffold ok")
    }
}
