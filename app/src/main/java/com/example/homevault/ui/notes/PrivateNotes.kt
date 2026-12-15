package com.example.homevault.ui.notes

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.homevault.HomeVaultApp
import com.example.homevault.data.Note
import com.example.homevault.security.askScreenLock
import com.example.homevault.security.screenLockAvailable

/** A note title that is blurred when the note is private (masked on phones too old to blur). */
@Composable
fun NoteTitle(note: Note, style: TextStyle, modifier: Modifier = Modifier) {
    val title = note.title.ifBlank { "Untitled" }
    if (!note.hidden) {
        Text(title, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
        return
    }
    // Screen readers and UI dumps get "Private note", never the real title.
    Box(modifier.clearAndSetSemantics { contentDescription = "Private note" }) {
        if (Build.VERSION.SDK_INT >= 31) {
            Text(title, style = style, maxLines = 1, overflow = TextOverflow.Clip, modifier = Modifier.blur(7.dp))
        } else {
            Text("•".repeat(title.length.coerceIn(6, 14)), style = style, maxLines = 1)
        }
    }
}

/**
 * Runs [action] straight away for ordinary notes; for a private one, only after the phone's screen
 * lock confirms it's the owner. Phones without a screen lock have nothing to check, so it just runs.
 */
@Composable
fun rememberPrivateGuard(): (note: Note, title: String, action: () -> Unit) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { note, title, action ->
            val activity = context as FragmentActivity
            val lock = (context.applicationContext as HomeVaultApp).lock
            if (note.hidden && screenLockAvailable(activity)) askScreenLock(activity, lock, title, "This note is private", action)
            else action()
        }
    }
}
