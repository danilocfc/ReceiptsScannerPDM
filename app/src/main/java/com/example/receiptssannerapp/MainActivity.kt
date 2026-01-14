package com.example.receiptssannerapp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.google.gson.annotations.SerializedName
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import android.graphics.Rect
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix

import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

data class ReceiptItem(
    val name: String,
    val price: Double,
    val isFee: Boolean = false
)

data class ReceiptData(
    val items: List<ReceiptItem>,
    val total: Double,
    val date: Long = System.currentTimeMillis(),
    val storeName: String = "Sem descrição"
)

class ReceiptStorage(private val context: Context) {
    private val prefs = context.getSharedPreferences("receipts_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun saveReceipt(receipt: ReceiptData) {
        val receipts = getAllReceipts().toMutableList()
        receipts.add(0, receipt)
        val json = gson.toJson(receipts)
        prefs.edit().putString("receipts_list", json).apply()
    }

    fun getAllReceipts(): List<ReceiptData> {
        val json = prefs.getString("receipts_list", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<ReceiptData>>() {}.type
            gson.fromJson<List<ReceiptData>>(json, type) ?: emptyList()
        } catch (e: Exception) {
            e.printStackTrace()

            clearAll()
            emptyList()
        }
    }

    fun deleteReceipt(receipt: ReceiptData) {
        val receipts = getAllReceipts().toMutableList()
        receipts.removeAll { it.date == receipt.date }
        val json = gson.toJson(receipts)
        prefs.edit().putString("receipts_list", json).apply()
    }

    fun clearAll() {
        prefs.edit().remove("receipts_list").apply()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                ReceiptScannerApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptScannerApp() {
    val context = LocalContext.current
    val storage = remember { ReceiptStorage(context) }

    var currentScreen by remember { mutableStateOf("scanner") }
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var receiptData by remember { mutableStateOf<ReceiptData?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var savedReceipts by remember { mutableStateOf(storage.getAllReceipts()) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var storeNameInput by remember { mutableStateOf("") }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPermission = isGranted
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && imageUri != null) {
            isProcessing = true
            processImage(context, imageUri!!) { result ->
                receiptData = result
                isProcessing = false
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            imageUri = it
            isProcessing = true
            processImage(context, it) { result ->
                receiptData = result
                isProcessing = false
            }
        }
    }

    // Dialogo para salvar recibo
    if (showSaveDialog && receiptData != null) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Salvar Recibo") },
            text = {
                Column {
                    Text("Descrição (opcional):")
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = storeNameInput,
                        onValueChange = { storeNameInput = it },
                        placeholder = { Text("Ex: Supermercado xyz") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updatedReceipt = receiptData!!.copy(
                            storeName = storeNameInput.ifEmpty { "Descrição identificada" }
                        )
                        storage.saveReceipt(updatedReceipt)
                        savedReceipts = storage.getAllReceipts()
                        showSaveDialog = false
                        storeNameInput = ""


                    }
                ) {
                    Text("Salvar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (currentScreen == "scanner") "Leitor de Recibos" else "Histórico") },
                actions = {
                    IconButton(onClick = {
                        currentScreen = if (currentScreen == "scanner") "history" else "scanner"
                    }) {
                        Icon(
                            if (currentScreen == "scanner") Icons.Default.Inventory else Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (currentScreen == "scanner") "Ver histórico" else "Scanner"
                        )
                    }
                }
            )
        }
    ) { padding ->
        if (currentScreen == "scanner") {
            ScannerScreen(
                modifier = Modifier.padding(padding),
                imageUri = imageUri,
                receiptData = receiptData,
                isProcessing = isProcessing,
                hasCameraPermission = hasCameraPermission,
                onTakePhoto = {
                    if (hasCameraPermission) {
                        val uri = createImageUri(context)
                        imageUri = uri
                        cameraLauncher.launch(uri)
                    } else {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                onSelectFromGallery = { galleryLauncher.launch("image/*") },
                onSaveReceipt = { showSaveDialog = true }
            )
        } else {
            HistoryScreen(
                modifier = Modifier.padding(padding),
                receipts = savedReceipts,
                onDeleteReceipt = { receipt ->
                    storage.deleteReceipt(receipt)
                    savedReceipts = storage.getAllReceipts()
                },
                onClearAll = {
                    storage.clearAll()
                    savedReceipts = storage.getAllReceipts()
                }
            )
        }
    }
}

@Composable
fun ScannerScreen(
    modifier: Modifier = Modifier,
    imageUri: Uri?,
    receiptData: ReceiptData?,
    isProcessing: Boolean,
    hasCameraPermission: Boolean,
    onTakePhoto: () -> Unit,
    onSelectFromGallery: () -> Unit,
    onSaveReceipt: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Button(onClick = onTakePhoto) {
                Icon(Icons.Default.CameraAlt, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Tirar Foto")
            }

            Button(onClick = onSelectFromGallery) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Galeria")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        imageUri?.let { uri ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
            ) {
                AsyncImage(
                    model = uri,
                    contentDescription = "Recibo capturado",
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        if (isProcessing) {
            CircularProgressIndicator()
            Text("Processando recibo...")
        }

        receiptData?.let { data ->
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Itens comprados:",
                            style = MaterialTheme.typography.titleLarge
                        )
                        IconButton(onClick = onSaveReceipt) {
                            Icon(
                                Icons.Default.SaveAlt,
                                contentDescription = "Salvar",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        items(data.items) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (item.isFee) {
                                        Icon(
                                            Icons.Default.AttachMoney,
                                            contentDescription = "Fee",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    Text(
                                        item.name,
                                        style = if (item.isFee)
                                            MaterialTheme.typography.bodyMedium.copy(
                                                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                                            )
                                        else
                                            MaterialTheme.typography.bodyMedium
                                    )
                                }
                                Text(
                                    "$%.2f".format(item.price),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }

                    Divider(modifier = Modifier.padding(vertical = 8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "TOTAL",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            "$%.2f".format(data.total),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryScreen(
    modifier: Modifier = Modifier,
    receipts: List<ReceiptData>,
    onDeleteReceipt: (ReceiptData) -> Unit,
    onClearAll: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    var showClearDialog by remember { mutableStateOf(false) }
    var expandedReceipt by remember { mutableStateOf<Long?>(null) }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Limpar histórico") },
            text = { Text("Deseja realmente excluir todos os recibos salvos?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearAll()
                        showClearDialog = false
                    }
                ) {
                    Text("Excluir tudo")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        if (receipts.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.Receipt,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Nenhum recibo salvo",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Total de recibos: ${receipts.size}",
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(onClick = { showClearDialog = true }) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Limpar")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn {
                items(receipts) { receipt ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable {
                                expandedReceipt = if (expandedReceipt == receipt.date) {
                                    null
                                } else {
                                    receipt.date
                                }
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        receipt.storeName,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        dateFormat.format(Date(receipt.date)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                    Text(
                                        "$%.2f".format(receipt.total),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                Row {
                                    Icon(
                                        if (expandedReceipt == receipt.date)
                                            Icons.Default.ExpandLess
                                        else
                                            Icons.Default.ExpandMore,
                                        contentDescription = "Expandir"
                                    )
                                    IconButton(onClick = { onDeleteReceipt(receipt) }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Excluir",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }

                            if (expandedReceipt == receipt.date) {
                                Divider(modifier = Modifier.padding(vertical = 8.dp))
                                Text(
                                    "Itens (${receipt.items.size}):",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                receipt.items.forEach { item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (item.isFee) {
                                                Icon(
                                                    Icons.Default.AttachMoney,
                                                    contentDescription = "Fee",
                                                    modifier = Modifier.size(12.dp),
                                                    tint = MaterialTheme.colorScheme.secondary
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                            }
                                            Text(
                                                item.name,
                                                style = if (item.isFee)
                                                    MaterialTheme.typography.bodySmall.copy(
                                                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                                                    )
                                                else
                                                    MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        Text(
                                            "$%.2f".format(item.price),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun createImageUri(context: Context): Uri {
    val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
    val imageFileName = "RECEIPT_$timeStamp.jpg"
    val image = File(context.filesDir, imageFileName)
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        image
    )
}

fun processImage(
    context: Context,
    uri: Uri,
    onResult: (ReceiptData) -> Unit
) {
    try {
        // Pré-processar imagem para melhor OCR
        val processedBitmap = preprocessImage(context, uri)
        val image = InputImage.fromBitmap(processedBitmap, 0)

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                // Usar leitura tabular com coordenadas
                val receiptData = parseReceiptTabular(visionText)
                onResult(receiptData)
            }
            .addOnFailureListener { e ->
                e.printStackTrace()
                onResult(ReceiptData(emptyList(), 0.0))
            }
    } catch (e: Exception) {
        e.printStackTrace()
        onResult(ReceiptData(emptyList(), 0.0))
    }
}

// Pré-processamento de imagem para melhor OCR
fun preprocessImage(context: Context, uri: Uri): Bitmap {
    val inputStream = context.contentResolver.openInputStream(uri)
    var bitmap = BitmapFactory.decodeStream(inputStream)
    inputStream?.close()

    // Corrigir rotação baseada em EXIF
    bitmap = rotateImageIfRequired(context, bitmap, uri)

    // Redimensionar se muito grande (otimização)
    val maxDimension = 2048
    if (bitmap.width > maxDimension || bitmap.height > maxDimension) {
        val scale = maxDimension.toFloat() / maxOf(bitmap.width, bitmap.height)
        val newWidth = (bitmap.width * scale).toInt()
        val newHeight = (bitmap.height * scale).toInt()
        bitmap = Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }

    // Aumentar contraste e nitidez para melhor leitura
    bitmap = enhanceImageForOCR(bitmap)

    return bitmap
}

fun rotateImageIfRequired(context: Context, bitmap: Bitmap, uri: Uri): Bitmap {
    val inputStream = context.contentResolver.openInputStream(uri) ?: return bitmap

    return try {
        val exif = ExifInterface(inputStream)
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )

        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> rotateImage(bitmap, 90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> rotateImage(bitmap, 180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> rotateImage(bitmap, 270f)
            else -> bitmap
        }
    } catch (e: Exception) {
        bitmap
    } finally {
        inputStream.close()
    }
}

fun rotateImage(bitmap: Bitmap, degrees: Float): Bitmap {
    val matrix = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

fun enhanceImageForOCR(bitmap: Bitmap): Bitmap {
    val width = bitmap.width
    val height = bitmap.height
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

    // Aumentar contraste
    val contrastFactor = 1.5f
    val midpoint = 128

    for (i in pixels.indices) {
        val pixel = pixels[i]
        val r = android.graphics.Color.red(pixel)
        val g = android.graphics.Color.green(pixel)
        val b = android.graphics.Color.blue(pixel)

        // Converter para escala de cinza
        val gray = (0.299 * r + 0.587 * g + 0.114 * b).toInt()

        // Aplicar contraste
        var newGray = ((gray - midpoint) * contrastFactor + midpoint).toInt()
        newGray = newGray.coerceIn(0, 255)

        pixels[i] = android.graphics.Color.rgb(newGray, newGray, newGray)
    }

    val enhancedBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    enhancedBitmap.setPixels(pixels, 0, width, 0, 0, width, height)

    return enhancedBitmap
}

data class TextElement(
    val text: String,
    val boundingBox: android.graphics.Rect,
    val centerX: Float,
    val centerY: Float
)

fun parseReceiptTabular(visionText: com.google.mlkit.vision.text.Text): ReceiptData {
    val items = mutableListOf<ReceiptItem>()
    var total = 0.0
    var storeName = "Store not identified"
    var totalLineY: Float? = null

    // Coletar todos os elementos de texto com suas coordenadas
    val textElements = mutableListOf<TextElement>()

    for (block in visionText.textBlocks) {
        for (line in block.lines) {
            for (element in line.elements) {
                val box = element.boundingBox
                if (box != null) {
                    textElements.add(
                        TextElement(
                            text = element.text,
                            boundingBox = box,
                            centerX = box.exactCenterX(),
                            centerY = box.exactCenterY()
                        )
                    )
                }
            }
        }
    }

    // Detectar nome da loja (geralmente no topo, com fonte maior)
    val maxY = textElements.maxOfOrNull { e -> e.centerY } ?: 0f
    val topElements = textElements.filter { it.centerY < (maxY * 0.2f) }
    if (topElements.isNotEmpty()) {
        val possibleStoreName = topElements.sortedBy { it.centerY }
            .take(3)
            .joinToString(" ") { it.text }
            .trim()

        if (possibleStoreName.isNotEmpty() && possibleStoreName.length > 2) {
            storeName = possibleStoreName.take(50) // Limitar tamanho
        }
    }

    // Agrupar elementos por linha (mesmo Y)
    val lineGroups = textElements.groupBy {
        (it.centerY / 15).toInt() // Tolerância menor para melhor precisão
    }.values.map { group ->
        group.sortedBy { it.centerX }
    }.sortedBy { line ->
        line.firstOrNull()?.centerY ?: 0f // Ordenar linhas de cima para baixo
    }

    // Padrões regex otimizados para recibos americanos
    val pricePattern = Regex("""^\$?\d+\.\d{2}$""") // $12.99 ou 12.99
    val totalKeywords = Regex("""(?i)\b(total|grand\s*total|amount\s*due|balance\s*due)\b""")
    val subtotalKeywords = Regex("""(?i)\b(subtotal|sub-total|sub\s*total)\b""")

    // Keywords que indicam NÃO ser um item (em inglês)
    val excludeKeywords = listOf(
        "receipt", "thank", "thanks", "you", "store", "address", "phone", "tel", "street",
        "cash", "change", "card", "credit", "debit", "visa", "mastercard", "amex",
        "approval", "auth", "code", "transaction", "merchant", "terminal",
        "cashier", "clerk", "date", "time", "www", ".com", "http"
    )

    // Keywords que indicam tarifas/taxas (serão incluídas, mas marcadas como fee)
    val feeKeywords = listOf(
        "tax", "gst", "hst", "pst", "vat", "sales tax", "service", "tip", "gratuity",
        "fee", "charge", "surcharge", "delivery", "shipping", "handling"
    )

    // PRIMEIRA PASSAGEM: Encontrar a linha do TOTAL (priorizar TOTAL sobre SUBTOTAL)
    var subtotal = 0.0
    var subtotalLineY: Float? = null

    for (line in lineGroups) {
        val lineText = line.joinToString(" ") { it.text }

        // Procurar por TOTAL primeiro (não SUBTOTAL)
        if (totalKeywords.containsMatchIn(lineText) && !subtotalKeywords.containsMatchIn(lineText)) {
            val prices = line.filter { pricePattern.matches(it.text.replace("$", "")) }
            if (prices.isNotEmpty()) {
                val price = prices.last().text.replace("$", "").toDoubleOrNull() ?: 0.0
                if (price > 0) {
                    total = price
                    totalLineY = line.firstOrNull()?.centerY
                    break // Encontrou o total, parar de procurar
                }
            }
        }
    }

    // Se não encontrou TOTAL, procurar SUBTOTAL
    if (total == 0.0) {
        for (line in lineGroups) {
            val lineText = line.joinToString(" ") { it.text }

            if (subtotalKeywords.containsMatchIn(lineText)) {
                val prices = line.filter { pricePattern.matches(it.text.replace("$", "")) }
                if (prices.isNotEmpty()) {
                    val price = prices.last().text.replace("$", "").toDoubleOrNull() ?: 0.0
                    if (price > subtotal) {
                        subtotal = price
                        subtotalLineY = line.firstOrNull()?.centerY
                    }
                }
            }
        }

        // Se encontrou subtotal, usar como referência para parar
        if (subtotal > 0) {
            totalLineY = subtotalLineY
        }
    }

    // SEGUNDA PASSAGEM: Processar apenas linhas ANTES do total
    for (line in lineGroups) {
        val lineText = line.joinToString(" ") { it.text }
        val lowerLineText = lineText.lowercase()
        val lineY = line.firstOrNull()?.centerY ?: 0f

        // PARAR de processar se passou da linha do total
        if (totalLineY != null && lineY >= totalLineY) {
            break
        }

        // Pular linhas de total/subtotal
        if (totalKeywords.containsMatchIn(lineText) || subtotalKeywords.containsMatchIn(lineText)) {
            continue
        }

        // Verificar se é uma tarifa/taxa
        val isFee = feeKeywords.any { lowerLineText.contains(it) }

        // Se não é tarifa, pular linhas que contêm keywords de exclusão
        if (!isFee && excludeKeywords.any { lowerLineText.contains(it) }) {
            continue
        }

        // Identificar linhas de itens ou tarifas
        val priceElements = line.filter {
            pricePattern.matches(it.text.replace("$", ""))
        }

        if (priceElements.isNotEmpty()) {
            // Pegar o elemento mais à direita como preço final
            val priceElement = priceElements.maxByOrNull { it.centerX }

            if (priceElement != null) {
                val priceText = priceElement.text.replace("$", "")
                val price = priceText.toDoubleOrNull() ?: 0.0

                // Filtrar preços muito baixos ou muito altos (provavelmente erros)
                if (price < 0.01 || price > 9999.99) {
                    continue
                }

                // Nome do item: elementos à esquerda do preço
                val nameElements = line.filter {
                    it.centerX < priceElement.centerX - 20 && // Margem de segurança
                            !pricePattern.matches(it.text.replace("$", "")) &&
                            !it.text.matches(Regex("""^[@\*\-#%]+$""")) // Ignorar apenas símbolos
                }

                val itemName = nameElements.joinToString(" ") { it.text }.trim()

                // Validação do nome
                if (isFee) {
                    // Para tarifas, aceitar mesmo nomes curtos
                    if (itemName.isNotEmpty() && itemName.length <= 100) {
                        items.add(ReceiptItem(itemName, price, isFee = true))
                    }
                } else {
                    // Validação rigorosa para itens normais
                    if (itemName.isNotEmpty() &&
                        itemName.length >= 2 &&
                        itemName.length <= 100 &&
                        !itemName.matches(Regex("""^\d+$""")) && // Não apenas números
                        !excludeKeywords.any { itemName.lowercase().contains(it) }) {

                        items.add(ReceiptItem(itemName, price, isFee = false))
                    }
                }
            }
        }
    }

    // Se não encontrou total, calcular pela soma como último recurso
    val itemsSum = items.sumOf { it.price }
    if (total == 0.0) {
        // Apenas se NÃO encontrou nenhum total no recibo
        total = itemsSum
    }

    // Remover duplicatas mantendo o primeiro
    val uniqueItems = items.distinctBy { "${it.name}_${it.price}_${it.isFee}" }

    return ReceiptData(uniqueItems, total, storeName = storeName)
}