package com.spense.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spense.app.data.BankEntry
import com.spense.app.data.EntryKind
import com.spense.app.data.LedgerState
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun LedgerScreen(
    state: LedgerState,
    smsAllowed: Boolean,
    notificationsAllowed: Boolean,
    onSetup: () -> Unit,
    onNotifications: () -> Unit,
    onImport: () -> Unit,
    onEdit: (BankEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    var filter by rememberSaveable { mutableStateOf("All") }
    var search by rememberSaveable { mutableStateOf("") }
    val pending = state.entries.count { it.needsAttention }
    val today = LocalDate.now()
    val thisMonth = state.entries.filter { entry ->
        val date = entry.localDate()
        date.year == today.year && date.month == today.month
    }
    val income = thisMonth.filter { it.kind == EntryKind.INCOME }.fold(BigDecimal.ZERO) { acc, item -> acc + (item.amount ?: BigDecimal.ZERO) }
    val expenses = thisMonth.filter { it.kind == EntryKind.EXPENSE }.fold(BigDecimal.ZERO) { acc, item -> acc + (item.amount ?: BigDecimal.ZERO) }
    val balanceEntry = state.entries.firstOrNull { it.balance != null }
    val filtered = state.entries.filter {
        val matchesFilter = when (filter) {
            "To explain" -> it.needsAttention
            "Income" -> it.kind == EntryKind.INCOME
            "Expenses" -> it.kind == EntryKind.EXPENSE
            else -> true
        }
        matchesFilter && (search.isBlank() || it.reason.contains(search, true) || it.body.contains(search, true) || it.amount?.toPlainString()?.contains(search) == true)
    }
    LazyColumn(modifier, contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Brand()
                Spacer(Modifier.weight(1f))
                Surface(color = Lime, shape = CircleShape) {
                    Text("ON YOUR PHONE", Modifier.padding(horizontal = 11.dp, vertical = 7.dp), fontSize = 9.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold, color = Forest)
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("Your money,\nwith context.", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium, fontSize = 34.sp, lineHeight = 37.sp)
                Text("${state.settings.sender}  /  ${state.settings.currency}", color = Muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (!smsAllowed) item {
            ActionNote("SMS access is off", "Enable access so new bank activity can be logged.", "Bank setup", onSetup)
        }
        if (!notificationsAllowed) item {
            ActionNote("Get a prompt for every transaction", "Allow notifications to add reasons without opening Spense.", "Enable prompts", onNotifications)
        }
        if (state.importing) item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Reading your bank messages...", style = MaterialTheme.typography.bodySmall, color = Muted)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Forest), shape = RoundedCornerShape(26.dp)) {
                Column(Modifier.fillMaxWidth().padding(23.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("LAST REPORTED BALANCE", color = Lime, fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text(balanceEntry?.balance?.let(::formatAmount) ?: "Not reported", color = Color.White,
                            fontFamily = FontFamily.Serif, fontSize = if (balanceEntry == null) 28.sp else 35.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (balanceEntry != null) Text(state.settings.currency, color = Lime, fontSize = 13.sp, modifier = Modifier.padding(bottom = 5.dp))
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.16f), modifier = Modifier.padding(vertical = 3.dp))
                    Text(balanceEntry?.let { "From bank SMS on ${formatDate(it.receivedAt)}" }
                        ?: "Your bank's balance will appear when a message includes it.",
                        color = Color(0xFFDBE4DB), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(today.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())).uppercase(),
                    color = Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FlowTotal("Money in", income, "+", Lime, Forest, Modifier.weight(1f))
                    FlowTotal("Money out", expenses, "-", Peach, Rust, Modifier.weight(1f))
                }
                Text("${state.settings.currency} / Recognized transactions this month", style = MaterialTheme.typography.labelSmall, color = Muted)
            }
        }
        if (pending > 0) item {
            Surface(color = Color(0xFFEEEFE5), shape = RoundedCornerShape(18.dp),
                modifier = Modifier.clickable { filter = "To explain"; search = "" }) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                    Box(Modifier.size(38.dp).background(Lime, CircleShape), contentAlignment = Alignment.Center) {
                        Text(pending.toString(), color = Forest, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(if (pending == 1) "One detail to fill in" else "$pending details to fill in", fontWeight = FontWeight.SemiBold)
                        Text("Give your transactions a little context.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.Default.ArrowForward, contentDescription = "Show items needing attention", tint = Forest, modifier = Modifier.size(19.dp))
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Activity", fontSize = 23.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onImport, enabled = !state.importing) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Import SMS")
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "To explain", "Income", "Expenses").forEach { name ->
                    FilterChip(selected = filter == name, onClick = { filter = name }, label = { Text(name) })
                }
            }
            if (state.entries.isNotEmpty()) OutlinedTextField(value = search, onValueChange = { search = it },
                placeholder = { Text("Search reasons or messages") }, singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        if (filtered.isEmpty()) item {
            Surface(color = Color.White.copy(alpha = 0.65f), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (state.entries.isEmpty()) "A fresh start for your finances." else "Nothing here. A little breathing room.",
                        fontFamily = FontFamily.Serif, fontSize = 22.sp)
                    Text(if (state.entries.isEmpty()) "Import your existing bank SMS, or wait for the next one. Every income and expense will have a place here."
                        else "Try another filter or a different search.", color = Muted, style = MaterialTheme.typography.bodyMedium)
                    if (state.entries.isEmpty()) Button(onClick = onImport, enabled = !state.importing, shape = CircleShape) { Text("Import bank messages") }
                }
            }
        }
        filtered.groupBy { it.localDate() }.forEach { (date, entries) ->
            item(key = "date-$date") {
                Text(when (date) {
                    today -> "TODAY"
                    today.minusDays(1) -> "YESTERDAY"
                    else -> date.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault())).uppercase()
                }, color = Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
            }
            items(entries, key = { it.id }) { entry -> EntryRow(entry) { onEdit(entry) } }
        }
        item { Text("Private by design. Your messages stay on this device.", style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.padding(top = 10.dp)) }
    }
}

@Composable
fun Brand() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.size(31.dp).background(Forest, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
            Text("s", color = Lime, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 26.sp)
        }
        Text("spense", fontWeight = FontWeight.Bold, fontSize = 23.sp, letterSpacing = (-0.6).sp, color = Forest)
    }
}

@Composable
private fun FlowTotal(label: String, amount: BigDecimal, sign: String, background: Color, foreground: Color, modifier: Modifier) {
    Surface(color = background, shape = RoundedCornerShape(20.dp), modifier = modifier) {
        Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(sign, fontSize = 20.sp, color = foreground)
                Text(label, color = foreground, style = MaterialTheme.typography.labelMedium)
            }
            Text(formatAmount(amount), color = foreground, fontSize = 23.sp, fontFamily = FontFamily.Serif,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EntryRow(entry: BankEntry, onClick: () -> Unit) {
    val tint = when (entry.kind) { EntryKind.INCOME -> Forest; EntryKind.EXPENSE -> Rust; else -> Muted }
    val background = when (entry.kind) { EntryKind.INCOME -> Lime; EntryKind.EXPENSE -> Peach; else -> Line }
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(45.dp).background(background, RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
            Text(when (entry.kind) { EntryKind.INCOME -> "+"; EntryKind.EXPENSE -> "-"; EntryKind.BALANCE -> "="; else -> "?" },
                color = tint, fontSize = 25.sp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(entry.reason.ifBlank { when (entry.kind) {
                EntryKind.INCOME -> "Income received"
                EntryKind.EXPENSE -> "Expense recorded"
                EntryKind.BALANCE -> "Balance update"
                else -> "Check bank message"
            } }, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(when {
                entry.kind == EntryKind.REVIEW -> "Tap to confirm amount and type"
                entry.isTransaction && entry.reason.isBlank() -> "What was this for?"
                else -> Instant.ofEpochMilli(entry.receivedAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
            }, color = if (entry.needsAttention) Rust else Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(entry.amount?.let { (if (entry.kind == EntryKind.INCOME) "+" else "-") + formatAmount(it) }
                ?: entry.balance?.let(::formatAmount) ?: "Review", color = tint, fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp, maxLines = 1)
            if (entry.needsAttention) Text("ADD DETAILS", color = Rust, fontSize = 8.sp, letterSpacing = 0.7.sp)
        }
    }
}

@Composable
fun ActionNote(title: String, body: String, action: String, onClick: () -> Unit) {
    Surface(color = Peach.copy(alpha = 0.7f), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(body, color = Muted, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onClick, contentPadding = PaddingValues(0.dp)) { Text(action, color = Rust) }
        }
    }
}

fun formatAmount(amount: BigDecimal): String = NumberFormat.getNumberInstance().apply {
    maximumFractionDigits = maxOf(2, amount.scale().coerceAtMost(8))
    minimumFractionDigits = if (amount.stripTrailingZeros().scale() > 0) 2 else 0
}.format(amount)

fun formatDate(timestamp: Long): String = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.getDefault()))

private fun BankEntry.localDate(): LocalDate = Instant.ofEpochMilli(receivedAt).atZone(ZoneId.systemDefault()).toLocalDate()
