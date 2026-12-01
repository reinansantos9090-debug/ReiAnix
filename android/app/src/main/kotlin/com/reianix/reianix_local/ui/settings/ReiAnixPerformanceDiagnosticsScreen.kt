package com.reianix.reianix_local.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reianix.reianix_local.R
import com.reianix.reianix_local.ui.diagnostics.ReiAnixPerformanceCapture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ReiAnixPerformanceDiagnosticsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by ReiAnixPerformanceCapture.status.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val report = requireNotNull(ReiAnixPerformanceCapture.report())
                        val bytes = report.toByteArray(Charsets.UTF_8)
                        requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use {
                            it.write(bytes)
                            it.flush()
                        }
                        requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                            val actual = ByteArray(bytes.size)
                            var offset = 0
                            while (offset < actual.size) {
                                val n = input.read(actual, offset, actual.size - offset)
                                check(n > 0)
                                offset += n
                            }
                            check(input.read() == -1 && actual.contentEquals(bytes))
                        }
                    }
                    message = R.string.performance_saved
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    message = R.string.performance_save_failed
                } finally { busy = false }
            }
        }
    }
    ReiAnixSettingsRoot {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SettingsHeader(title = stringResource(R.string.performance_title), subtitle = "", onBack = onBack)
                Text(stringResource(R.string.performance_instructions))
                Text(stringResource(when (status) {
                    ReiAnixPerformanceCapture.Status.IDLE -> R.string.performance_idle
                    ReiAnixPerformanceCapture.Status.RECORDING -> R.string.performance_recording
                    ReiAnixPerformanceCapture.Status.READY -> R.string.performance_ready
                }), style = MaterialTheme.typography.bodyMedium)
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy && status != ReiAnixPerformanceCapture.Status.RECORDING,
                    onClick = { message = null; ReiAnixPerformanceCapture.start(context) },
                ) { Text(stringResource(R.string.performance_start)) }
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = status == ReiAnixPerformanceCapture.Status.RECORDING,
                    onClick = { ReiAnixPerformanceCapture.stop() },
                ) { Text(stringResource(R.string.performance_stop)) }
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy && status == ReiAnixPerformanceCapture.Status.READY,
                    onClick = {
                        message = null
                        save.launch("ReiAnix-performance-" + System.currentTimeMillis() + ".json")
                    },
                ) { Text(stringResource(R.string.performance_export)) }
                message?.let { Text(stringResource(it)) }
                Text(stringResource(R.string.performance_privacy), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
