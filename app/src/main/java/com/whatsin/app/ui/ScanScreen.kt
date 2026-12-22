package com.whatsin.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.whatsin.app.network.ScanApi
import com.whatsin.app.network.ScanBarcodeResult
import com.whatsin.app.network.ScanOutcome
import java.util.concurrent.Executors
import kotlinx.coroutines.launch

private enum class ScanMode(val label: String) {
    BARCODE("Barcode"),
    OCR("Label OCR")
}

private sealed interface BarcodeLookupState {
    data object Idle : BarcodeLookupState
    data object Loading : BarcodeLookupState
    data class Found(val result: ScanBarcodeResult) : BarcodeLookupState
    data class NotFoundNeedsOcr(val message: String) : BarcodeLookupState
    data class Error(val message: String) : BarcodeLookupState
}

@Composable
fun ScanScreen(
    backendUrl: String,
    authToken: String?,
    onScanRecorded: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    if (!hasCameraPermission) {
        CameraPermissionPrompt(
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            modifier = modifier
        )
        return
    }

    var scanMode by remember { mutableStateOf(ScanMode.BARCODE) }
    var detectedBarcode by remember { mutableStateOf<String?>(null) }
    var lookupState by remember { mutableStateOf<BarcodeLookupState>(BarcodeLookupState.Idle) }
    var ocrText by remember { mutableStateOf("") }
    var ocrProductName by remember { mutableStateOf("") }
    var ocrLookupState by remember { mutableStateOf<BarcodeLookupState>(BarcodeLookupState.Idle) }
    var isProcessingOcr by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }

    // Automatically call FastAPI /scan/barcode when ML Kit detects a barcode
    LaunchedEffect(detectedBarcode) {
        val code = detectedBarcode ?: return@LaunchedEffect
        lookupState = BarcodeLookupState.Loading
        when (val outcome = ScanApi.scanBarcode(backendUrl, authToken, code)) {
            is ScanOutcome.Success -> {
                lookupState = BarcodeLookupState.Found(outcome.result)
                onScanRecorded()
            }
            is ScanOutcome.NeedsOcr -> lookupState = BarcodeLookupState.NotFoundNeedsOcr(outcome.message)
            is ScanOutcome.Failure -> lookupState = BarcodeLookupState.Error(outcome.message)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Scan Product",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ScanMode.entries.forEach { mode ->
                FilterChip(
                    selected = scanMode == mode,
                    onClick = {
                        scanMode = mode
                        scanError = null
                    },
                    label = { Text(mode.label) }
                )
            }
        }

        val showCameraPreview = when (scanMode) {
            ScanMode.BARCODE -> detectedBarcode == null
            ScanMode.OCR -> ocrLookupState !is BarcodeLookupState.Found
        }
        if (showCameraPreview) {
            CameraPreviewBox(
                scanMode = scanMode,
                isBarcodePaused = detectedBarcode != null,
                imageCapture = imageCapture,
                onBarcodeDetected = { value ->
                    if (detectedBarcode == null) {
                        detectedBarcode = value
                        scanError = null
                    }
                },
                onError = { msg -> scanError = msg }
            )
        }

        scanError?.let { msg -> ErrorBanner(msg) }

        when (scanMode) {
            ScanMode.BARCODE -> {
                BarcodeResultSection(
                    barcode = detectedBarcode,
                    lookupState = lookupState,
                    onScanAgain = {
                        detectedBarcode = null
                        lookupState = BarcodeLookupState.Idle
                    },
                    onRetry = {
                        val code = detectedBarcode ?: return@BarcodeResultSection
                        lookupState = BarcodeLookupState.Loading
                        scope.launch {
                            when (val outcome = ScanApi.scanBarcode(backendUrl, authToken, code)) {
                                is ScanOutcome.Success -> {
                                    lookupState = BarcodeLookupState.Found(outcome.result)
                                    onScanRecorded()
                                }
                                is ScanOutcome.NeedsOcr -> lookupState = BarcodeLookupState.NotFoundNeedsOcr(outcome.message)
                                is ScanOutcome.Failure -> lookupState = BarcodeLookupState.Error(outcome.message)
                            }
                        }
                    },
                    onSwitchToOcr = {
                        scanMode = ScanMode.OCR
                        scanError = null
                    }
                )
            }

            ScanMode.OCR -> {
                when (val state = ocrLookupState) {
                    is BarcodeLookupState.Found -> {
                        ProductResultCard(
                            result = state.result,
                            onScanAgain = {
                                ocrLookupState = BarcodeLookupState.Idle
                                ocrText = ""
                                ocrProductName = ""
                                scanError = null
                            }
                        )
                    }

                    else -> {
                        Button(
                            onClick = {
                                isProcessingOcr = true
                                scanError = null
                                ocrLookupState = BarcodeLookupState.Idle
                                captureAndRecognizeText(
                                    imageCapture = imageCapture,
                                    onResult = { text ->
                                        isProcessingOcr = false
                                        ocrText = text
                                        if (text.isBlank()) {
                                            scanError = "No text detected. Move closer in good light and try again."
                                        }
                                    },
                                    onError = { err ->
                                        isProcessingOcr = false
                                        scanError = err
                                    }
                                )
                            },
                            enabled = !isProcessingOcr && state !is BarcodeLookupState.Loading,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            if (isProcessingOcr) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Text("Reading Ingredients...")
                                }
                            } else {
                                Text("Capture Ingredients Photo", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        if (ocrText.isNotEmpty()) {
                            OutlinedTextField(
                                value = ocrProductName,
                                onValueChange = { ocrProductName = it },
                                label = { Text("Product Name (optional)") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = ocrText,
                                onValueChange = { ocrText = it },
                                label = { Text("Extracted Label Text (editable)") },
                                minLines = 4,
                                maxLines = 8,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    scanError = null
                                    ocrLookupState = BarcodeLookupState.Loading
                                    scope.launch {
                                        when (
                                            val outcome = ScanApi.scanOcr(
                                                rawBaseUrl = backendUrl,
                                                token = authToken,
                                                ocrText = ocrText,
                                                productName = ocrProductName
                                            )
                                        ) {
                                            is ScanOutcome.Success -> {
                                                ocrLookupState = BarcodeLookupState.Found(outcome.result)
                                                onScanRecorded()
                                            }
                                            is ScanOutcome.NeedsOcr -> {
                                                ocrLookupState = BarcodeLookupState.Idle
                                                scanError = outcome.message
                                            }
                                            is ScanOutcome.Failure -> {
                                                ocrLookupState = BarcodeLookupState.Idle
                                                scanError = outcome.message
                                            }
                                        }
                                    }
                                },
                                enabled = state !is BarcodeLookupState.Loading,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                if (state is BarcodeLookupState.Loading) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Text("Analyzing Ingredients...")
                                    }
                                } else {
                                    Text("Analyze & Get Verdict", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BarcodeResultSection(
    barcode: String?,
    lookupState: BarcodeLookupState,
    onScanAgain: () -> Unit,
    onRetry: () -> Unit,
    onSwitchToOcr: () -> Unit
) {
    if (barcode == null) {
        Text(
            text = "Point your camera at a product barcode. It will automatically fetch & analyze it.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }

    when (lookupState) {
        BarcodeLookupState.Idle, BarcodeLookupState.Loading -> {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Column {
                        Text("Barcode: $barcode", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Checking MongoDB Cache & Open Food Facts...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        is BarcodeLookupState.NotFoundNeedsOcr -> {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Not Found ($barcode)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        lookupState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onScanAgain, modifier = Modifier.weight(1f)) {
                            Text("Scan Again")
                        }
                        Button(onClick = onSwitchToOcr, modifier = Modifier.weight(1f)) {
                            Text("Use Label OCR")
                        }
                    }
                }
            }
        }

        is BarcodeLookupState.Error -> {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ErrorBanner(lookupState.message)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onScanAgain, modifier = Modifier.weight(1f)) {
                        Text("Scan Again")
                    }
                    Button(onClick = onRetry, modifier = Modifier.weight(1f)) {
                        Text("Retry")
                    }
                }
            }
        }

        is BarcodeLookupState.Found -> {
            ProductResultCard(
                result = lookupState.result,
                onScanAgain = onScanAgain
            )
        }
    }
}

@Composable
private fun ProductResultCard(
    result: ScanBarcodeResult,
    onScanAgain: () -> Unit
) {
    val product = result.product
    val eval = result.evaluation
    val (badgeBg, badgeText) = when (eval.verdict) {
        "Good" -> Color(0xFFE8F5E9) to Color(0xFF1B5E20)
        "Okay" -> Color(0xFFFFF3E0) to Color(0xFFE65100)
        else -> Color(0xFFFFEBEE) to Color(0xFFB71C1C)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Verdict + Source header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(color = badgeBg, shape = RoundedCornerShape(50)) {
                    Text(
                        text = "${eval.verdict} • ${eval.score}/100",
                        color = badgeText,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = when (result.source) {
                            "db_cache" -> "DB Cache"
                            "ocr_scan" -> "Label OCR"
                            else -> "Open Food Facts"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = product.productName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${product.brands} • ${product.barcode}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider()

            // Reasons
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Why this verdict",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                eval.reasons.forEach { reason ->
                    Text("• $reason", style = MaterialTheme.typography.bodySmall)
                }
            }

            // Nutrition per 100g
            val nut = product.nutrition
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Nutrition (per 100 g)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    NutrientBadge("Calories", nut.energyKcal?.let { "${it.toInt()} kcal" } ?: "-")
                    NutrientBadge("Sugar", nut.sugarsG?.let { "$it g" } ?: "-")
                    NutrientBadge("Salt", nut.saltG?.let { "$it g" } ?: "-")
                    NutrientBadge("Protein", nut.proteinsG?.let { "$it g" } ?: "-")
                }
            }

            // Allergens (when present)
            if (product.allergens.isNotEmpty()) {
                Surface(
                    color = Color(0xFFFFF3E0),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Allergens: ${product.allergens.joinToString(", ")}",
                        color = Color(0xFFE65100),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Watchlist additives
            if (product.watchlistFlags.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Flagged Ingredients",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFB71C1C)
                    )
                    product.watchlistFlags.forEach { flag ->
                        Surface(
                            color = Color(0xFFFFF8E1),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = flag.name,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = flag.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (product.readableIngredients.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Ingredients Explained (${product.readableIngredients.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    product.readableIngredients.forEachIndexed { index, item ->
                        val (tagBg, tagFg, tagLabel) = when (item.risk) {
                            "high" -> Triple(Color(0xFFFFEBEE), Color(0xFFB71C1C), "High Risk")
                            "moderate" -> Triple(Color(0xFFFFF3E0), Color(0xFFE65100), "Moderate")
                            "caution" -> Triple(Color(0xFFFFF8E1), Color(0xFF9A6700), "Watch")
                            "good" -> Triple(Color(0xFFE8F5E9), Color(0xFF1B5E20), "Good")
                            else -> Triple(
                                MaterialTheme.colorScheme.surfaceVariant,
                                MaterialTheme.colorScheme.onSurfaceVariant,
                                "Info"
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${index + 1}. ${item.name}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(color = tagBg, shape = RoundedCornerShape(50)) {
                                        Text(
                                            text = tagLabel,
                                            color = tagFg,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = item.explanation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else if (product.ingredientsText.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Ingredients",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = product.ingredientsText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = onScanAgain,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Scan Another Product")
            }
        }
    }
}

@Composable
private fun NutrientBadge(label: String, value: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        color = Color(0xFFFFEBEE),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            color = Color(0xFFB71C1C),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(12.dp)
        )
    }
}

@Composable
private fun CameraPermissionPrompt(
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Camera Access Needed",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "WhatsIn uses your camera to scan food barcodes and read ingredient labels on-device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onRequestPermission,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Allow Camera Permission")
                }
            }
        }
    }
}

@Composable
private fun CameraPreviewBox(
    scanMode: ScanMode,
    isBarcodePaused: Boolean,
    imageCapture: ImageCapture,
    onBarcodeDetected: (String) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember { PreviewView(context) }

    DisposableEffect(lifecycleOwner, scanMode, isBarcodePaused) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)

        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }

                cameraProvider.unbindAll()

                if (scanMode == ScanMode.BARCODE && !isBarcodePaused) {
                    val barcodeScanner = BarcodeScanning.getClient()
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { imageAnalysis ->
                            imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                processBarcodeFrame(
                                    imageProxy = imageProxy,
                                    scanner = barcodeScanner,
                                    onDetected = { code ->
                                        mainExecutor.execute { onBarcodeDetected(code) }
                                    }
                                )
                            }
                        }

                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis
                    )
                } else {
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageCapture
                    )
                }
            } catch (e: Exception) {
                onError("Camera error: ${e.localizedMessage ?: "unable to start camera"}")
            }
        }, mainExecutor)

        onDispose {
            try {
                cameraProviderFuture.get().unbindAll()
            } catch (_: Exception) {
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { cameraExecutor.shutdown() }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(260.dp)
            .clip(RoundedCornerShape(18.dp))
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@OptIn(ExperimentalGetImage::class)
private fun processBarcodeFrame(
    imageProxy: ImageProxy,
    scanner: com.google.mlkit.vision.barcode.BarcodeScanner,
    onDetected: (String) -> Unit
) {
    val mediaImage = imageProxy.image
    if (mediaImage == null) {
        imageProxy.close()
        return
    }
    val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
    scanner.process(image)
        .addOnSuccessListener { barcodes ->
            val value = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
            if (value != null) {
                onDetected(value)
            }
        }
        .addOnCompleteListener {
            imageProxy.close()
        }
}

@OptIn(ExperimentalGetImage::class)
private fun captureAndRecognizeText(
    imageCapture: ImageCapture,
    onResult: (String) -> Unit,
    onError: (String) -> Unit
) {
    val executor = Executors.newSingleThreadExecutor()
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    imageCapture.takePicture(
        executor,
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(imageProxy: ImageProxy) {
                val mediaImage = imageProxy.image
                if (mediaImage == null) {
                    imageProxy.close()
                    executor.shutdown()
                    onError("Could not read captured image.")
                    return
                }
                val inputImage = InputImage.fromMediaImage(
                    mediaImage,
                    imageProxy.imageInfo.rotationDegrees
                )
                recognizer.process(inputImage)
                    .addOnSuccessListener { visionText ->
                        onResult(visionText.text.trim())
                    }
                    .addOnFailureListener { e ->
                        onError("OCR failed: ${e.localizedMessage ?: "unknown error"}")
                    }
                    .addOnCompleteListener {
                        imageProxy.close()
                        executor.shutdown()
                    }
            }

            override fun onError(exception: ImageCaptureException) {
                executor.shutdown()
                onError("Capture failed: ${exception.localizedMessage ?: "camera error"}")
            }
        }
    )
}
