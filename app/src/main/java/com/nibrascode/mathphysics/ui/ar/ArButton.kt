package com.nibrascode.mathphysics.ui.ar

import android.content.Intent
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import kotlinx.coroutines.delay

/** "View in AR" — rendered only once ARCore reports the device as supported; nothing otherwise. */
@Composable
fun ArButton(intent: () -> Intent) {
    val ctx = LocalContext.current
    if (LocalInspectionMode.current) return
    var supported by remember { mutableStateOf(ArSupport.isSupported(ctx)) }
    LaunchedEffect(Unit) { var tries = 0; while (supported == null && tries++ < 20) { delay(250); supported = ArSupport.isSupported(ctx) } }
    if (supported != true) return
    OutlinedButton(onClick = { ctx.startActivity(intent()) }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Outlined.ViewInAr, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.ar_view))
    }
}
