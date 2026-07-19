package com.example.ui

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AppSettings
import com.example.data.Employee
import com.example.data.EmployeeRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SortType(val displayName: String) {
    NAME_ASC("Name (A-Z)"),
    NAME_DESC("Name (Z-A)"),
    TASK_DESC("Tasks (High-Low)"),
    TASK_ASC("Tasks (Low-High)"),
    PAYMENT_DESC("Payment (High-Low)"),
    PAYMENT_ASC("Payment (Low-High)")
}

class EmployeeViewModel(private val repository: EmployeeRepository) : ViewModel() {

    // Search and Sort State
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortType = MutableStateFlow(SortType.NAME_ASC)
    val sortType: StateFlow<SortType> = _sortType.asStateFlow()

    // Database Flows
    val settingsState: StateFlow<AppSettings> = repository.settings
        .map { it ?: AppSettings() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AppSettings()
        )

    val employeesState: StateFlow<List<Employee>> = repository.allEmployees
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Dynamic Filtered & Sorted Employees
    val filteredEmployeesState: StateFlow<List<Employee>> = combine(
        employeesState,
        _searchQuery,
        _sortType,
        settingsState
    ) { employees, query, sort, settings ->
        val filtered = if (query.isBlank()) {
            employees
        } else {
            employees.filter { it.name.contains(query, ignoreCase = true) }
        }

        when (sort) {
            SortType.NAME_ASC -> filtered.sortedBy { it.name.lowercase(Locale.ROOT) }
            SortType.NAME_DESC -> filtered.sortedByDescending { it.name.lowercase(Locale.ROOT) }
            SortType.TASK_DESC -> filtered.sortedByDescending { it.completedTasks }
            SortType.TASK_ASC -> filtered.sortedBy { it.completedTasks }
            SortType.PAYMENT_DESC -> filtered.sortedByDescending { calculatePayment(it.completedTasks, settings) }
            SortType.PAYMENT_ASC -> filtered.sortedBy { calculatePayment(it.completedTasks, settings) }
        }
    }
    .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // Dynamic Summaries
    val summaryState: StateFlow<DashboardSummary> = combine(
        employeesState,
        settingsState
    ) { employees, settings ->
        val totalMembers = employees.size
        val totalTasks = employees.sumOf { it.completedTasks }
        val totalSalary = employees.sumOf { calculatePayment(it.completedTasks, settings) }
        val netProfit = settings.totalRevenue - totalSalary

        DashboardSummary(
            totalMembers = totalMembers,
            totalTasks = totalTasks,
            totalSalary = totalSalary,
            netProfit = netProfit
        )
    }
    .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DashboardSummary()
    )

    // Undo delete backup
    private var recentlyDeletedEmployee: Employee? = null

    // UI Feedback Event Channel (StateFlow for simplest Compose consumption)
    private val _uiEvent = MutableStateFlow<String?>(null)
    val uiEvent: StateFlow<String?> = _uiEvent.asStateFlow()

    fun clearUiEvent() {
        _uiEvent.value = null
    }

    // Setters for query and sort
    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortType(type: SortType) {
        _sortType.value = type
    }

    // CRUD Actions
    fun addEmployee(name: String, tasks: Int = 0) {
        if (name.isBlank()) {
            _uiEvent.value = "Employee name cannot be empty"
            return
        }
        if (tasks < 0) {
            _uiEvent.value = "Tasks completed cannot be negative"
            return
        }
        viewModelScope.launch {
            repository.insertEmployee(Employee(name = name.trim(), completedTasks = tasks))
            _uiEvent.value = "Successfully added ${name.trim()}"
        }
    }

    fun updateEmployee(employee: Employee) {
        if (employee.name.isBlank()) {
            _uiEvent.value = "Employee name cannot be empty"
            return
        }
        if (employee.completedTasks < 0) {
            _uiEvent.value = "Tasks completed cannot be negative"
            return
        }
        viewModelScope.launch {
            repository.updateEmployee(employee)
        }
    }

    fun updateEmployeeTasks(employee: Employee, tasks: Int) {
        if (tasks < 0) {
            _uiEvent.value = "Tasks completed cannot be negative"
            return
        }
        viewModelScope.launch {
            repository.updateEmployee(employee.copy(completedTasks = tasks))
        }
    }

    fun deleteEmployee(employee: Employee) {
        viewModelScope.launch {
            recentlyDeletedEmployee = employee
            repository.deleteEmployee(employee)
            _uiEvent.value = "Deleted ${employee.name} (UNDO)"
        }
    }

    fun undoDelete() {
        val backup = recentlyDeletedEmployee
        if (backup != null) {
            viewModelScope.launch {
                repository.insertEmployee(backup)
                recentlyDeletedEmployee = null
                _uiEvent.value = "Restored ${backup.name}"
            }
        }
    }

    // Revenue Update
    fun updateRevenue(revenue: Double) {
        if (revenue < 0) {
            _uiEvent.value = "Revenue cannot be negative"
            return
        }
        viewModelScope.launch {
            val current = settingsState.value
            repository.saveSettings(current.copy(totalRevenue = revenue))
        }
    }

    // Settings Updates
    fun updateSettings(
        currency: String,
        rateBefore: Double,
        rateAfter: Double,
        threshold: Int,
        theme: String,
        accentColor: String,
        footerNote: String
    ) {
        if (rateBefore < 0 || rateAfter < 0) {
            _uiEvent.value = "Payment rates cannot be negative"
            return
        }
        if (threshold <= 0) {
            _uiEvent.value = "Threshold count must be greater than zero"
            return
        }
        viewModelScope.launch {
            val current = settingsState.value
            repository.saveSettings(
                current.copy(
                    currency = currency.trim(),
                    rateBefore = rateBefore,
                    rateAfter = rateAfter,
                    threshold = threshold,
                    theme = theme,
                    accentColor = accentColor,
                    footerNote = footerNote.trim()
                )
            )
            _uiEvent.value = "Settings updated successfully"
        }
    }

    // Reset Monthly Data
    fun resetMonthlyData() {
        viewModelScope.launch {
            val currentEmployees = employeesState.value
            for (emp in currentEmployees) {
                repository.updateEmployee(emp.copy(completedTasks = 0))
            }
            val currentSettings = settingsState.value
            repository.saveSettings(currentSettings.copy(totalRevenue = 0.0))
            _uiEvent.value = "Monthly data has been reset"
        }
    }

    // Calculations
    fun calculatePayment(tasks: Int, settings: AppSettings): Double {
        val threshold = settings.threshold
        val rateBefore = settings.rateBefore
        val rateAfter = settings.rateAfter
        return if (tasks <= threshold) {
            tasks * rateBefore
        } else {
            (threshold * rateBefore) + ((tasks - threshold) * rateAfter)
        }
    }

    // Backup & Restore
    fun generateBackupString(): String {
        return try {
            val root = JSONObject()
            val settingsObj = JSONObject().apply {
                val s = settingsState.value
                put("currency", s.currency)
                put("rateBefore", s.rateBefore)
                put("rateAfter", s.rateAfter)
                put("threshold", s.threshold)
                put("theme", s.theme)
                put("accentColor", s.accentColor)
                put("totalRevenue", s.totalRevenue)
                put("footerNote", s.footerNote)
            }
            root.put("settings", settingsObj)

            val employeesArray = JSONArray()
            for (emp in employeesState.value) {
                val empObj = JSONObject().apply {
                    put("name", emp.name)
                    put("completedTasks", emp.completedTasks)
                }
                employeesArray.put(empObj)
            }
            root.put("employees", employeesArray)

            root.toString(4)
        } catch (e: Exception) {
            ""
        }
    }

    fun restoreBackup(jsonString: String) {
        if (jsonString.isBlank()) {
            _uiEvent.value = "Invalid backup format"
            return
        }
        viewModelScope.launch {
            try {
                val root = JSONObject(jsonString)

                // Restore Settings
                if (root.has("settings")) {
                    val settingsObj = root.getJSONObject("settings")
                    val current = settingsState.value
                    val updated = current.copy(
                        currency = settingsObj.optString("currency", "BDT"),
                        rateBefore = settingsObj.optDouble("rateBefore", 25.0),
                        rateAfter = settingsObj.optDouble("rateAfter", 50.0),
                        threshold = settingsObj.optInt("threshold", 100),
                        theme = settingsObj.optString("theme", "System"),
                        accentColor = settingsObj.optString("accentColor", "Natural"),
                        totalRevenue = settingsObj.optDouble("totalRevenue", 0.0),
                        footerNote = settingsObj.optString("footerNote", "If you notice any mistakes in the task count or payment calculation, please contact us as soon as possible so we can resolve the issue.")
                    )
                    repository.saveSettings(updated)
                }

                // Restore Employees
                if (root.has("employees")) {
                    repository.clearAllEmployees()
                    val employeesArray = root.getJSONArray("employees")
                    for (i in 0 until employeesArray.length()) {
                        val empObj = employeesArray.getJSONObject(i)
                        val name = empObj.getString("name")
                        val tasks = empObj.getInt("completedTasks")
                        repository.insertEmployee(Employee(name = name, completedTasks = tasks))
                    }
                }

                _uiEvent.value = "Backup restored successfully!"
            } catch (e: Exception) {
                _uiEvent.value = "Failed to restore backup: ${e.localizedMessage}"
            }
        }
    }

    // CSV File Generation
    private fun generateCsvContent(): String {
        val s = settingsState.value
        val sb = java.lang.StringBuilder()
        sb.append("Employee Name,Completed Tasks,Rate Before,Rate After,Threshold,Total Payment (${s.currency})\n")
        for (emp in employeesState.value) {
            val payment = calculatePayment(emp.completedTasks, s)
            sb.append("\"${emp.name.replace("\"", "\"\"")}\",")
            sb.append("${emp.completedTasks},")
            sb.append("${s.rateBefore},")
            sb.append("${s.rateAfter},")
            sb.append("${s.threshold},")
            sb.append(String.format(Locale.ROOT, "%.2f", payment))
            sb.append("\n")
        }
        sb.append("\nSummary\n")
        val summary = summaryState.value
        sb.append("Total Team Members,${summary.totalMembers}\n")
        sb.append("Total Tasks,${summary.totalTasks}\n")
        sb.append("Total Salary Expense,${String.format(Locale.ROOT, "%.2f", summary.totalSalary)}\n")
        sb.append("Total Revenue,${String.format(Locale.ROOT, "%.2f", s.totalRevenue)}\n")
        sb.append("Net Profit,${String.format(Locale.ROOT, "%.2f", summary.netProfit)}\n")
        return sb.toString()
    }

    fun shareCsv(context: Context) {
        val csvText = generateCsvContent()
        try {
            val reportsDir = File(context.cacheDir, "reports")
            if (!reportsDir.exists()) reportsDir.mkdirs()
            val file = File(reportsDir, "Task_Payment_Report_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())}.csv")
            FileOutputStream(file).use { it.write(csvText.toByteArray()) }

            val uri = FileProvider.getUriForFile(context, "com.example.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_SUBJECT, "Task Payment CSV Report")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share CSV Report"))
        } catch (e: Exception) {
            _uiEvent.value = "Failed to export CSV: ${e.localizedMessage}"
        }
    }

    // Individual Payslip PDF Report Generation
    fun sharePayslipPdf(
        context: Context,
        employee: Employee,
        month: String,
        transactionId: String,
        paymentDate: String
    ) {
        val s = settingsState.value
        val baseTasks = if (employee.completedTasks <= s.threshold) employee.completedTasks else s.threshold
        val basePayment = baseTasks * s.rateBefore
        val excessTasks = if (employee.completedTasks > s.threshold) employee.completedTasks - s.threshold else 0
        val excessPayment = excessTasks * s.rateAfter
        val totalPayment = basePayment + excessPayment

        try {
            // A4 page dimensions: 595 x 842 points
            val pdfDocument = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas

            val paint = Paint().apply { isAntiAlias = true }
            val textPaint = Paint().apply {
                color = Color.BLACK
                textSize = 10f
                isAntiAlias = true
            }
            val titlePaint = Paint().apply {
                color = Color.WHITE
                textSize = 18f
                isFakeBoldText = true
                isAntiAlias = true
            }
            val subtitlePaint = Paint().apply {
                color = Color.WHITE
                textSize = 11f
                isAntiAlias = true
            }
            val sectionPaint = Paint().apply {
                color = Color.BLACK
                textSize = 12f
                isFakeBoldText = true
                isAntiAlias = true
            }
            val headerPaint = Paint().apply {
                color = Color.DKGRAY
                textSize = 11f
                isFakeBoldText = true
                isAntiAlias = true
            }
            val boldPaint = Paint().apply {
                color = Color.BLACK
                textSize = 10f
                isFakeBoldText = true
                isAntiAlias = true
            }
            val dividerPaint = Paint().apply {
                color = Color.LTGRAY
                strokeWidth = 1f
                isAntiAlias = true
            }

            // Top Header Accent Color Block
            val accentHex = when (s.accentColor) {
                "Natural" -> "#6750A4"
                "Blue" -> "#1976D2"
                "Green" -> "#2E7D32"
                "Orange" -> "#E65100"
                else -> "#455A64"
            }
            val primaryColorInt = Color.parseColor(accentHex)

            paint.color = primaryColorInt
            paint.style = Paint.Style.FILL
            canvas.drawRect(40f, 40f, 555f, 110f, paint)

            // Header Texts
            canvas.drawText("Your Last Month's Earnings", 60f, 72f, titlePaint)
            canvas.drawText("Official Payslip & Payment Receipt", 60f, 92f, subtitlePaint)

            // 2-Column Metadata details
            var y = 145f
            canvas.drawText("EMPLOYEE INFORMATION", 40f, y, sectionPaint)
            y += 8f
            canvas.drawLine(40f, y, 555f, y, dividerPaint)
            
            y += 20f
            canvas.drawText("Employee Name:", 45f, y, boldPaint)
            canvas.drawText(employee.name, 150f, y, textPaint)
            canvas.drawText("Transaction ID:", 320f, y, boldPaint)
            canvas.drawText(transactionId.ifBlank { "N/A" }, 430f, y, textPaint)

            y += 18f
            canvas.drawText("Month:", 45f, y, boldPaint)
            canvas.drawText(month, 150f, y, textPaint)
            canvas.drawText("Payment Date:", 320f, y, boldPaint)
            canvas.drawText(paymentDate, 430f, y, textPaint)

            y += 18f
            canvas.drawText("Generate Date:", 45f, y, boldPaint)
            val currentDateTime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
            canvas.drawText(currentDateTime, 150f, y, textPaint)
            canvas.drawText("Payment Status:", 320f, y, boldPaint)
            canvas.drawText("PAID", 430f, y, boldPaint)

            // Table Breakdown Section
            y += 40f
            canvas.drawText("EARNINGS BREAKDOWN", 40f, y, sectionPaint)
            y += 8f
            canvas.drawLine(40f, y, 555f, y, dividerPaint)

            // Table Header Row
            y += 20f
            paint.color = Color.parseColor("#F5F5F5")
            canvas.drawRect(40f, y - 14f, 555f, y + 8f, paint)
            canvas.drawText("Description", 50f, y, headerPaint)
            canvas.drawText("Quantity / Rate", 260f, y, headerPaint)
            canvas.drawText("Amount", 440f, y, headerPaint)

            // Row 1: Base Tasks
            y += 28f
            canvas.drawText("Base Tasks (Tasks <= ${s.threshold})", 50f, y, textPaint)
            canvas.drawText("${baseTasks} tasks @ ${s.rateBefore} ${s.currency}", 260f, y, textPaint)
            canvas.drawText("${String.format(Locale.ROOT, "%,.2f", basePayment)} ${s.currency}", 440f, y, textPaint)
            y += 8f
            canvas.drawLine(40f, y, 555f, y, dividerPaint)

            // Row 2: Excess Tasks
            y += 20f
            canvas.drawText("Excess Tasks (Tasks > ${s.threshold})", 50f, y, textPaint)
            canvas.drawText("${excessTasks} tasks @ ${s.rateAfter} ${s.currency}", 260f, y, textPaint)
            canvas.drawText("${String.format(Locale.ROOT, "%,.2f", excessPayment)} ${s.currency}", 440f, y, textPaint)
            y += 8f
            canvas.drawLine(40f, y, 555f, y, dividerPaint)

            // Highlighted Total Row
            y += 20f
            paint.color = Color.parseColor("#EADDFF") // Soft purple default
            try {
                // Try to use a light tint of primary color if possible, fallback to a light gray
                val alphaPrimary = Color.argb(35, Color.red(primaryColorInt), Color.green(primaryColorInt), Color.blue(primaryColorInt))
                paint.color = alphaPrimary
            } catch (e: Exception) {
                paint.color = Color.parseColor("#EEEEEE")
            }
            canvas.drawRect(40f, y - 16f, 555f, y + 20f, paint)

            val totalTextPaint = Paint().apply {
                color = primaryColorInt
                textSize = 12f
                isFakeBoldText = true
                isAntiAlias = true
            }
            canvas.drawText("Total Payment Amount", 50f, y + 4f, totalTextPaint)
            canvas.drawText("${String.format(Locale.ROOT, "%,.2f", totalPayment)} ${s.currency}", 440f, y + 4f, totalTextPaint)

            // Round "PAID" Stamp (Rotated, Professional looking)
            val stampColor = Color.parseColor("#4CAF50") // Green receipt stamp
            val stampPaint = Paint().apply {
                color = stampColor
                strokeWidth = 3f
                style = Paint.Style.STROKE
                isAntiAlias = true
            }
            val stampTextPaint = Paint().apply {
                color = stampColor
                textSize = 18f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
                isAntiAlias = true
            }

            val cx = 460f
            val cy = 175f

            canvas.save()
            canvas.rotate(-12f, cx, cy)
            // Outer stamp circle
            canvas.drawCircle(cx, cy, 38f, stampPaint)
            // Inner stamp circle
            stampPaint.strokeWidth = 1.5f
            canvas.drawCircle(cx, cy, 33f, stampPaint)
            // Stamp text
            canvas.drawText("PAID", cx, cy + 6f, stampTextPaint)
            canvas.restore()

            // Footer Note section
            y += 75f
            canvas.drawText("IMPORTANT NOTICE", 40f, y, sectionPaint)
            y += 8f
            canvas.drawLine(40f, y, 555f, y, dividerPaint)

            y += 20f
            // Draw a subtle note card
            paint.color = Color.parseColor("#FAFAFA")
            canvas.drawRect(40f, y - 10f, 555f, y + 80f, paint)

            val notePaint = Paint().apply {
                color = Color.parseColor("#555555")
                textSize = 9.5f
                isAntiAlias = true
            }
            
            // Text Wrapping for customizable default footer note
            val noteText = s.footerNote.ifBlank {
                "If you notice any mistakes in the task count or payment calculation, please contact us as soon as possible so we can resolve the issue."
            }
            
            drawWrappedText(canvas, noteText, 50f, y + 12f, 490f, notePaint)

            pdfDocument.finishPage(page)

            val reportsDir = File(context.cacheDir, "reports")
            if (!reportsDir.exists()) reportsDir.mkdirs()
            val file = File(reportsDir, "Payslip_${employee.name.replace(" ", "_")}_${month.replace(" ", "_")}.pdf")
            pdfDocument.writeTo(FileOutputStream(file))
            pdfDocument.close()

            val uri = FileProvider.getUriForFile(context, "com.example.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_SUBJECT, "Payslip for ${employee.name} - ${month}")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Payslip PDF"))
        } catch (e: Exception) {
            _uiEvent.value = "Failed to export PDF: ${e.localizedMessage}"
        }
    }

    // Wrap text helper for PDF rendering
    private fun drawWrappedText(canvas: Canvas, text: String, x: Float, startY: Float, width: Float, paint: Paint): Float {
        val words = text.split(" ")
        var line = ""
        var y = startY
        for (word in words) {
            val testLine = if (line.isEmpty()) word else "$line $word"
            val measure = paint.measureText(testLine)
            if (measure > width) {
                canvas.drawText(line, x, y, paint)
                y += paint.textSize * 1.4f
                line = word
            } else {
                line = testLine
            }
        }
        if (line.isNotEmpty()) {
            canvas.drawText(line, x, y, paint)
            y += paint.textSize * 1.4f
        }
        return y
    }
}

data class DashboardSummary(
    val totalMembers: Int = 0,
    val totalTasks: Int = 0,
    val totalSalary: Double = 0.0,
    val netProfit: Double = 0.0
)

class EmployeeViewModelFactory(private val repository: EmployeeRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(EmployeeViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return EmployeeViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
