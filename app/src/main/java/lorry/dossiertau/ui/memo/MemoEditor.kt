package lorry.dossiertau.ui.memo

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.mohamedrejeb.richeditor.model.RichTextState
import com.mohamedrejeb.richeditor.ui.material3.RichTextEditor
import lorry.dossiertau.R
import lorry.dossiertau.ui.memo.MemoComponent.Companion.EditorAction

@Composable
fun MemoEditor(
    modifier: Modifier = Modifier,
    richTextState: RichTextState,
    closeMemo: () -> Unit,
    memoViewModel: MemoViewModel,
    context: Context,
) {
    val resolver = context.applicationContext.contentResolver
    val openHtml = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) memoViewModel.requestImport {
            val stream = requireNotNull(resolver.openInputStream(uri))
            stream.bufferedReader(Charsets.UTF_8).use { reader ->
                val buffer = CharArray(8192)
                val html = StringBuilder()
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    require(html.length + count <= 2_000_000)
                    html.append(buffer, 0, count)
                }
                html.toString().removePrefix("\uFEFF")
            }
        }
    }

    Column(
        modifier = modifier
            .width(500.dp)
            .height(400.dp)
            .zIndex(15f)
    ) {

        RichTextEditor(
            state = richTextState,
            modifier = Modifier
                .clip(
                    RoundedCornerShape(
                        topStart = 8.dp,
                        topEnd = 8.dp,
                        bottomStart = 0.dp,
                        bottomEnd = 0.dp
                    )
                )
                .background(Color.White)
                .weight(1f)
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = Color.DarkGray,
                    shape = RoundedCornerShape(
                        topStart = 8.dp,
                        topEnd = 8.dp,
                        bottomStart = 0.dp,
                        bottomEnd = 0.dp
                    )
                ),
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .background(Color.DarkGray)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                EditorAction(
                    iconRes = R.drawable.bold,
                    active = true
                ) {
                    richTextState.toggleSpanStyle(SpanStyle(fontWeight = FontWeight.Bold))
                }

                EditorAction(
                    iconRes = R.drawable.underline,
                    active = true
                ) {
                    richTextState.toggleSpanStyle(SpanStyle(textDecoration = TextDecoration.Underline))
                }

                EditorAction(
                    iconRes = R.drawable.italic,
                    active = true
                ) {
                    richTextState.toggleSpanStyle(SpanStyle(fontStyle = FontStyle.Italic))
                }

                EditorAction(
                    iconRes = R.drawable.strikethrough,
                    active = true
                ) {
                    richTextState.toggleSpanStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                }

                EditorAction(
                    iconRes = R.drawable.leftalign,
                    active = true
                ) {
                    richTextState.toggleParagraphStyle(
                        ParagraphStyle(
                            textAlign = TextAlign.Start
                        )
                    )
                }

                EditorAction(
                    iconRes = R.drawable.centeralign,
                    active = true
                ) {
                    richTextState.toggleParagraphStyle(
                        ParagraphStyle(
                            textAlign = TextAlign.Center
                        )
                    )
                }

                EditorAction(
                    iconRes = R.drawable.rightalign,
                    active = true
                ) {
                    richTextState.toggleParagraphStyle(
                        ParagraphStyle(
                            textAlign = TextAlign.End
                        )
                    )
                }


                fun TextUnit.nextFontSize(): TextUnit {
                    return when  (this){
                        8.sp -> 10.sp
                        10.sp -> 12.sp
                        12.sp -> 14.sp
                        14.sp -> 16.sp
                        16.sp -> 18.sp
                        18.sp -> 20.sp
                        20.sp -> 22.sp
                        22.sp -> 24.sp
                        24.sp -> 8.sp
                        else -> 16.sp
                    }
                }

                EditorAction(
                    iconRes = R.drawable.textsize,
                    active = true
                ) {
                    val currentSpanStyle = richTextState.currentSpanStyle
                    val currentFontSize = currentSpanStyle.fontSize

                    richTextState.toggleSpanStyle(
                        spanStyle = SpanStyle(fontSize = currentFontSize.nextFontSize())
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .background(Color.DarkGray)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                IconButton(onClick = {
                    val onlyBr = Regex("^<br>$")
                    var editorContent = richTextState.toHtml()
                        .replace(onlyBr, "")

                    val nothingImportant = Regex("^\\s*$")
                    val nothingImportant2 =
                        Regex("^(<br>|\\s|<p>|</p>|&Tab;)*$")

                    if (editorContent.matches(nothingImportant)
                        || editorContent.matches((nothingImportant2))
                    )
                        editorContent = ""

                    memoViewModel.save(editorContent)
                }) {
                    Icon(
                        modifier = Modifier.size(24.dp),
                        painter = painterResource(id = R.drawable.enregistrer),
                        tint = Color(0xFFd1495b),
                        contentDescription = "Enregistrer"
                    )
                }

                EditorAction(
                    iconRes = R.drawable.palette,
                    active = true
                ) {
                    memoViewModel.setSavedSelectedRange(richTextState.selection)
                    richTextState.selection = TextRange(
                        start = richTextState.selection.start,
                        end = richTextState.selection.start
                    )

                    memoViewModel.setIsDisplayingMemoPalette(true)
                }

                EditorAction(
                    iconRes = R.drawable.paste,
                    active = true
                ) {
                    val clipboardContent = MemoComponent.getClipboardText(context)
                    if (clipboardContent == null)
                        return@EditorAction

                    memoViewModel.requestImport { clipboardContent }
                }

                TextButton(onClick = {
                    openHtml.launch(arrayOf("text/html", "application/xhtml+xml", "text/plain"))
                }) {
                    Text("HTML", color = Color.White)
                }

                EditorAction(R.drawable.clear, active = true) {
                    richTextState.addParagraphStyle(ParagraphStyle(textAlign = TextAlign.Left))
                    richTextState.addParagraphStyle(ParagraphStyle(textIndent = TextIndent(firstLine = 0.sp, restLine = 0.sp)))
                    richTextState.addSpanStyle(SpanStyle(fontStyle = FontStyle.Normal))
                    richTextState.addSpanStyle(SpanStyle(color = Color.Black))
                    richTextState.addSpanStyle(SpanStyle(fontWeight = FontWeight.Normal))
                    richTextState.addSpanStyle(SpanStyle(fontSize = 16.sp))
                }

                IconButton(onClick = {
                    closeMemo()
                }) {
                    Icon(
                        modifier = Modifier.size(24.dp),
                        painter = painterResource(id = R.drawable.exit),
                        tint = Color(0xFFd1495b),
                        contentDescription = "Fermer sans enregistrer"
                    )
                }
            }
        }
    }
}
