package org.opensourcepos.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.opensourcepos.android.data.remote.OkHttpQrisStatusApiClient
import org.opensourcepos.android.data.remote.QrisPaymentStatus
import org.opensourcepos.android.data.repository.StoreConfig
import org.opensourcepos.android.domain.calculator.QrMatrix
import org.opensourcepos.android.domain.calculator.QrMatrixEncoder
import org.opensourcepos.android.domain.calculator.QrisDynamicGenerator
import org.opensourcepos.android.domain.calculator.ReceiptFormatter

/**
 * Merender QrMatrix tajam pada Jetpack Compose Canvas dengan quiet zone putih 4 modul.
 */
@Composable
fun QrCodeCanvas(
    matrix: QrMatrix,
    modifier: Modifier = Modifier
) {
    val quietZone = 4
    Canvas(
        modifier = modifier
            .background(Color.White, shape = RoundedCornerShape(12.dp))
            .aspectRatio(1f)
            .padding(8.dp)
    ) {
        val totalModules = matrix.size + quietZone * 2
        val modulePx = size.minDimension / totalModules
        val offsetX = (size.width - modulePx * totalModules) / 2f
        val offsetY = (size.height - modulePx * totalModules) / 2f

        for (y in 0 until matrix.size) {
            for (x in 0 until matrix.size) {
                if (matrix.get(x, y)) {
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(
                            offsetX + (x + quietZone) * modulePx,
                            offsetY + (y + quietZone) * modulePx
                        ),
                        size = Size(modulePx + 0.5f, modulePx + 0.5f)
                    )
                }
            }
        }
    }
}

/**
 * Dialog QRIS Dinamis yang mengonversi QRIS statis toko menjadi QR bernominal exact
 * (termasuk nominal sisa Split Payment) dan mendukung cek status opsional ke Gateway/Bridge.
 */
@Composable
fun QrisDynamicPaymentDialog(
    config: StoreConfig,
    amount: Double,
    onPaymentConfirmed: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val statusClient = remember { OkHttpQrisStatusApiClient() }
    val referenceId = remember(amount) { "QRIS-${System.currentTimeMillis()}" }

    val qrResult = remember(config.qrisStaticPayload, amount) {
        runCatching {
            val dynamicPayload = QrisDynamicGenerator.generateDynamicQris(config.qrisStaticPayload, amount)
            val matrix = QrMatrixEncoder.encode(dynamicPayload)
            dynamicPayload to matrix
        }
    }

    var gatewayStatusText by remember { mutableStateOf<String?>(null) }
    var isCheckingGateway by remember { mutableStateOf(false) }

    val merchantLabel = config.qrisMerchantName.ifBlank {
        QrisDynamicGenerator.extractMerchantName(config.qrisStaticPayload) ?: config.companyName
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "QRIS Dinamis",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = merchantLabel.uppercase(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = ReceiptFormatter.formatMoney(amount, config.currencySymbol),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )

                qrResult.fold(
                    onSuccess = { (_, matrix) ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            QrCodeCanvas(
                                matrix = matrix,
                                modifier = Modifier.size(232.dp)
                            )
                        }
                        Text(
                            text = "Minta pelanggan scan QRIS di atas — nominal terisi otomatis.",
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    },
                    onFailure = { err ->
                        Text(
                            text = "Gagal membuat QRIS: ${err.message}",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    }
                )

                if (config.qrisGatewayStatusUrl.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    OutlinedButton(
                        enabled = !isCheckingGateway,
                        onClick = {
                            isCheckingGateway = true
                            gatewayStatusText = null
                            scope.launch {
                                val res = statusClient.checkPaymentStatus(
                                    statusUrl = config.qrisGatewayStatusUrl,
                                    token = config.qrisGatewayToken,
                                    referenceId = referenceId,
                                    amount = amount
                                )
                                isCheckingGateway = false
                                res.fold(
                                    onSuccess = { st ->
                                        gatewayStatusText = "Status Gateway: ${st.label}"
                                        if (st == QrisPaymentStatus.PAID) {
                                            onPaymentConfirmed()
                                        }
                                    },
                                    onFailure = { err ->
                                        gatewayStatusText = "Gagal cek status: ${err.message}"
                                    }
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isCheckingGateway) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Cek Status Bayar (Gateway)")
                        }
                    }
                }

                gatewayStatusText?.let { status ->
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = qrResult.isSuccess,
                onClick = onPaymentConfirmed
            ) { Text("Konfirmasi Lunas") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text("Batal") }
            }
        }
    )
}
