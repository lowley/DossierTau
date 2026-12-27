package lorry.dossiertau.ui.memo

import androidx.compose.ui.text.TextRange
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

import androidx.compose.runtime.*
import androidx.lifecycle.viewModelScope
import com.mohamedrejeb.richeditor.model.RichTextState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lorry.dossiertau.data.model.TauItem
import lorry.dossiertau.data.model.fullPath
import lorry.dossiertau.data.model.isFolder
import lorry.dossiertau.support.littleClasses.path
import lorry.dossiertau.ui.support.capsule.utilities.CapsuleData
import lorry.dossiertau.ui.support.capsule.utilities.FileMetadataManager
import lorry.dossiertau.ui.support.capsule.utilities.Memo
import java.io.File

private suspend fun FileMetadataManager.readTarget(item: TauItem): Pair<File, CapsuleData> {
    val target = File(item.fullPath.path)
    if (item.isFolder()) {
        check(target.isDirectory)
        val html = File(target, ".folderPicture.html")
        return html to if (html.exists()) readForEdit(html) else CapsuleData()
    }
    check(target.isFile)
    return target to readForEdit(target)
}

class MemoViewModel : ViewModel() {
    private val _isDisplayingMemo = MutableStateFlow(false)

    val isDisplayingMemo: StateFlow<Boolean> = _isDisplayingMemo
    private fun setIsDisplayingMemo(isVisible: Boolean) {
        _isDisplayingMemo.value = isVisible
    }
    private val _isDisplayingMemoPalette = MutableStateFlow(false)
    val isDisplayingMemoPalette: StateFlow<Boolean> = _isDisplayingMemoPalette

    fun setIsDisplayingMemoPalette(isVisible: Boolean) {
        _isDisplayingMemoPalette.value = isVisible
    }
    private val _savedSelectedRange = MutableStateFlow<TextRange?>(null)
    val savedSelectedRange: StateFlow<TextRange?> = _savedSelectedRange

    fun setSavedSelectedRange(newSelection: TextRange?) {
        _savedSelectedRange.value = newSelection
    }

    private val storage = FileMetadataManager()
    private var target: TauItem? = null
    private var original: String? = null
    private var baseline = ""
    var editor by mutableStateOf(RichTextState())
        private set
    var busy by mutableStateOf(false)
        private set
    var ready by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var pendingHtml by mutableStateOf<String?>(null)
        private set

    private fun runTask(message: String, task: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = message
            } finally {
                busy = false
            }
        }
    }

    fun open(item: TauItem) {
        if (busy || isDisplayingMemo.value) return
        target = item
        setIsDisplayingMemo(true)
        runTask("Lecture du résumé impossible.") {
            original = withContext(Dispatchers.IO) { storage.readTarget(item).second.memo2 }
            editor = RichTextState().apply {
                setHtml(original.orEmpty())
                selection = TextRange.Zero
            }
            baseline = editor.toHtml()
            ready = true
        }
    }

    fun requestImport(read: suspend () -> String) {
        runTask("Impossible de lire ce document HTML.") {
            val html = withContext(Dispatchers.IO) { read() }
            require(html.isNotBlank())
            if (editor.annotatedString.text.isBlank()) applyHtml(html)
            else pendingHtml = html
        }
    }

    private fun applyHtml(html: String) {
        val replacement = RichTextState().apply { setHtml(html) }
        require(replacement.annotatedString.text.isNotBlank())
        editor = replacement
    }

    fun confirmImport(accept: Boolean) {
        val html = pendingHtml ?: return
        pendingHtml = null
        if (accept) runTask("Contenu HTML illisible.") { applyHtml(html) }
    }

    fun save(content: String) {
        val item = target ?: return
        if (!ready || busy) return
        if (editor.toHtml() == baseline) {
            close()
            return
        }
        runTask("Enregistrement impossible. Vérifiez le fichier et ses permissions.") {
            withContext(Dispatchers.IO) {
                val (file, latest) = storage.readTarget(item)
                check(latest.memo2 == original)
                check(storage.replaceCapsule(file.path, Memo(content).update(latest)))
            }
            close()
        }
    }

    fun dismissError() {
        error = null
        if (!ready) close()
    }

    fun close() {
        setIsDisplayingMemoPalette(false)
        setSavedSelectedRange(null)
        setIsDisplayingMemo(false)
        pendingHtml = null
        target = null
        original = null
        baseline = ""
        editor = RichTextState()
        ready = false
        error = null
    }
}
