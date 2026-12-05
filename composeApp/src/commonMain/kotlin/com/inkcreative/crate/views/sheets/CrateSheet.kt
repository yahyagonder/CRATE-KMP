//
//  CrateSheet.kt
//  crate
//
//  The bottom sheet (on compact screens) or centered modal dialog (on Desktop)
//  every CRATE sheet is presented in, themed to match.
//

package com.inkcreative.crate.views.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.inkcreative.crate.designsystem.CrateMetrics
import com.inkcreative.crate.designsystem.LocalCrateTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrateSheet(
    onDismiss: () -> Unit,
    background: Color = LocalCrateTheme.current.background,
    fullHeight: Boolean = true,
    dismissable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val theme = LocalCrateTheme.current
    BoxWithConstraints {
        val isExpanded = maxWidth >= CrateMetrics.desktopExpandedThreshold
        if (isExpanded) {
            Dialog(
                onDismissRequest = { if (dismissable) onDismiss() },
                properties = DialogProperties(
                    usePlatformDefaultWidth = false,
                    dismissOnBackPress = dismissable,
                    dismissOnClickOutside = dismissable
                )
            ) {
                val shape = RoundedCornerShape(14.dp)
                Column(
                    Modifier
                        .widthIn(min = 420.dp, max = 640.dp)
                        .heightIn(max = 660.dp)
                        .fillMaxWidth(0.85f)
                        .clip(shape)
                        .background(background, shape)
                        .border(1.dp, theme.border, shape)
                        .padding(top = 8.dp)
                ) {
                    CompositionLocalProvider(LocalContentColor provides theme.primaryText) {
                        content()
                    }
                }
            }
        } else {
            val state = rememberModalBottomSheetState(
                skipPartiallyExpanded = fullHeight,
                confirmValueChange = { dismissable }
            )
            ModalBottomSheet(
                onDismissRequest = { if (dismissable) onDismiss() },
                sheetState = state,
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                containerColor = background,
                contentColor = theme.primaryText,
                tonalElevation = 0.dp,
                dragHandle = {
                    Box(Modifier.padding(top = 8.dp, bottom = 4.dp).size(width = 36.dp, height = 5.dp).background(theme.border, CircleShape))
                }
            ) {
                CompositionLocalProvider(LocalContentColor provides theme.primaryText) {
                    content()
                }
            }
        }
    }
}
