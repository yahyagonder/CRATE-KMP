//
//  CrateIcons.kt
//  crate
//
//  The Material Symbols (Rounded) counterparts of the SF Symbols the iOS app uses.
//  The drawables (res/drawable/ms_*.xml) come from tools/fetch_symbols.py.
//

package com.inkcreative.crate.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.inkcreative.crate.R
import com.inkcreative.crate.models.FileKind

object CrateIcons {
    val Sun: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_light_mode_fill)
    val Moon: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_dark_mode_fill)
    val Info: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_info)
    val Import: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_download)
    val Plus: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_add)
    val Search: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_search)
    val ClearField: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_cancel_fill)
    val Check: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_check)
    val Close: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_close)
    val LockFilled: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_lock_fill)
    val LockOpenFilled: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_lock_open_right_fill)
    val Lock: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_lock)
    val ArrowRight: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_arrow_forward)
    val Warning: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_warning_fill)
    val Filter: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_filter_list)
    val Extract: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_vertical_align_bottom)
    val AddFiles: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_note_add)
    val AddFolder: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_create_new_folder)
    val DropTray: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_move_to_inbox)
    val Key: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_key_fill)
    val BoxFilled: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_inventory_2_fill)
    val Box: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_inventory_2)
    val ArchiveBox: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_archive)
    val Cube: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_view_in_ar)
    val Failure: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_report)
    val Photo: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_image)
    val Eye: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_visibility)
    val EyeOff: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_visibility_off)
    val KeyOutline: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_key)
    val Edit: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_edit)
    val Folder: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_folder)
    val Share: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_share)
    val Trash: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_delete)
    val History: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_history)
    val Shield: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_security)
    val Power: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_power_settings_new)
    val Disclosure: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ms_expand_more)
}

val FileKind.icon: ImageVector
    @Composable get() = ImageVector.vectorResource(
        when (this) {
            FileKind.SCREENPLAY -> R.drawable.ms_movie
            FileKind.TEXT -> R.drawable.ms_description
            FileKind.MARKDOWN -> R.drawable.ms_notes
            FileKind.PDF -> R.drawable.ms_picture_as_pdf
            FileKind.AUDIO_PCM -> R.drawable.ms_graphic_eq
            FileKind.AUDIO_COMPRESSED -> R.drawable.ms_music_note
            FileKind.VIDEO -> R.drawable.ms_smart_display
            FileKind.IMAGE -> R.drawable.ms_image
            FileKind.DESIGN -> R.drawable.ms_palette
            FileKind.CONFIG -> R.drawable.ms_list_alt
            FileKind.CHECKSUM -> R.drawable.ms_verified
            FileKind.LIBRARY -> R.drawable.ms_extension
            FileKind.CODE -> R.drawable.ms_code
            FileKind.ARCHIVE -> R.drawable.ms_inventory_2
            FileKind.BINARY -> R.drawable.ms_terminal
            FileKind.PROJECT -> R.drawable.ms_tune
            FileKind.JUNK -> R.drawable.ms_visibility_off
            FileKind.FOLDER -> R.drawable.ms_folder
            FileKind.GENERIC -> R.drawable.ms_draft
        }
    )
