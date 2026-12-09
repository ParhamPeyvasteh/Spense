package com.spense.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spense.app.data.BankEntry
import com.spense.app.data.DecimalMode
import com.spense.app.data.EntryKind
import com.spense.app.data.SmsParser
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryEditor(
    entry: BankEntry,
    onDismiss: () -> Unit,
    onSave: (EntryKind, BigDecimal?, BigDecimal?, String) -> Unit,
) {
    var kind by rememberSaveable(entry.id) { mutableStateOf(entry.kind) }
    var amount by rememberSaveable(entry.id) { mutableStateOf(entry.amount?.toPlainString() ?: "") }
    var balance by rememberSaveable(entry.id) { mutableStateOf(entry.balance?.toPlainString() ?: "") }
    var reason by rememberSaveable(entry.id) { mutableStateOf(entry.reason) }
    var editDetails by rememberSaveable(entry.id) { mutableStateOf(entry.kind == EntryKind.REVIEW) }
    var error by remember { mutableStateOf<String?>(null) }
    val transaction = kind == EntryKind.INCOME || kind == EntryKind.EXPENSE
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Paper) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (entry.kind == EntryKind.REVIEW) "Let's get this right." else if (entry.kind == EntryKind.BALANCE) "A balance checkpoint." else "What was this for?",
                    fontFamily = FontFamily.Serif, fontSize = 29.sp)
                Text("${entry.sender}  /  ${formatDate(entry.receivedAt)}", color = Muted, style = MaterialTheme.typography.bodySmall)
                entry.amount?.let {
                    Text("${entry.currency} ${formatAmount(it)}", fontFamily = FontFamily.Serif, fontSize = 30.sp,
                        color = if (entry.kind == EntryKind.INCOME) Forest else Rust)
                }
            }
            entry.issue?.let {
                Surface(color = Peach, shape = RoundedCornerShape(14.dp)) {
                    Text(it, Modifier.padding(14.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (transaction) {
                OutlinedTextField(value = reason, onValueChange = { reason = it.take(1000); error = null },
                    label = { Text(if (kind == EntryKind.INCOME) "Where did it come from?" else "What did you spend it on?") },
                    placeholder = { Text(if (kind == EntryKind.INCOME) "e.g. Salary, refund, freelance work" else "e.g. Groceries, rent, dinner with friends") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2, maxLines = 5, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    (if (kind == EntryKind.INCOME) listOf("Salary", "Gift", "Refund", "Freelance") else listOf("Groceries", "Food", "Transport", "Bills")).forEach { suggestion ->
                        FilterChip(selected = reason == suggestion, onClick = { reason = suggestion }, label = { Text(suggestion) })
                    }
                }
            }
            TextButton(onClick = { editDetails = !editDetails }) { Text(if (editDetails) "Hide transaction details" else "Correct amount or transaction type") }
            if (editDetails) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf(EntryKind.INCOME to "Income", EntryKind.EXPENSE to "Expense", EntryKind.BALANCE to "Balance", EntryKind.IGNORED to "Ignore").forEach { (value, label) ->
                        FilterChip(selected = kind == value, onClick = { kind = value; error = null }, label = { Text(label) })
                    }
                }
                if (transaction) OutlinedTextField(value = amount, onValueChange = { amount = it.take(40); error = null },
                    label = { Text("Transaction amount (${entry.currency})") }, supportingText = { Text("Enter a positive amount using a dot for decimals, e.g. 1250.50.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                if (kind != EntryKind.IGNORED) OutlinedTextField(value = balance, onValueChange = { balance = it.take(40); error = null },
                    label = { Text("Reported balance (${entry.currency})") }, supportingText = { Text("Optional for transactions. Use a dot for decimals; negative balances are allowed.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                if (kind == EntryKind.IGNORED) Text("This message will be hidden from activity and totals. The original SMS in Google Messages stays untouched.", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            Surface(color = ColorMessageSurface, shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ORIGINAL BANK MESSAGE", color = Muted, fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold)
                    Text(entry.body, style = MaterialTheme.typography.bodyMedium)
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(onClick = {
                // Editor inputs use a fixed decimal dot so existing parsed values round-trip in every locale.
                val parsedAmount = SmsParser.parseNumber(amount, DecimalMode.DOT)
                val parsedBalance = SmsParser.parseNumber(balance, DecimalMode.DOT)
                error = when {
                    kind == EntryKind.REVIEW -> "Choose income, expense, balance, or ignore for this message."
                    transaction && (parsedAmount == null || parsedAmount <= BigDecimal.ZERO) -> "Enter a transaction amount greater than zero."
                    kind != EntryKind.IGNORED && balance.isNotBlank() && parsedBalance == null -> "Enter a valid balance or leave it blank."
                    kind == EntryKind.BALANCE && parsedBalance == null -> "Enter the balance shown in this message."
                    transaction && reason.isBlank() -> "Add a short reason, or choose Later to leave it in your queue."
                    else -> null
                }
                if (error == null) onSave(kind, if (transaction) parsedAmount else null,
                    if (kind == EntryKind.IGNORED) null else parsedBalance, if (transaction) reason.trim() else "")
            }, shape = CircleShape, modifier = Modifier.fillMaxWidth()) {
                Text(if (kind == EntryKind.IGNORED) "Ignore this message" else "Save details", Modifier.padding(vertical = 7.dp))
            }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Later") }
            Spacer(Modifier.size(10.dp))
        }
    }
}

private val ColorMessageSurface = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.7f)
