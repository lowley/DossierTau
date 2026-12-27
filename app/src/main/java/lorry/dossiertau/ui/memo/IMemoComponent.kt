package lorry.dossiertau.ui.memo

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow

interface IMemoComponent {

    val isDisplayingMemo: StateFlow<Boolean>
    fun isDisplayed(): Boolean
    fun closeMemo()

    @Composable
    fun Render()
}
