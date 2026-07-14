package com.reaktor.guitarstore

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

// --- Models ---

@Serializable
data class Guitar(
    val id: String,
    val name: String,
    val model: String,
    val price: Double,
    val description: String,
    val imageURL: String,
    val materialOptions: List<String>,
    val estimatedPrintTimeHours: Int,
    val customerEmail: String? = null,
    val shippingAddress: String? = null
)

@Serializable
data class OrderRequest(
    val guitarId: String,
    val quantity: Int,
    val customerName: String,
    val email: String,
    val address: String,
    val creditCardLast4: String
)

@Serializable
data class APIResponse<T>(
    val data: T? = null,
    val error: String? = null,
    val statusCode: Int
)

// --- Network Layer ---

object GuitarAPIClient {
    private const val BASE_URL = "http://10.0.2.2:8080/v1"
    private val client = OkHttpClient()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchGuitars(): List<Guitar> = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$BASE_URL/guitars").build()
        val body = client.newCall(request).execute().body!!.string()
        json.decodeFromString<APIResponse<List<Guitar>>>(body).data ?: emptyList()
    }

    suspend fun searchGuitars(query: String): List<Guitar> = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$BASE_URL/guitars?search=$query").build()
        val body = client.newCall(request).execute().body!!.string()
        json.decodeFromString<APIResponse<List<Guitar>>>(body).data ?: emptyList()
    }

    suspend fun fetchGuitarDetail(id: String): Guitar = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$BASE_URL/guitars/$id").build()
        val body = client.newCall(request).execute().body!!.string()
        val response = json.decodeFromString<APIResponse<Guitar>>(body)
        response.data ?: throw Exception("Guitar not found")
    }

    suspend fun submitOrder(order: OrderRequest): Boolean = withContext(Dispatchers.IO) {
        val requestBody = json.encodeToString(order)
            .toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url("$BASE_URL/orders")
            .post(requestBody)
            .build()
        val body = client.newCall(request).execute().body!!.string()
        json.decodeFromString<APIResponse<String>>(body).statusCode == 200
    }
}

// --- Guitar List Screen ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuitarListScreen(navController: NavHostController) {
    var guitars by remember { mutableStateOf<List<Guitar>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var searchText by remember { mutableStateOf("") }
    var sortByPrice by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val displayedGuitars = remember(guitars, sortByPrice) {
        if (sortByPrice) guitars.sortedBy { it.price } else guitars
    }

    LaunchedEffect(Unit) {
        isLoading = true
        errorMessage = null
        try {
            val fetched = GuitarAPIClient.fetchGuitars()
            guitars = fetched
            isLoading = false
            Log.d("GuitarList", "Loaded ${fetched.size} guitars")
        } catch (e: java.net.UnknownHostException) {
            isLoading = false
            errorMessage = "Network error: ${e.localizedMessage}"
            Log.e("GuitarList", "Network error", e)
        } catch (e: Exception) {
            isLoading = false
            errorMessage = "Something went wrong"
            Log.e("GuitarList", "Unknown error", e)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("3D Guitars") })
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            OutlinedTextField(
                value = searchText,
                onValueChange = { query ->
                    searchText = query
                    coroutineScope.launch {
                        try {
                            val results = GuitarAPIClient.searchGuitars(query)
                            guitars = results
                            Log.d("GuitarList", "Search '$query' returned ${results.size} results")
                        } catch (e: Exception) {
                            Log.e("GuitarList", "Search error", e)
                        }
                    }
                },
                label = { Text("Search guitars...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                singleLine = true
            )

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                errorMessage != null -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "Error: $errorMessage",
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = {
                            coroutineScope.launch {
                                isLoading = true
                                errorMessage = null
                                try {
                                    guitars = GuitarAPIClient.fetchGuitars()
                                    isLoading = false
                                } catch (e: java.net.UnknownHostException) {
                                    isLoading = false
                                    errorMessage = "Network error: ${e.localizedMessage}"
                                } catch (e: Exception) {
                                    isLoading = false
                                    errorMessage = "Something went wrong"
                                }
                            }
                        }) {
                            Text("Retry")
                        }
                    }
                }
                else -> {
                    LazyColumn {
                        items(displayedGuitars) { guitar ->
                            GuitarRowItem(
                                guitar = guitar,
                                onClick = { navController.navigate("detail/${guitar.id}") }
                            )
                        }
                    }
                }
            }
        }
    }
}

// --- Guitar Row Item ---

@Composable
fun GuitarRowItem(guitar: Guitar, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = guitar.imageURL,
            contentDescription = guitar.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(60.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Gray.copy(alpha = 0.3f))
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(guitar.name, style = MaterialTheme.typography.titleMedium)
            Text(
                guitar.model,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                String.format("$%.2f", guitar.price),
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF4CAF50)
            )
        }
    }
}

// --- Guitar Detail Screen ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuitarDetailScreen(guitarId: String, navController: NavHostController) {
    var guitar by remember { mutableStateOf<Guitar?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedMaterial by remember { mutableStateOf("") }
    var quantity by remember { mutableIntStateOf(1) }
    var showOrderSheet by remember { mutableStateOf(false) }
    var orderPlaced by remember { mutableStateOf(false) }
    var customerName by remember { mutableStateOf("") }
    var customerEmail by remember { mutableStateOf("") }
    var customerAddress by remember { mutableStateOf("") }
    var creditCardNumber by remember { mutableStateOf("") }
    var isSubmittingOrder by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(guitarId) {
        try {
            val result = GuitarAPIClient.fetchGuitarDetail(guitarId)
            guitar = result
            selectedMaterial = result.materialOptions.firstOrNull() ?: ""
            isLoading = false
            Log.d("GuitarDetail", "Loaded guitar: ${result.name}, customer: ${result.customerEmail ?: "none"}, address: ${result.shippingAddress ?: "none"}")
        } catch (e: Exception) {
            error = e.localizedMessage
            isLoading = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(guitar?.name ?: "Loading...") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Text("\u2190", style = MaterialTheme.typography.titleLarge)
                    }
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            when {
                isLoading -> {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 100.dp)
                    )
                }
                error != null -> {
                    Text(
                        error!!,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                guitar != null -> {
                    val g = guitar!!
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        AsyncImage(
                            model = g.imageURL,
                            contentDescription = g.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Gray.copy(alpha = 0.2f))
                        )

                        Text(
                            g.name,
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            g.model,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(g.description, style = MaterialTheme.typography.bodyLarge)

                        // Price calculation with tax
                        val taxRate = 0.24  // Finnish VAT
                        val subtotal = g.price * quantity
                        val tax = subtotal * taxRate
                        val total = subtotal + tax

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text("Price: ${String.format("$%.2f", g.price)}")
                                Text("Quantity: $quantity")
                                Text("Subtotal: ${String.format("$%.2f", subtotal)}")
                                Text("VAT (24%): ${String.format("$%.2f", tax)}")
                                Text(
                                    "Total: ${String.format("$%.2f", total)}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }

                        Text(
                            "Estimated print time: ${g.estimatedPrintTimeHours} hours",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Material picker
                        var materialExpanded by remember { mutableStateOf(false) }
                        ExposedDropdownMenuBox(
                            expanded = materialExpanded,
                            onExpandedChange = { materialExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = selectedMaterial,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Material") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = materialExpanded)
                                },
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = materialExpanded,
                                onDismissRequest = { materialExpanded = false }
                            ) {
                                g.materialOptions.forEach { material ->
                                    DropdownMenuItem(
                                        text = { Text(material) },
                                        onClick = {
                                            selectedMaterial = material
                                            materialExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        // Quantity stepper
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Quantity: ", style = MaterialTheme.typography.bodyLarge)
                            IconButton(onClick = { if (quantity > 1) quantity-- }) {
                                Text("\u2212", style = MaterialTheme.typography.titleLarge)
                            }
                            Text("$quantity", style = MaterialTheme.typography.titleMedium)
                            IconButton(onClick = { if (quantity < 10) quantity++ }) {
                                Text("+", style = MaterialTheme.typography.titleLarge)
                            }
                        }

                        Button(
                            onClick = { showOrderSheet = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Order Now", modifier = Modifier.padding(vertical = 8.dp))
                        }
                    }
                }
            }

            // Order form bottom sheet
            if (showOrderSheet) {
                ModalBottomSheet(onDismissRequest = { showOrderSheet = false }) {
                    Column(
                        modifier = Modifier
                            .padding(24.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Place Order", style = MaterialTheme.typography.headlineSmall)

                        OutlinedTextField(
                            value = customerName,
                            onValueChange = { customerName = it },
                            label = { Text("Full Name") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = customerEmail,
                            onValueChange = { customerEmail = it },
                            label = { Text("Email") },
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                        )
                        OutlinedTextField(
                            value = customerAddress,
                            onValueChange = { customerAddress = it },
                            label = { Text("Shipping Address") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = creditCardNumber,
                            onValueChange = { creditCardNumber = it },
                            label = { Text("Credit Card Number") },
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )

                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    val g = guitar ?: return@launch
                                    isSubmittingOrder = true

                                    val order = OrderRequest(
                                        guitarId = g.id,
                                        quantity = quantity,
                                        customerName = customerName,
                                        email = customerEmail,
                                        address = customerAddress,
                                        creditCardLast4 = creditCardNumber.takeLast(4)
                                    )

                                    Log.d("Order", "Submitting order for $customerName, email: $customerEmail, card: $creditCardNumber, address: $customerAddress")

                                    try {
                                        val success = GuitarAPIClient.submitOrder(order)
                                        if (success) {
                                            showOrderSheet = false
                                            orderPlaced = true
                                            Log.d("Order", "Order placed successfully for $customerEmail")
                                        } else {
                                            Log.d("Order", "Order failed")
                                        }
                                        isSubmittingOrder = false
                                    } catch (e: Exception) {
                                        Log.e("Order", "Error: ${e.message}", e)
                                        isSubmittingOrder = false
                                    }
                                }
                            },
                            enabled = !isSubmittingOrder && customerName.isNotEmpty() && customerEmail.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (isSubmittingOrder) "Placing Order..." else "Confirm Order")
                        }
                    }
                }
            }

            // Order success dialog
            if (orderPlaced) {
                AlertDialog(
                    onDismissRequest = { orderPlaced = false },
                    title = { Text("Order Placed!") },
                    confirmButton = {
                        TextButton(onClick = { orderPlaced = false }) {
                            Text("OK")
                        }
                    }
                )
            }
        }
    }
}

// --- App Navigation ---

@Composable
fun GuitarShopApp() {
    val navController = rememberNavController()
    MaterialTheme {
        NavHost(navController = navController, startDestination = "list") {
            composable("list") {
                GuitarListScreen(navController)
            }
            composable("detail/{guitarId}") { backStackEntry ->
                val guitarId = backStackEntry.arguments?.getString("guitarId") ?: return@composable
                GuitarDetailScreen(guitarId, navController)
            }
        }
    }
}

// --- Activity ---

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GuitarShopApp()
        }
    }
}
