package io.github.fate_grand_automata.configui.support

import io.github.fate_grand_automata.IStorageProvider
import io.github.fate_grand_automata.SupportImageKind
import io.github.fate_grand_automata.scripts.entrypoints.SupportImageMaker
import java.io.File

/**
 * One slot in the support namer: the image kind, a display label, and the captured
 * temp file it would be saved from. Mirrors an Android SupportImgEntry row.
 */
data class SupportSlot(val kind: SupportImageKind, val label: String, val file: File)

/**
 * The 10 slots SupportImageMaker produces, in the Android order: servant_0/1,
 * ce_0..ce_5, friend_0/1 - using the same path helpers the maker writes to.
 */
fun supportSlots(tempDir: File): List<SupportSlot> = listOf(
    SupportSlot(SupportImageKind.Servant, "Servant 1", SupportImageMaker.getServantImgPath(tempDir, 0)),
    SupportSlot(SupportImageKind.Servant, "Servant 2", SupportImageMaker.getServantImgPath(tempDir, 1)),
    SupportSlot(SupportImageKind.CE, "CE 1", SupportImageMaker.getCeImgPath(tempDir, 0)),
    SupportSlot(SupportImageKind.CE, "CE 2", SupportImageMaker.getCeImgPath(tempDir, 1)),
    SupportSlot(SupportImageKind.CE, "CE 3", SupportImageMaker.getCeImgPath(tempDir, 2)),
    SupportSlot(SupportImageKind.CE, "CE 4", SupportImageMaker.getCeImgPath(tempDir, 3)),
    SupportSlot(SupportImageKind.CE, "CE 5", SupportImageMaker.getCeImgPath(tempDir, 4)),
    SupportSlot(SupportImageKind.CE, "CE 6", SupportImageMaker.getCeImgPath(tempDir, 5)),
    SupportSlot(SupportImageKind.Friend, "Friend 1", SupportImageMaker.getFriendImgPath(tempDir, 0)),
    SupportSlot(SupportImageKind.Friend, "Friend 2", SupportImageMaker.getFriendImgPath(tempDir, 1)),
)

// Ported verbatim from the Android SupportImgEntry so the desktop namer accepts exactly
// what Android accepts: the first char may not be a dot or whitespace; one optional Folder/name level.
private const val INVALID_CHARS = """<>"\|:\*\?\\\/"""
private const val FILE_NAME_REGEX = """[^\.\s$INVALID_CHARS][^$INVALID_CHARS]*"""
private val nameRegex = Regex("""$FILE_NAME_REGEX(/$FILE_NAME_REGEX)?""")

fun isValidName(name: String): Boolean {
    if (name.isBlank()) {
        return false
    }
    return nameRegex.matches(name)
}

/**
 * Mutable draft of the namer: which slots are checked and their typed names. Mirrors
 * the Android validate-all-then-save ordering - validateAll() flags only CHECKED slots
 * whose name is blank or fails the regex.
 */
class NamerDraft {
    private val checkedNames = mutableMapOf<SupportSlot, String>()

    fun check(slot: SupportSlot, name: String) {
        checkedNames[slot] = name
    }

    fun uncheck(slot: SupportSlot) {
        checkedNames.remove(slot)
    }

    fun setName(slot: SupportSlot, name: String) {
        if (slot in checkedNames) {
            checkedNames[slot] = name
        }
    }

    fun isChecked(slot: SupportSlot): Boolean = slot in checkedNames

    fun nameOf(slot: SupportSlot): String = checkedNames[slot] ?: ""

    fun validateAll(): List<SupportSlot> = checkedNames.filter { !isValidName(it.value) }.keys.toList()
}

/**
 * Android's validate-all-then-save ordering (SupportImageNamer.kt:127-131): validate every
 * checked slot's name first; if any is invalid, save NOTHING and return the invalid slots so
 * the UI can flag them. If all are valid, save each checked slot through writeSupportImage
 * (folder-qualified names create their parent folder; a collision never clobbers) and delete
 * the temp file. A slot whose write fails keeps its temp file and is reported, so one bad slot
 * neither aborts the rest nor loses its crop. Returns the invalid slots, or the slots that failed
 * to save, or empty when all saved.
 */
fun saveCheckedSlots(draft: NamerDraft, slots: List<SupportSlot>, storage: IStorageProvider): List<SupportSlot> {
    val invalid = draft.validateAll()
    if (invalid.isNotEmpty()) {
        return invalid
    }
    val failed = mutableListOf<SupportSlot>()
    slots.forEach { slot ->
        if (draft.isChecked(slot) && slot.file.exists()) {
            val targetName = "${draft.nameOf(slot)}.png"
            runCatching {
                slot.file.inputStream().use { input ->
                    storage.writeSupportImage(slot.kind, targetName).use { output ->
                        input.copyTo(output)
                    }
                }
            }.onSuccess {
                slot.file.delete()
            }.onFailure {
                failed.add(slot)
            }
        }
    }
    return failed
}

/**
 * Deletes every file in the capture temp directory, discarding the unsaved crops so the
 * next capture starts from a clean set. Mirrors SupportImageMaker.cleanExtractFolder();
 * saved images under support/<kind>/ are untouched.
 */
fun clearTempCaptures(tempDir: File) {
    tempDir.listFiles()?.forEach { it.delete() }
}
