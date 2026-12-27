package lorry.dossiertau.ui.memo

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.elixer.palette.Presets
import com.elixer.palette.composables.Palette
import com.elixer.palette.constraints.HorizontalAlignment
import com.elixer.palette.constraints.VerticalAlignment

class MemoComponent(private val memoViewModel: MemoViewModel) : IMemoComponent {
    override val isDisplayingMemo = memoViewModel.isDisplayingMemo
    override fun isDisplayed() = isDisplayingMemo.value

    override fun closeMemo() {
        if (memoViewModel.busy) return
        if (memoViewModel.isDisplayingMemoPalette.value) {
            memoViewModel.savedSelectedRange.value?.let { memoViewModel.editor.selection = it }
            memoViewModel.setIsDisplayingMemoPalette(false)
        } else memoViewModel.close()
    }

    @Composable
    override fun Render() {
        if (!isDisplayingMemo.collectAsState().value) return
        val richTextState = memoViewModel.editor
        Dialog(
            onDismissRequest = ::closeMemo,
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (memoViewModel.ready) {
                    key(richTextState) {
                        MemoEditor(
                            richTextState = richTextState,
                            closeMemo = ::closeMemo,
                            memoViewModel = memoViewModel,
                            context = LocalContext.current
                        )
                    }
                }
                if (memoViewModel.isDisplayingMemoPalette.collectAsState().value) {
                    ColorPalette()
                }
                if (memoViewModel.busy) {
                    Dialog(onDismissRequest = {}) { CircularProgressIndicator() }
                }
                if (memoViewModel.pendingHtml != null) {
                    AlertDialog(
                        onDismissRequest = { memoViewModel.confirmImport(false) },
                        title = { Text("Remplacer le résumé actuel ?") },
                        text = { Text("Le fichier d’origine restera inchangé jusqu’à l’enregistrement.") },
                        confirmButton = {
                            TextButton(onClick = { memoViewModel.confirmImport(true) }) { Text("Remplacer") }
                        },
                        dismissButton = {
                            TextButton(onClick = { memoViewModel.confirmImport(false) }) { Text("Annuler") }
                        }
                    )
                }
            }
        }
        memoViewModel.error?.let { message ->
            val dismiss = {
                memoViewModel.error = null
                if (!memoViewModel.ready) closeMemo()
            }
            AlertDialog(onDismissRequest = dismiss, text = { Text(message) },
                confirmButton = { TextButton(onClick = dismiss) { Text("Fermer") } })
        }
    }

    @Composable
    private fun ColorPalette() {
        val richTextState = memoViewModel.editor
        Dialog(onDismissRequest = ::closeMemo, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            val keyboardController = LocalSoftwareKeyboardController.current
            LaunchedEffect(Unit) { keyboardController?.hide() }

            Column(
                modifier = Modifier.Companion
                    .fillMaxSize()
                    .zIndex(25f),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Companion.CenterHorizontally
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.Companion.CenterVertically
                ) {
                    Palette(
                        defaultColor = Color.Companion.Magenta,
                        buttonSize = 100.dp,
                        swatches = Presets.Companion.material(),
                        innerRadius = 400f,
                        strokeWidth = 120f,
                        spacerRotation = 5f,
                        spacerOutward = 2f,
                        verticalAlignment = VerticalAlignment.Middle,
                        horizontalAlignment = HorizontalAlignment.Center,
                        onColorSelected = { color ->
                            memoViewModel.setIsDisplayingMemoPalette(false)
                            val saved =
                                memoViewModel.savedSelectedRange.value
                                    ?: return@Palette
                            richTextState.selection = saved
                            richTextState.addSpanStyle(
                                SpanStyle(
                                    color = color
                                )
                            )
                        }
                    )
                }
            }
        }
    }

    companion object{
        fun getClipboardText(context: Context): String? {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clipData = clipboard.primaryClip
            val item = clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)
            return item?.htmlText ?: item?.text?.toString()
        }

        @Composable
        public fun EditorAction(
            @DrawableRes iconRes: Int,
            active: Boolean,
            onClick: () -> Unit,
        ) {
            IconButton(onClick = onClick) {
                Icon(
                    modifier = Modifier.size(24.dp),
                    painter = painterResource(id = iconRes),
                    tint = if (active) Color.White else Color.Black,
                    contentDescription = null
                )
            }
        }
    }
}
