package io.github.fate_grand_automata.configui.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.github.fate_grand_automata.configui.support.CaptureUiState
import io.github.fate_grand_automata.configui.support.NamerDraft
import io.github.fate_grand_automata.configui.support.SupportCapture
import io.github.fate_grand_automata.configui.support.SupportSlot
import io.github.fate_grand_automata.configui.support.clearTempCaptures
import io.github.fate_grand_automata.configui.support.saveCheckedSlots
import io.github.fate_grand_automata.configui.support.supportSlots
import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.macos.imaging.DirStorageProvider
import java.io.File
import org.jetbrains.skia.Image as SkiaImage

/**
 * The Support Builder tab: capture support templates from the iPhone Mirroring
 * window, then name and save them. Capture runs off the UI thread via a single
 * resident HostComponent; the script-thread exit is marshalled back to update
 * captureState. On Success the 10-slot namer is shown. The data dir arrives from
 * the CLI argument, never hardcoded.
 */
@Composable
fun SupportBuilderScreen(dataDir: File, capture: SupportCapture, captureState: MutableState<CaptureUiState>) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Support Builder", style = MaterialTheme.typography.titleMedium)
        if (captureState.value == CaptureUiState.Success) {
            SupportNamer(
                dataDir = dataDir,
                onClear = { captureState.value = CaptureUiState.Idle },
            )
        } else {
            CaptureSection(capture = capture, captureState = captureState)
        }
    }
}

@Composable
private fun CaptureSection(capture: SupportCapture, captureState: MutableState<CaptureUiState>) {
    Text("Capture support servant, craft essence, and friend-name templates from the iPhone Mirroring window.")
    Text("The game must already be on the support-selection screen — capture does not navigate or tap.")
    Button(
        onClick = { capture.start() },
        enabled = captureState.value != CaptureUiState.Capturing,
    ) {
        Text(if (captureState.value == CaptureUiState.Capturing) "Capturing..." else "Capture")
    }
    when (val state = captureState.value) {
        CaptureUiState.Idle -> {}
        CaptureUiState.Capturing -> Text("Capturing support images...")
        CaptureUiState.NotFound -> Text("No support entries found on screen.")
        is CaptureUiState.Failed -> Text("Capture failed: ${state.message}")
        CaptureUiState.Success -> {}
    }
}

@Composable
private fun SupportNamer(dataDir: File, onClear: () -> Unit) {
    val tempDir = remember(dataDir) { File(dataDir, "support/temp") }
    val storage = remember(dataDir) { DirStorageProvider(MirrorConfig(dataDir = dataDir)) }
    val slots = remember(tempDir) { supportSlots(tempDir).filter { it.file.exists() } }
    val draft = remember { NamerDraft() }
    var invalidSlots by remember { mutableStateOf<List<SupportSlot>>(emptyList()) }
    var saved by remember { mutableStateOf(false) }
    var hiddenSlots by remember { mutableStateOf<Set<SupportSlot>>(emptySet()) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Check a slot, type a name, then Save. Nothing is saved until you press Save.")
        slots.filter { it !in hiddenSlots }.forEach { slot ->
            key(slot) {
                NamerSlotRow(slot = slot, draft = draft, isError = slot in invalidSlots)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val invalid = saveCheckedSlots(draft, slots, storage)
                    invalidSlots = invalid
                    saved = invalid.isEmpty()
                    // A saved slot's temp file is deleted on success; hide those rows so the
                    // namer only shows what remains, matching Android's SupportImgEntry.rename.
                    hiddenSlots = slots.filter { draft.isChecked(it) && !it.file.exists() }.toSet()
                },
            ) {
                Text("Save")
            }
            Button(
                onClick = {
                    clearTempCaptures(tempDir)
                    onClear()
                },
            ) {
                Text("Clear")
            }
        }
        if (saved) {
            Text("Saved.")
        } else if (invalidSlots.isNotEmpty()) {
            Text("Fix the highlighted names, then Save again.")
        }
    }
}

@Composable
private fun NamerSlotRow(slot: SupportSlot, draft: NamerDraft, isError: Boolean) {
    var checked by remember { mutableStateOf(draft.isChecked(slot)) }
    var name by remember { mutableStateOf(draft.nameOf(slot)) }
    val previewBitmap = remember(slot.file) {
        SkiaImage.makeFromEncoded(slot.file.readBytes()).toComposeImageBitmap()
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = checked,
            onCheckedChange = {
                checked = it
                if (it) {
                    draft.check(slot, name)
                } else {
                    draft.uncheck(slot)
                }
            },
        )
        Text(slot.label, modifier = Modifier.padding(end = 8.dp))
        Image(
            bitmap = previewBitmap,
            contentDescription = null,
            modifier = Modifier
                .padding(end = 8.dp)
                .size(width = 150.dp, height = 50.dp),
            contentScale = ContentScale.Fit,
        )
        if (checked) {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    draft.setName(slot, it)
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
    if (isError) {
        Text(
            "Invalid name: blank, or contains < > \" | : * ? \\ / , or starts with a dot or space.",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
