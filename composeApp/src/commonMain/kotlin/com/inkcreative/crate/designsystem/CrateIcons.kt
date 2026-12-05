//
//  CrateIcons.kt
//  crate
//
//  The Material Symbols (Rounded) counterparts of the SF Symbols the iOS app uses.
//

package com.inkcreative.crate.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.inkcreative.crate.generated.resources.Res
import com.inkcreative.crate.generated.resources.*
import com.inkcreative.crate.models.FileKind
import org.jetbrains.compose.resources.vectorResource

object CrateIcons {
    val Sun: ImageVector @Composable get() = vectorResource(Res.drawable.ms_light_mode_fill)
    val Moon: ImageVector @Composable get() = vectorResource(Res.drawable.ms_dark_mode_fill)
    val Info: ImageVector @Composable get() = vectorResource(Res.drawable.ms_info)
    val Import: ImageVector @Composable get() = vectorResource(Res.drawable.ms_download)
    val Plus: ImageVector @Composable get() = vectorResource(Res.drawable.ms_add)
    val Search: ImageVector @Composable get() = vectorResource(Res.drawable.ms_search)
    val ClearField: ImageVector @Composable get() = vectorResource(Res.drawable.ms_cancel_fill)
    val Check: ImageVector @Composable get() = vectorResource(Res.drawable.ms_check)
    val Close: ImageVector @Composable get() = vectorResource(Res.drawable.ms_close)
    val LockFilled: ImageVector @Composable get() = vectorResource(Res.drawable.ms_lock_fill)
    val LockOpenFilled: ImageVector @Composable get() = vectorResource(Res.drawable.ms_lock_open_right_fill)
    val Lock: ImageVector @Composable get() = vectorResource(Res.drawable.ms_lock)
    val ArrowRight: ImageVector @Composable get() = vectorResource(Res.drawable.ms_arrow_forward)
    val Warning: ImageVector @Composable get() = vectorResource(Res.drawable.ms_warning_fill)
    val Filter: ImageVector @Composable get() = vectorResource(Res.drawable.ms_filter_list)
    val Extract: ImageVector @Composable get() = vectorResource(Res.drawable.ms_vertical_align_bottom)
    val AddFiles: ImageVector @Composable get() = vectorResource(Res.drawable.ms_note_add)
    val AddFolder: ImageVector @Composable get() = vectorResource(Res.drawable.ms_create_new_folder)
    val DropTray: ImageVector @Composable get() = vectorResource(Res.drawable.ms_move_to_inbox)
    val Key: ImageVector @Composable get() = vectorResource(Res.drawable.ms_key_fill)
    val BoxFilled: ImageVector @Composable get() = vectorResource(Res.drawable.ms_inventory_2_fill)
    val Box: ImageVector @Composable get() = vectorResource(Res.drawable.ms_inventory_2)
    val ArchiveBox: ImageVector @Composable get() = vectorResource(Res.drawable.ms_archive)
    val Cube: ImageVector @Composable get() = vectorResource(Res.drawable.ms_view_in_ar)
    val Failure: ImageVector @Composable get() = vectorResource(Res.drawable.ms_report)
    val Photo: ImageVector @Composable get() = vectorResource(Res.drawable.ms_image)
    val Eye: ImageVector @Composable get() = vectorResource(Res.drawable.ms_visibility)
    val EyeOff: ImageVector @Composable get() = vectorResource(Res.drawable.ms_visibility_off)
    val KeyOutline: ImageVector @Composable get() = vectorResource(Res.drawable.ms_key)
    val Edit: ImageVector @Composable get() = vectorResource(Res.drawable.ms_edit)
    val Folder: ImageVector @Composable get() = vectorResource(Res.drawable.ms_folder)
    val Share: ImageVector @Composable get() = vectorResource(Res.drawable.ms_share)
    val Trash: ImageVector @Composable get() = vectorResource(Res.drawable.ms_delete)
    val History: ImageVector @Composable get() = vectorResource(Res.drawable.ms_history)
    val Shield: ImageVector @Composable get() = vectorResource(Res.drawable.ms_security)
    val Power: ImageVector @Composable get() = vectorResource(Res.drawable.ms_power_settings_new)
    val Disclosure: ImageVector @Composable get() = vectorResource(Res.drawable.ms_expand_more)
}

val FileKind.icon: ImageVector
    @Composable get() = vectorResource(
        when (this) {
            FileKind.SCREENPLAY -> Res.drawable.ms_movie
            FileKind.TEXT -> Res.drawable.ms_description
            FileKind.MARKDOWN -> Res.drawable.ms_notes
            FileKind.PDF -> Res.drawable.ms_picture_as_pdf
            FileKind.AUDIO_PCM -> Res.drawable.ms_graphic_eq
            FileKind.AUDIO_COMPRESSED -> Res.drawable.ms_music_note
            FileKind.VIDEO -> Res.drawable.ms_smart_display
            FileKind.IMAGE -> Res.drawable.ms_image
            FileKind.DESIGN -> Res.drawable.ms_palette
            FileKind.CONFIG -> Res.drawable.ms_list_alt
            FileKind.CHECKSUM -> Res.drawable.ms_verified
            FileKind.LIBRARY -> Res.drawable.ms_extension
            FileKind.CODE -> Res.drawable.ms_code
            FileKind.ARCHIVE -> Res.drawable.ms_inventory_2
            FileKind.BINARY -> Res.drawable.ms_terminal
            FileKind.PROJECT -> Res.drawable.ms_tune
            FileKind.JUNK -> Res.drawable.ms_visibility_off
            FileKind.FOLDER -> Res.drawable.ms_folder
            FileKind.GENERIC -> Res.drawable.ms_draft
        }
    )
