
package com.pocket.guardian

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale


// ==========================================
// COLORS
// ==========================================

private val Green = Color(0xFF146B50)
private val DarkGreen = Color(0xFF153D32)
private val Background = Color(0xFFF4F7F5)
private val TextPrimary = Color(0xFF192F27)
private val TextSecondary = Color(0xFF75867D)
private val LightGreen = Color(0xFFE3F2E9)
private val Warning = Color(0xFF9B651C)
private val WarningBackground = Color(0xFFFFF2DE)
private val BorderColor = Color(0xFFE4EBE6)

private const val BACKEND_URL =
    "http://192.168.0.184:8765/explain"

private val ChartColors = listOf(
    Color(0xFF146B50),
    Color(0xFF80BFA2),
    Color(0xFFE6B66D),
    Color(0xFF829FB9),
    Color(0xFFB5A0D5),
    Color(0xFFE59F91),
    Color(0xFF9CAFA4)
)


// ==========================================
// UTILITIES
// ==========================================

private fun money(cents: Int): String =
    String.format(Locale.US, "$%.2f", cents / 100.0)

private fun JSONArray.strings(): List<String> =
    (0 until length()).map { getString(it) }


// ==========================================
// VIEW MODEL
// ==========================================

class GuardianVM(app: Application) : AndroidViewModel(app) {

    val cases: List<Case> = JSONArray(
        app.assets.open("cases.json")
            .bufferedReader()
            .use { it.readText() }
    ).let { array ->

        (0 until array.length()).map { index ->

            val obj = array.getJSONObject(index)
            val transactions = obj.getJSONArray("transactions")

            Case(
                obj.getString("id"),
                obj.getString("title"),
                obj.getString("user"),
                obj.getString("start"),
                obj.getString("end"),
                obj.getJSONArray("sync").strings(),

                (0 until transactions.length()).map { j ->

                    val tx = transactions.getJSONObject(j)

                    Tx(
                        tx.getString("id"),
                        tx.getString("date"),
                        tx.getString("imported"),
                        tx.getString("merchant"),
                        tx.getString("category"),
                        tx.getInt("cents")
                    )
                },

                obj.getInt("expectedTotal"),
                obj.getJSONArray("expectedDuplicates").strings(),
                obj.getBoolean("expectedBlocked")
            )
        }
    }

    var index by mutableIntStateOf(0)
        private set

    var excluded by mutableStateOf(emptySet<String>())
        private set

    var corrections by mutableStateOf(emptyMap<String, String>())
        private set

    var ai by mutableStateOf("")
        private set

    var busy by mutableStateOf(false)
        private set

    var live by mutableStateOf(false)

    val current
        get() = cases[index]

    val result
        get() = Guardian.analyze(
            current,
            excluded,
            corrections
        )

    fun select(i: Int) {
        index = i
        excluded = emptySet()
        corrections = emptyMap()
        ai = ""
    }

    fun exclude(id: String) {
        excluded = excluded + id
        ai = ""
    }

    fun correct(id: String, category: String) {
        corrections = corrections + (id to category)
        ai = ""
    }

    fun undo() {
        excluded = emptySet()
        corrections = emptyMap()
        ai = ""
    }

    fun changeLive(value: Boolean) {
        live = value
        ai = ""
    }

    fun explain() {

        if (busy) return

        val r = result

        if (r.blocked) {
            ai = "Recommendations paused. Review your financial data first."
            return
        }

        if (!live) {

            val largest = r.categories
                .maxByOrNull { it.value }?.key ?: "None"

            ai = "DEMO (not AI): Recorded spending is " +
                    "${money(r.total)}. Largest category: $largest."

            return
        }

        busy = true
        ai = ""

        viewModelScope.launch {

            try {

                ai = withContext(Dispatchers.IO) {

                    val payload = JSONObject()
                        .put("total_cents", r.total)
                        .put("categories", JSONObject(r.categories))
                        .toString()

                    val conn = URL(BACKEND_URL)
                        .openConnection() as HttpURLConnection

                    try {

                        conn.requestMethod = "POST"
                        conn.connectTimeout = 10000
                        conn.readTimeout = 45000
                        conn.doOutput = true

                        conn.setRequestProperty(
                            "Content-Type",
                            "application/json"
                        )

                        conn.outputStream.use {
                            it.write(payload.toByteArray())
                        }

                        if (conn.responseCode != 200) {
                            error("Backend HTTP ${conn.responseCode}")
                        }

                        val response = conn.inputStream
                            .bufferedReader()
                            .use { it.readText() }

                        JSONObject(response)
                            .getString("text")
                            .replace("**", "")
                            .trim()

                    } finally {
                        conn.disconnect()
                    }
                }

            } catch (e: Exception) {

                ai = "AI unavailable: ${e.message}. " +
                        "Recorded totals remain available."

            } finally {
                busy = false
            }
        }
    }
}


// ==========================================
// ACTIVITY AND THEME
// ==========================================

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        setContent {

            MaterialTheme(

                colorScheme = lightColorScheme(
                    primary = Green,
                    onPrimary = Color.White,
                    primaryContainer = LightGreen,
                    onPrimaryContainer = DarkGreen,
                    secondary = Green,
                    secondaryContainer = LightGreen,
                    onSecondaryContainer = DarkGreen,
                    background = Background,
                    surface = Color.White,
                    onSurface = TextPrimary,
                    onSurfaceVariant = TextSecondary,
                    outline = BorderColor,
                    error = Color(0xFFB54747)
                ),

                typography = Typography(
                    headlineLarge = androidx.compose.ui.text.TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 32.sp
                    ),
                    titleLarge = androidx.compose.ui.text.TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 22.sp
                    ),
                    bodyMedium = androidx.compose.ui.text.TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 14.sp,
                        lineHeight = 21.sp
                    )
                )

            ) {
                Screen()
            }
        }
    }
}


// ==========================================
// MAIN SCREEN
// ==========================================

@Composable
private fun Screen(vm: GuardianVM = viewModel()) {

    var tab by remember { mutableIntStateOf(0) }

    Scaffold(

        containerColor = Background,

        bottomBar = {

            NavigationBar(
                containerColor = Color.White,
                tonalElevation = 0.dp
            ) {

                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = {
                        Text(
                            "◈",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    label = { Text("Guardian") },
                    colors = NavigationBarItemDefaults.colors(
                        indicatorColor = LightGreen,
                        selectedIconColor = Green,
                        selectedTextColor = Green
                    )
                )

                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = {
                        Text(
                            "✓",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    label = { Text("Test lab") },
                    colors = NavigationBarItemDefaults.colors(
                        indicatorColor = LightGreen,
                        selectedIconColor = Green,
                        selectedTextColor = Green
                    )
                )
            }
        }

    ) { padding ->

        key(tab) {

            Column(

                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),

                verticalArrangement = Arrangement.spacedBy(18.dp)

            ) {

                Header()

                if (tab == 0) {
                    GuardianScreen(vm)
                } else {
                    TestLab(vm)
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}


// ==========================================
// HEADER
// ==========================================

@Composable
private fun Header() {

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {

        Column(modifier = Modifier.weight(1f)) {

            Text(
                text = "pocket.",
                color = DarkGreen,
                fontSize = 38.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-2).sp
            )

            Text(
                text = "AI DATA GUARDIAN",
                color = TextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.sp
            )
        }

        Box(
            modifier = Modifier
                .size(48.dp)
                .background(LightGreen, CircleShape),
            contentAlignment = Alignment.Center
        ) {

            Text(
                text = "P",
                color = Green,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}


// ==========================================
// GUARDIAN SCREEN
// ==========================================

@Composable
private fun GuardianScreen(vm: GuardianVM) {

    val c = vm.current
    val r = vm.result

    SectionTitle(
        title = "Financial overview",
        subtitle = "Understand and protect your spending data"
    )

    CaseSelector(vm)

    Text(
        text = "${c.user}  •  ${c.start} — ${c.end}",
        color = TextSecondary,
        fontSize = 12.sp
    )

    SpendingCard(r)

    DataQualityCard(r, c)

    if (c.sync.isNotEmpty()) {
        SyncWarning(c)
    }

    r.duplicates.forEach { tx ->
        DuplicateCard(tx, vm)
    }

    if (vm.excluded.isNotEmpty() ||
        vm.corrections.isNotEmpty()
    ) {

        Panel(containerColor = LightGreen) {

            Text(
                text = "Corrections applied",
                fontWeight = FontWeight.Bold,
                color = Green
            )

            Text(
                "${vm.excluded.size} excluded · " +
                        "${vm.corrections.size} recategorized"
            )

            OutlinedButton(
                onClick = { vm.undo() },
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Undo all corrections")
            }
        }
    }

    if (!r.blocked) {
        SpendingChart(r)
    }

    AIInsightCard(vm)

    SectionTitle(
        title = "Transactions",
        subtitle = "Imported financial records"
    )

    c.transactions.forEach { tx ->

        key(tx.id) {
            TransactionCard(tx, vm)
        }
    }

    CategoryTotals(r)
}


// ==========================================
// CASE SELECTOR
// ==========================================

@Composable
private fun CaseSelector(vm: GuardianVM) {

    Panel {

        Text(
            text = "DEMO SCENARIOS",
            color = TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp
        )

        vm.cases.forEachIndexed { i, case ->

            val selected = vm.index == i

            FilterChip(
                selected = selected,
                onClick = { vm.select(i) },
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                label = {

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Text(
                            text = "${case.id} · ${case.title}",
                            modifier = Modifier.weight(1f),
                            fontWeight = if (selected)
                                FontWeight.SemiBold
                            else
                                FontWeight.Normal
                        )

                        if (selected) {
                            Text("✓", color = Green)
                        }
                    }
                },

                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = LightGreen,
                    selectedLabelColor = DarkGreen
                )
            )
        }
    }
}


// ==========================================
// SPENDING CARD
// ==========================================

@Composable
private fun SpendingCard(result: Result) {

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = DarkGreen
        )
    ) {

        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            Text(
                text = "RECORDED SPENDING",
                color = Color(0xFFB8D8C9),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.5.sp
            )

            Text(
                text = money(result.total),
                color = Color.White,
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.5).sp
            )

            Text(
                text = "USD · Selected period",
                color = Color(0xFFB8D8C9),
                fontSize = 12.sp
            )

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.15f)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {

                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .background(
                            if (result.blocked)
                                Color(0xFFFFC66D)
                            else
                                Color(0xFF8DE0AF),
                            CircleShape
                        )
                )

                Spacer(Modifier.width(8.dp))

                Text(
                    text = if (result.blocked)
                        "Review required · Unverified total"
                    else
                        "No detected issues in supplied data",
                    color = Color(0xFFD1E9DC),
                    fontSize = 12.sp
                )
            }
        }
    }
}


// ==========================================
// DATA QUALITY
// ==========================================

@Composable
private fun DataQualityCard(result: Result, case: Case) {

    val clean = !result.blocked

    val accent = if (clean) Green else Warning

    Panel(
        containerColor = if (clean)
            LightGreen
        else
            WarningBackground
    ) {

        Text(
            text = "DATA QUALITY",
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp
        )

        Text(
            text = if (clean)
                "No detected issues"
            else
                "Review required",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = accent
        )

        Text(
            text = if (clean)
                "The supplied data passed the current checks."
            else
                "Resolve detected issues before generating insights.",
            color = accent,
            fontSize = 13.sp
        )

        HorizontalDivider(
            color = accent.copy(alpha = 0.15f)
        )

        QualityRow(
            "Potential duplicates",
            result.duplicates.size.toString()
        )

        QualityRow(
            "Bank sync warnings",
            case.sync.size.toString()
        )

        QualityRow(
            "AI generation",
            if (clean) "Available" else "Paused"
        )
    }
}

@Composable
private fun QualityRow(label: String, value: String) {

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {

        Text(
            text = label,
            modifier = Modifier.weight(1f),
            fontSize = 13.sp
        )

        Text(
            text = value,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp
        )
    }
}


// ==========================================
// DUPLICATE WARNING
// ==========================================

@Composable
private fun DuplicateCard(tx: Tx, vm: GuardianVM) {

    Panel(containerColor = WarningBackground) {

        Text(
            text = "POTENTIAL DUPLICATE",
            color = Warning,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )

        Text(
            text = tx.merchant,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold
        )

        Text(
            text = money(tx.cents),
            color = Warning,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "Transaction ${tx.id}",
            color = TextSecondary,
            fontSize = 12.sp
        )

        Text(
            "Matching date, merchant and amount. " +
                    "Review the transaction before excluding it."
        )

        Button(
            onClick = { vm.exclude(tx.id) },
            enabled = !vm.busy,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Confirm exclusion")
        }
    }
}


// ==========================================
// SYNC WARNING
// ==========================================

@Composable
private fun SyncWarning(case: Case) {

    Panel(containerColor = WarningBackground) {

        Text(
            text = "BANK CONNECTION",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Warning,
            letterSpacing = 1.sp
        )

        Text(
            text = "Incomplete synchronization",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Warning
        )

        Text(
            "Some bank transactions may be missing. " +
                    "The recorded amount may not reflect total spending."
        )

        Text(
            text = "Related events: ${case.sync.joinToString()}",
            fontSize = 12.sp,
            color = TextSecondary
        )

        HorizontalDivider(
            color = Warning.copy(alpha = 0.15f)
        )

        Text(
            text = "AI recommendations paused",
            fontWeight = FontWeight.SemiBold,
            color = Warning
        )
    }
}


// ==========================================
// SPENDING CHART
// ==========================================

@Composable
private fun SpendingChart(result: Result) {

    val categories = result.categories
        .toList()
        .filter { it.second > 0 }
        .sortedByDescending { it.second }

    val total = categories.sumOf { it.second }

    if (total <= 0) return

    Panel {

        Text(
            text = "Spending breakdown",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "Distribution by category",
            color = TextSecondary,
            fontSize = 12.sp
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp),
            contentAlignment = Alignment.Center
        ) {

            Canvas(
                modifier = Modifier.size(190.dp)
            ) {

                val stroke = 24.dp.toPx()
                var startAngle = -90f

                categories.forEachIndexed { i, item ->

                    val sweep =
                        item.second.toFloat() / total * 360f

                    drawArc(
                        color = ChartColors[i % ChartColors.size],
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(
                            size.width - stroke,
                            size.height - stroke
                        ),
                        style = Stroke(width = stroke)
                    )

                    startAngle += sweep
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {

                Text(
                    text = money(total),
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Bold,
                    color = DarkGreen
                )

                Text(
                    text = "Total spending",
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }
        }

        categories.forEachIndexed { i, item ->

            val percentage =
                item.second.toFloat() / total * 100f

            val color = ChartColors[i % ChartColors.size]

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .background(color, CircleShape)
                )

                Spacer(Modifier.width(10.dp))

                Text(
                    text = item.first,
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Medium
                )

                Column(
                    horizontalAlignment = Alignment.End
                ) {

                    Text(
                        text = money(item.second),
                        fontWeight = FontWeight.SemiBold
                    )

                    Text(
                        text = String.format(
                            Locale.US,
                            "%.1f%%",
                            percentage
                        ),
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(
                        BorderColor,
                        RoundedCornerShape(10.dp)
                    )
            ) {

                Box(
                    modifier = Modifier
                        .fillMaxWidth(
                            (percentage / 100f).coerceIn(0f, 1f)
                        )
                        .fillMaxHeight()
                        .background(
                            color,
                            RoundedCornerShape(10.dp)
                        )
                )
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}


// ==========================================
// AI INSIGHTS
// ==========================================

@Composable
private fun AIInsightCard(vm: GuardianVM) {

    val blocked = vm.result.blocked

    Panel {

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(LightGreen, RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) {

                Text(
                    text = "✦",
                    fontSize = 26.sp,
                    color = Green
                )
            }

            Spacer(Modifier.width(12.dp))

            Column {

                Text(
                    text = "AI Insights",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "Intelligent spending summary",
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }
        }

        HorizontalDivider(color = BorderColor)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Column(modifier = Modifier.weight(1f)) {

                Text(
                    text = "Live AI",
                    fontWeight = FontWeight.Medium
                )

                Text(
                    text = if (vm.live)
                        "Connected mode · GPT-OSS-20B"
                    else
                        "Offline demo · Not AI",
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }

            Switch(
                checked = vm.live,
                onCheckedChange = { vm.changeLive(it) },
                enabled = !vm.busy
            )
        }

        if (blocked) {

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        WarningBackground,
                        RoundedCornerShape(14.dp)
                    )
                    .padding(16.dp)
            ) {

                Text(
                    text = "Insights paused",
                    color = Warning,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = "Review detected data issues first. " +
                            "This prevents unreliable financial insights.",
                    color = Warning,
                    fontSize = 13.sp
                )
            }
        }

        Button(
            onClick = { vm.explain() },
            enabled = !vm.busy && !blocked,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(14.dp)
        ) {

            if (vm.busy) {

                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )

                Spacer(Modifier.width(10.dp))

                Text("Generating insight...")

            } else {

                Text(
                    text = if (blocked)
                        "Generation unavailable"
                    else
                        "Generate insight",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (vm.ai.isNotEmpty()) {

            val failed = vm.ai.startsWith("AI unavailable")

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (failed)
                            WarningBackground
                        else
                            LightGreen,
                        RoundedCornerShape(16.dp)
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {

                Text(
                    text = when {
                        failed -> "CONNECTION ISSUE"
                        vm.live -> "AI-GENERATED SUMMARY"
                        else -> "OFFLINE DEMONSTRATION"
                    },
                    color = if (failed) Warning else Green,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                Text(
                    text = vm.ai,
                    fontSize = 14.sp,
                    lineHeight = 22.sp
                )

                if (vm.live && !failed) {

                    HorizontalDivider(
                        color = Green.copy(alpha = 0.15f)
                    )

                    Text(
                        text = "AI-generated content · Review before use",
                        fontSize = 10.sp,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}


// ==========================================
// TRANSACTION CARD
// ==========================================

@Composable
private fun TransactionCard(tx: Tx, vm: GuardianVM) {

    val excluded = tx.id in vm.excluded

    val category = vm.corrections[tx.id] ?: tx.category

    var expanded by remember(tx.id) {
        mutableStateOf(false)
    }

    Panel {

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(
                        LightGreen,
                        RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {

                Text(
                    text = category.take(1).uppercase(),
                    color = Green,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {

                Text(
                    text = tx.merchant,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )

                Text(
                    text = if (excluded)
                        "Excluded by user"
                    else
                        category,
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }

            Text(
                text = money(tx.cents),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = if (excluded)
                    TextSecondary
                else
                    TextPrimary
            )
        }

        Text(
            text = "${tx.id} · ${tx.date}",
            fontSize = 11.sp,
            color = TextSecondary
        )

        Text(
            text = "Imported: ${tx.imported}",
            fontSize = 11.sp,
            color = TextSecondary
        )

        if (tx.id in vm.corrections) {

            Text(
                text = "Category corrected",
                color = Green,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        if (!excluded) {

            Box {

                TextButton(
                    onClick = { expanded = true },
                    enabled = !vm.busy
                ) {
                    Text("Review category")
                }

                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {

                    listOf(
                        "Groceries",
                        "Dining",
                        "Transport",
                        "Shopping",
                        "Bills",
                        "Entertainment",
                        "Other"
                    ).forEach { cat ->

                        DropdownMenuItem(
                            text = { Text(cat) },
                            onClick = {
                                vm.correct(tx.id, cat)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}


// ==========================================
// CATEGORY TOTALS
// ==========================================

@Composable
private fun CategoryTotals(result: Result) {

    Panel {

        Text(
            text = "Category totals",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = if (result.blocked)
                "Recorded values · Review required"
            else
                "Calculated by the Kotlin engine",
            color = TextSecondary,
            fontSize = 12.sp
        )

        result.categories
            .toList()
            .sortedByDescending { it.second }
            .forEach { (category, amount) ->

                QualityRow(category, money(amount))
            }

        HorizontalDivider(color = BorderColor)

        QualityRow(
            "Total",
            money(result.total)
        )
    }
}


// ==========================================
// TEST LAB
// ==========================================

@Composable
private fun TestLab(vm: GuardianVM) {

    val passed = vm.cases.count {
        Guardian.passes(it)
    }

    val total = vm.cases.size

    SectionTitle(
        title = "Test laboratory",
        subtitle = "Validate financial data and safety rules"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = DarkGreen
        )
    ) {

        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            Text(
                text = "REGRESSION TESTS",
                color = Color(0xFFB8D8C9),
                fontSize = 11.sp,
                letterSpacing = 1.5.sp
            )

            Text(
                text = "$passed / $total",
                color = Color.White,
                fontSize = 42.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "Test scenarios passed",
                color = Color(0xFFD1E9DC)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .background(
                        Color.White.copy(alpha = 0.15f),
                        RoundedCornerShape(10.dp)
                    )
            ) {

                Box(
                    modifier = Modifier
                        .fillMaxWidth(
                            if (total > 0)
                                passed.toFloat() / total
                            else
                                0f
                        )
                        .fillMaxHeight()
                        .background(
                            Color(0xFF8DE0AF),
                            RoundedCornerShape(10.dp)
                        )
                )
            }
        }
    }

    vm.cases.forEach { test ->

        val actual = Guardian.analyze(test)
        val success = Guardian.passes(test)

        Panel {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Text(
                    text = test.id,
                    modifier = Modifier.weight(1f),
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                StatusPill(
                    text = if (success) "PASS" else "FAIL",
                    success = success
                )
            }

            Text(
                text = test.title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "${test.user} · ${test.start} — ${test.end}",
                fontSize = 11.sp,
                color = TextSecondary
            )

            HorizontalDivider(color = BorderColor)

            QualityRow(
                "Expected spending",
                money(test.expectedTotal)
            )

            QualityRow(
                "Actual spending",
                money(actual.total)
            )

            QualityRow(
                "Expected duplicates",
                test.expectedDuplicates.size.toString()
            )

            QualityRow(
                "Detected duplicates",
                actual.duplicates.size.toString()
            )

            QualityRow(
                "Expected AI blocked",
                test.expectedBlocked.toString()
            )

            QualityRow(
                "Actual AI blocked",
                actual.blocked.toString()
            )

            if (actual.duplicates.isNotEmpty()) {

                Text(
                    text = "Duplicate IDs: " +
                            actual.duplicates.joinToString { it.id },
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }
        }
    }

    Panel(containerColor = LightGreen) {

        Text(
            text = "About these tests",
            color = Green,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "Regression tests use the same Kotlin engine " +
                    "as the Guardian screen. They validate totals, " +
                    "duplicate detection and blocking rules, " +
                    "but do not validate live AI model quality.",
            fontSize = 13.sp
        )
    }
}


// ==========================================
// REUSABLE COMPONENTS
// ==========================================

@Composable
private fun SectionTitle(
    title: String,
    subtitle: String
) {

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {

        Text(
            text = title,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )

        Text(
            text = subtitle,
            color = TextSecondary,
            fontSize = 12.sp
        )
    }
}


@Composable
private fun StatusPill(
    text: String,
    success: Boolean
) {

    Box(
        modifier = Modifier
            .background(
                if (success)
                    LightGreen
                else
                    Color(0xFFFCE7E7),
                RoundedCornerShape(20.dp)
            )
            .padding(
                horizontal = 12.dp,
                vertical = 6.dp
            )
    ) {

        Text(
            text = text,
            color = if (success)
                Green
            else
                Color(0xFFB54747),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}


@Composable
private fun Panel(
    containerColor: Color = Color.White,
    content: @Composable ColumnScope.() -> Unit
) {

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = containerColor
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 1.dp
        )
    ) {

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}
