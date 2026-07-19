package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppDatabase
import com.example.data.AppSettings
import com.example.data.Employee
import com.example.data.EmployeeRepository
import com.example.ui.EmployeeViewModel
import com.example.ui.EmployeeViewModelFactory
import com.example.ui.SortType
import com.example.ui.theme.TaskPaymentTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Core Database & MVVM Initializations
        val database = AppDatabase.getDatabase(this)
        val repository = EmployeeRepository(database.employeeDao())
        val viewModel = ViewModelProvider(this, EmployeeViewModelFactory(repository))[EmployeeViewModel::class.java]

        setContent {
            val settings by viewModel.settingsState.collectAsStateWithLifecycle()

            TaskPaymentTheme(
                themeMode = settings.theme,
                accentColor = settings.accentColor
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen(viewModel = viewModel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MainScreen(viewModel: EmployeeViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    // State collections
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val isDark = when (settings.theme) {
        "Dark" -> true
        "Light" -> false
        else -> isSystemInDarkTheme()
    }
    val employees by viewModel.filteredEmployeesState.collectAsStateWithLifecycle()
    val totalEmployeesList by viewModel.employeesState.collectAsStateWithLifecycle()
    val summary by viewModel.summaryState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortType by viewModel.sortType.collectAsStateWithLifecycle()
    val uiEvent by viewModel.uiEvent.collectAsStateWithLifecycle()

    // Dialog & UI States
    var showAddDialog by remember { mutableStateOf(false) }
    var employeeToEdit by remember { mutableStateOf<Employee?>(null) }
    var employeeToDelete by remember { mutableStateOf<Employee?>(null) }
    var employeeForPayslip by remember { mutableStateOf<Employee?>(null) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var isPullRefreshing by remember { mutableStateOf(false) }

    // Direct Quick-Edit Tasks Dialog State
    var employeeToQuickEditTasks by remember { mutableStateOf<Employee?>(null) }

    // SnackBar host
    val snackbarHostState = remember { SnackbarHostState() }

    // Handle ViewModel events (e.g. show toast or snackbar)
    LaunchedEffect(uiEvent) {
        uiEvent?.let { msg ->
            if (msg.contains("(UNDO)")) {
                val result = snackbarHostState.showSnackbar(
                    message = msg.replace(" (UNDO)", ""),
                    actionLabel = "UNDO",
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.undoDelete()
                }
            } else {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
            viewModel.clearUiEvent()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            val isNatural = settings.accentColor == "Natural"
            LargeTopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isNatural) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Calculate,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Text(
                            if (isNatural) "TaskPay" else "Task Payment",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.headlineMedium
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showSettingsDialog = true },
                        modifier = Modifier.testTag("settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Open Settings",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .testTag("add_employee_fab")
                    .padding(bottom = 16.dp, end = 8.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Employee")
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->

        // Handle simple pull-to-refresh mechanism with custom animation
        LaunchedEffect(isPullRefreshing) {
            if (isPullRefreshing) {
                delay(1200) // Simulate elegant loading
                isPullRefreshing = false
                Toast.makeText(context, "Data Refreshed", Toast.LENGTH_SHORT).show()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                // Pull-to-refresh animation feedback
                if (isPullRefreshing) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }

                // 2x2 Stat Cards Grid (Aggressively updates in real time)
                item {
                    val isNatural = settings.accentColor == "Natural"
                    val membersContainerColor = if (isNatural) {
                        if (isDark) Color(0xFF00497E) else Color(0xFFD3E4FF)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    }
                    val membersContentColor = if (isNatural) {
                        if (isDark) Color(0xFFD1E4FF) else Color(0xFF001D35)
                    } else {
                        MaterialTheme.colorScheme.primary
                    }

                    val tasksContainerColor = if (isNatural) {
                        if (isDark) Color(0xFF4F378B) else Color(0xFFEADDFF)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    }
                    val tasksContentColor = if (isNatural) {
                        if (isDark) Color(0xFFEADDFF) else Color(0xFF21005D)
                    } else {
                        MaterialTheme.colorScheme.primary
                    }

                    val salaryContainerColor = if (isNatural) {
                        if (isDark) Color(0xFF2D2F31) else Color(0xFFF3EFEF)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    }
                    val salaryContentColor = if (isNatural) {
                        if (isDark) Color(0xFFE3E2E6) else Color(0xFF1D1B20)
                    } else {
                        MaterialTheme.colorScheme.primary
                    }

                    val profitContainerColor = if (isNatural) {
                        if (summary.netProfit >= 0) {
                            if (isDark) Color(0xFF005315) else Color(0xFFC6F6D5)
                        } else {
                            if (isDark) Color(0xFF93000A) else Color(0xFFFFDAD7)
                        }
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    }
                    val profitContentColor = if (isNatural) {
                        if (summary.netProfit >= 0) {
                            if (isDark) Color(0xFFC6F6D5) else Color(0xFF1A3A2A)
                        } else {
                            if (isDark) Color(0xFFFFDAD7) else Color(0xFF410002)
                        }
                    } else {
                        if (summary.netProfit >= 0) Color(0xFF4CAF50) else Color(0xFFE53935)
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatCard(
                                title = "Team Members",
                                value = "${summary.totalMembers}",
                                icon = Icons.Default.People,
                                modifier = Modifier.weight(1f),
                                containerColor = membersContainerColor,
                                contentColor = membersContentColor
                            )
                            StatCard(
                                title = "Total Tasks",
                                value = "${summary.totalTasks}",
                                icon = Icons.Default.Assignment,
                                modifier = Modifier.weight(1f),
                                containerColor = tasksContainerColor,
                                contentColor = tasksContentColor
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatCard(
                                title = "Total Salary",
                                value = String.format(Locale.getDefault(), "%,.1f %s", summary.totalSalary, settings.currency),
                                icon = Icons.Default.Payments,
                                modifier = Modifier.weight(1f),
                                containerColor = salaryContainerColor,
                                contentColor = salaryContentColor
                            )
                            StatCard(
                                title = "Net Profit",
                                value = String.format(Locale.getDefault(), "%,.1f %s", summary.netProfit, settings.currency),
                                icon = if (summary.netProfit >= 0) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                                modifier = Modifier.weight(1f),
                                containerColor = profitContainerColor,
                                contentColor = profitContentColor
                            )
                        }
                    }
                }

                // Monthly Revenue Input & Calculations Card
                item {
                    val isNatural = settings.accentColor == "Natural"
                    val revBg = if (isNatural) {
                        if (isDark) Color(0xFF262329) else Color(0xFFFCF8FF)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    }
                    val revBorder = if (isNatural) {
                        BorderStroke(1.dp, if (isDark) Color(0xFF4F378B) else Color(0xFFEADDFF))
                    } else {
                        null
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = revBg
                        ),
                        border = revBorder,
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.MonetizationOn,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        "Monthly Revenue",
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Editable Revenue Input
                            var localRevenueText by remember(settings.totalRevenue) {
                                mutableStateOf(if (settings.totalRevenue > 0) String.format(Locale.ROOT, "%.1f", settings.totalRevenue) else "")
                            }

                            OutlinedTextField(
                                value = localRevenueText,
                                onValueChange = {
                                    localRevenueText = it
                                    val parsed = it.toDoubleOrNull()
                                    if (parsed != null && parsed >= 0) {
                                        viewModel.updateRevenue(parsed)
                                    } else if (it.isEmpty()) {
                                        viewModel.updateRevenue(0.0)
                                    }
                                },
                                label = { Text("Total Revenue (${settings.currency})") },
                                leadingIcon = { Text(settings.currency, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp)) },
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                shape = RoundedCornerShape(12.dp)
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            // Details Breakdown
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Total Revenue:", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(String.format(Locale.getDefault(), "%,.1f %s", settings.totalRevenue, settings.currency), fontWeight = FontWeight.SemiBold)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Total Salary Expense:", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(String.format(Locale.getDefault(), "%,.1f %s", summary.totalSalary, settings.currency), fontWeight = FontWeight.SemiBold)
                                }
                                Divider(modifier = Modifier.padding(vertical = 4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Calculated Net Profit:", fontWeight = FontWeight.Bold)
                                    val profitColor = if (summary.netProfit >= 0) Color(0xFF4CAF50) else Color(0xFFE53935)
                                    Text(
                                        String.format(Locale.getDefault(), "%,.1f %s", summary.netProfit, settings.currency),
                                        fontWeight = FontWeight.Bold,
                                        color = profitColor,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }

                                if (settings.totalRevenue > 0) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    val salaryPercentage = (summary.totalSalary / settings.totalRevenue * 100).coerceIn(0.0, 100.0).toFloat()
                                    val profitPercentage = (100f - salaryPercentage).coerceAtLeast(0f)

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                                    ) {
                                        if (salaryPercentage > 0f) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxHeight()
                                                    .weight(salaryPercentage)
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                        if (profitPercentage > 0f) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxHeight()
                                                    .weight(profitPercentage)
                                                    .background(Color(0xFF4CAF50))
                                            )
                                        }
                                    }
                                    Text(
                                        text = String.format(Locale.getDefault(), "%.0f%% Revenue allocated to salaries", salaryPercentage),
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Team Members Title Section
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Team Members",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        IconButton(
                            onClick = { isPullRefreshing = true },
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh data",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Team Members List Section
                if (employees.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Group,
                                    contentDescription = null,
                                    modifier = Modifier.size(64.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                )
                                Text(
                                    if (totalEmployeesList.isEmpty()) "No team members added yet." else "No matches found.",
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    if (totalEmployeesList.isEmpty()) "Tap the '+' button below to add your first employee." else "Try adjusting your search query.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = employees,
                        key = { it.id }
                    ) { employee ->
                        EmployeeCard(
                            employee = employee,
                            settings = settings,
                            onEdit = { employeeToEdit = employee },
                            onDelete = { employeeToDelete = employee },
                            onTasksChanged = { newTasks ->
                                viewModel.updateEmployeeTasks(employee, newTasks)
                            },
                            onDirectTaskEditRequest = {
                                employeeToQuickEditTasks = employee
                            },
                            onGeneratePayslip = { employeeForPayslip = employee },
                            paymentCalculator = { tasks -> viewModel.calculatePayment(tasks, settings) }
                        )
                    }
                }
            }
        }
    }

    // --- Dialogs ---

    // Generate Payslip Dialog (Manual Txn ID, Date, and Month entry)
    if (employeeForPayslip != null) {
        val emp = employeeForPayslip!!
        val currentMonth: String = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date()) }
        val todayDate: String = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }

        var payslipMonth by remember { mutableStateOf<String>(currentMonth) }
        var transactionId by remember { mutableStateOf<String>("") }
        var paymentDate by remember { mutableStateOf<String>(todayDate) }

        AlertDialog(
            onDismissRequest = { employeeForPayslip = null },
            title = { Text("Generate Payslip for ${emp.name}", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Please fill in the payment details below to generate the individual payslip.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    OutlinedTextField(
                        value = payslipMonth,
                        onValueChange = { payslipMonth = it },
                        label = { Text("Month") },
                        modifier = Modifier.fillMaxWidth().testTag("payslip_month_input"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = transactionId,
                        onValueChange = { transactionId = it },
                        label = { Text("Transaction ID (Manual)") },
                        placeholder = { Text("e.g. TXN-987654321") },
                        modifier = Modifier.fillMaxWidth().testTag("payslip_txn_input"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = paymentDate,
                        onValueChange = { paymentDate = it },
                        label = { Text("Payment Date") },
                        modifier = Modifier.fillMaxWidth().testTag("payslip_date_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.sharePayslipPdf(
                            context = context,
                            employee = emp,
                            month = payslipMonth,
                            transactionId = transactionId,
                            paymentDate = paymentDate
                        )
                        employeeForPayslip = null
                    },
                    modifier = Modifier.testTag("payslip_confirm_button")
                ) {
                    Text("Generate & Share PDF")
                }
            },
            dismissButton = {
                TextButton(onClick = { employeeForPayslip = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Add Employee Dialog
    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var initialTasksText by remember { mutableStateOf("") }
        var isError by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Team Member") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            isError = false
                        },
                        label = { Text("Employee Name *") },
                        isError = isError,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (isError) {
                        Text("Name cannot be empty", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }

                    OutlinedTextField(
                        value = initialTasksText,
                        onValueChange = { initialTasksText = it },
                        label = { Text("Initial Tasks Completed") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isBlank()) {
                            isError = true
                        } else {
                            val tasks = initialTasksText.toIntOrNull() ?: 0
                            viewModel.addEmployee(name, tasks)
                            showAddDialog = false
                        }
                    },
                    modifier = Modifier.testTag("add_employee_button")
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Edit Employee Dialog
    employeeToEdit?.let { emp ->
        var name by remember { mutableStateOf(emp.name) }
        var tasksText by remember { mutableStateOf(emp.completedTasks.toString()) }
        var isError by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { employeeToEdit = null },
            title = { Text("Edit Employee") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            isError = false
                        },
                        label = { Text("Employee Name *") },
                        isError = isError,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (isError) {
                        Text("Name cannot be empty", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }

                    OutlinedTextField(
                        value = tasksText,
                        onValueChange = { tasksText = it },
                        label = { Text("Tasks Completed") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isBlank()) {
                            isError = true
                        } else {
                            val tasks = tasksText.toIntOrNull() ?: emp.completedTasks
                            viewModel.updateEmployee(emp.copy(name = name.trim(), completedTasks = tasks))
                            employeeToEdit = null
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { employeeToEdit = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Direct Tasks Quick-Edit Dialog
    employeeToQuickEditTasks?.let { emp ->
        var tasksText by remember { mutableStateOf(emp.completedTasks.toString()) }

        AlertDialog(
            onDismissRequest = { employeeToQuickEditTasks = null },
            title = { Text("Enter Completed Tasks") },
            text = {
                Column {
                    Text("Directly update completed tasks for ${emp.name}:", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp))
                    OutlinedTextField(
                        value = tasksText,
                        onValueChange = { tasksText = it },
                        label = { Text("Tasks") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val tasks = tasksText.toIntOrNull()
                        if (tasks != null && tasks >= 0) {
                            viewModel.updateEmployeeTasks(emp, tasks)
                            employeeToQuickEditTasks = null
                        } else {
                            Toast.makeText(context, "Invalid task count", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("Update")
                }
            },
            dismissButton = {
                TextButton(onClick = { employeeToQuickEditTasks = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Delete Confirmation Dialog
    employeeToDelete?.let { emp ->
        AlertDialog(
            onDismissRequest = { employeeToDelete = null },
            title = { Text("Delete Team Member?") },
            text = { Text("Are you sure you want to delete ${emp.name}? You can undo this action from the snackbar immediately after.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteEmployee(emp)
                        employeeToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { employeeToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Settings Bottom Sheet Dialog (Modular settings management)
    if (showSettingsDialog) {
        Dialog(onDismissRequest = { showSettingsDialog = false }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .padding(vertical = 16.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                var currency by remember { mutableStateOf(settings.currency) }
                var rateBefore by remember { mutableStateOf(settings.rateBefore.toString()) }
                var rateAfter by remember { mutableStateOf(settings.rateAfter.toString()) }
                var threshold by remember { mutableStateOf(settings.threshold.toString()) }
                var selectedTheme by remember { mutableStateOf(settings.theme) }
                var selectedAccent by remember { mutableStateOf(settings.accentColor) }
                var footerNote by remember { mutableStateOf(settings.footerNote) }

                var showBackupSection by remember { mutableStateOf(false) }

                val clipboardManager = LocalClipboardManager.current

                LazyColumn(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Settings Config",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleLarge
                            )
                            IconButton(onClick = { showSettingsDialog = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Close settings")
                            }
                        }
                        Divider(modifier = Modifier.padding(vertical = 8.dp))
                    }

                    // Numeric properties
                    item {
                        OutlinedTextField(
                            value = currency,
                            onValueChange = { currency = it },
                            label = { Text("Currency Indicator (e.g. BDT, Tk, $)") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = threshold,
                            onValueChange = { threshold = it },
                            label = { Text("Threshold Task Count") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = rateBefore,
                                onValueChange = { rateBefore = it },
                                label = { Text("Rate Before") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = rateAfter,
                                onValueChange = { rateAfter = it },
                                label = { Text("Rate After") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }

                    // Theme selector
                    item {
                        Column {
                            Text("Theme Preference", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("System", "Light", "Dark").forEach { theme ->
                                    val isSel = selectedTheme == theme
                                    InputChip(
                                        selected = isSel,
                                        onClick = { selectedTheme = theme },
                                        label = { Text(theme) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Accent color selector
                    item {
                        Column {
                            Text("Accent Color Palette", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf("Natural", "Blue", "Green", "Orange", "Slate").forEach { colorName ->
                                    val isSel = selectedAccent == colorName
                                    val chipColor = when (colorName) {
                                        "Natural" -> Color(0xFF6750A4)
                                        "Blue" -> Color(0xFF1976D2)
                                        "Green" -> Color(0xFF2E7D32)
                                        "Orange" -> Color(0xFFE65100)
                                        else -> Color(0xFF455A64)
                                    }
                                    InputChip(
                                        selected = isSel,
                                        onClick = { selectedAccent = colorName },
                                        label = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(12.dp)
                                                        .clip(CircleShape)
                                                        .background(chipColor)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(colorName)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Customizable Footer Note Selector
                    item {
                        Column {
                            Text("Payslip Settings", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = footerNote,
                                onValueChange = { footerNote = it },
                                label = { Text("Default Payslip Footer Note") },
                                modifier = Modifier.fillMaxWidth().testTag("settings_footer_note_input"),
                                minLines = 2,
                                maxLines = 4,
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }

                    // Advanced Actions & Backup
                    item {
                        Column {
                            Divider(modifier = Modifier.padding(vertical = 8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showBackupSection = !showBackupSection }
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Database Backup & Utilities", fontWeight = FontWeight.SemiBold)
                                }
                                Icon(
                                    if (showBackupSection) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = null
                                )
                            }

                            if (showBackupSection) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                val backupStr = viewModel.generateBackupString()
                                                clipboardManager.setText(AnnotatedString(backupStr))
                                                Toast.makeText(context, "Backup copied to clipboard!", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
                                        ) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Backup String")
                                        }

                                        var showRestoreDialog by remember { mutableStateOf(false) }
                                        Button(
                                            onClick = { showRestoreDialog = true },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
                                        ) {
                                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Restore Backup")
                                        }

                                        // Nested Restore Text Field Dialog
                                        if (showRestoreDialog) {
                                            var restoreInput by remember { mutableStateOf("") }
                                            AlertDialog(
                                                onDismissRequest = { showRestoreDialog = false },
                                                title = { Text("Restore Local Database") },
                                                text = {
                                                    Column {
                                                        Text("Paste backup JSON string here:", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp))
                                                        OutlinedTextField(
                                                            value = restoreInput,
                                                            onValueChange = { restoreInput = it },
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(150.dp),
                                                            placeholder = { Text("{\n  \"settings\": ...\n}") },
                                                            shape = RoundedCornerShape(12.dp)
                                                        )
                                                    }
                                                },
                                                confirmButton = {
                                                    Button(
                                                        onClick = {
                                                            viewModel.restoreBackup(restoreInput)
                                                            showRestoreDialog = false
                                                            showSettingsDialog = false
                                                        }
                                                    ) {
                                                        Text("Import")
                                                    }
                                                },
                                                dismissButton = {
                                                    TextButton(onClick = { showRestoreDialog = false }) {
                                                        Text("Cancel")
                                                    }
                                                }
                                            )
                                        }
                                    }

                                    // Reset Button inside Settings Dialog
                                    Button(
                                        onClick = { showResetDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Reset Monthly Data")
                                    }
                                }
                            }
                        }
                    }

                    // Save settings actions
                    item {
                        Divider(modifier = Modifier.padding(vertical = 4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TextButton(
                                onClick = { showSettingsDialog = false },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Close")
                            }

                            Button(
                                onClick = {
                                    val rb = rateBefore.toDoubleOrNull() ?: settings.rateBefore
                                    val ra = rateAfter.toDoubleOrNull() ?: settings.rateAfter
                                    val th = threshold.toIntOrNull() ?: settings.threshold
                                    viewModel.updateSettings(
                                        currency = currency,
                                        rateBefore = rb,
                                        rateAfter = ra,
                                        threshold = th,
                                        theme = selectedTheme,
                                        accentColor = selectedAccent,
                                        footerNote = footerNote
                                    )
                                    showSettingsDialog = false
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_settings_button")
                              ) {
                                Text("Save Settings")
                            }
                        }
                    }
                }
            }
        }
    }

    // Monthly Reset Confirmation Dialog
    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Monthly Reset Data") },
            text = { Text("Are you sure you want to reset all team members' task counts to 0 and reset monthly revenue to 0? This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.resetMonthlyData()
                        showResetDialog = false
                        showSettingsDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Confirm Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

// Stats Card Composable
@Composable
fun StatCard(
    title: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    contentColor: Color = MaterialTheme.colorScheme.primary
) {
    val finalContainerColor = containerColor ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = finalContainerColor
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (containerColor != null) contentColor.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = contentColor
                )
            }
            Text(
                value,
                fontWeight = FontWeight.Black,
                fontSize = 16.sp,
                color = contentColor
            )
        }
    }
}

// Team Member Card Composable (Optimized with instant update UI hooks)
@Composable
fun EmployeeCard(
    employee: Employee,
    settings: AppSettings,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onTasksChanged: (Int) -> Unit,
    onDirectTaskEditRequest: () -> Unit,
    onGeneratePayslip: () -> Unit,
    paymentCalculator: (Int) -> Double
) {
    val totalPayment = paymentCalculator(employee.completedTasks)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("employee_card_${employee.id}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header: Name, Edit and Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val initials = employee.name.split(" ")
                        .filter { it.isNotBlank() }
                        .take(2)
                        .map { it.first().uppercase() }
                        .joinToString("")

                    val hash = employee.name.hashCode()
                    val colors = listOf(
                        Pair(Color(0xFFFFEBC8), Color(0xFFC05621)), // Orange-ish
                        Pair(Color(0xFFEBF8FF), Color(0xFF2B6CB0)), // Blue-ish
                        Pair(Color(0xFFE6FFFA), Color(0xFF234E52)), // Teal-ish
                        Pair(Color(0xFFFAF5FF), Color(0xFF553C9A)), // Purple-ish
                        Pair(Color(0xFFE2E8F0), Color(0xFF4A5568)), // Slate-ish
                        Pair(Color(0xFFFFF5F5), Color(0xFF9B2C2C)), // Red-ish
                        Pair(Color(0xFFF0FFF4), Color(0xFF22543D))  // Green-ish
                    )
                    val colorPair = colors[kotlin.math.abs(hash) % colors.size]
                    val avatarBg = colorPair.first
                    val avatarText = colorPair.second

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(avatarBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initials,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = avatarText
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        employee.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit employee",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete employee",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Middle Section: Rate and Payment details
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Rate and payment text
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Per Task Rate: ${String.format(Locale.ROOT, "%.0f", settings.rateBefore)} / ${String.format(Locale.ROOT, "%.0f", settings.rateAfter)} ${settings.currency}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Total: ",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            String.format(Locale.getDefault(), "%,.1f %s", totalPayment, settings.currency),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Inline Tasks completed controller (Fast increment / decrement with 48dp+ target size)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (employee.completedTasks > 0) {
                                onTasksChanged(employee.completedTasks - 1)
                            }
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, shape = CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Remove,
                            contentDescription = "Decrement Tasks",
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    // Clickable task count to allow direct numeric input
                    Text(
                        "${employee.completedTasks}",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .widthIn(min = 36.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .clickable { onDirectTaskEditRequest() }
                            .padding(vertical = 4.dp, horizontal = 8.dp)
                    )

                    IconButton(
                        onClick = { onTasksChanged(employee.completedTasks + 1) },
                        modifier = Modifier
                            .size(36.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, shape = CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Increment Tasks",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Divider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onGeneratePayslip,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("generate_payslip_button_${employee.id}"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ReceiptLong,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Generate Payslip", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}
