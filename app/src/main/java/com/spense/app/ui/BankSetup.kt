package com.spense.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spense.app.data.BankSettings
import com.spense.app.data.DecimalMode
import com.spense.app.data.EntryKind
import com.spense.app.data.ParserRules
import com.spense.app.data.SmsParser
import com.spense.app.data.normalizeSender
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankSetup(
    settings: BankSettings,
    smsAllowed: Boolean,
    notificationsAllowed: Boolean,
    importing: Boolean,
    onSmsPermission: () -> Unit,
    onNotificationPermission: () -> Unit,
    onAppSettings: () -> Unit,
    loadSenders: suspend () -> List<String>,
    onSave: (BankSettings) -> Unit,
    onImport: () -> Unit,
    onReparse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var sender by rememberSaveable(settings.sender) { mutableStateOf(settings.sender) }
    var currency by rememberSaveable(settings.currency) { mutableStateOf(settings.currency) }
    var incomeWords by rememberSaveable(settings.rules.incomeWords) { mutableStateOf(settings.rules.incomeWords) }
    var expenseWords by rememberSaveable(settings.rules.expenseWords) { mutableStateOf(settings.rules.expenseWords) }
    var amountPattern by rememberSaveable(settings.rules.amountPattern) { mutableStateOf(settings.rules.amountPattern) }
    var balancePattern by rememberSaveable(settings.rules.balancePattern) { mutableStateOf(settings.rules.balancePattern) }
    var decimalMode by rememberSaveable(settings.rules.decimalMode) { mutableStateOf(settings.rules.decimalMode) }
    var sample by rememberSaveable { mutableStateOf("") }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pickerOpen by remember { mutableStateOf(false) }
    val rules = ParserRules(incomeWords, expenseWords, amountPattern, balancePattern, decimalMode)
    val validation = SmsParser.validateRules(rules)
    val preview = remember(sample, rules) { if (sample.isNotBlank() && validation == null) SmsParser.parse(sample, rules) else null }
    Column(modifier.verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        Brand()
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (settings.configured) "Your bank,\nyour rules." else "A little clarity.\nEvery transaction.",
                fontFamily = FontFamily.Serif, fontSize = 35.sp, lineHeight = 38.sp, fontWeight = FontWeight.Medium)
            Text("Turn your bank's text messages into a personal money log. Add the why, and keep the whole picture.", color = Muted)
        }
        Surface(color = Lime, shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("YOUR MESSAGES STAY WITH YOU", fontSize = 10.sp, letterSpacing = 1.2.sp, color = Forest, fontWeight = FontWeight.Bold)
                Text("Spense reads Android SMS with your permission. Google Messages stays your messaging app. No bank login, internet access, or cloud upload.", color = Forest, style = MaterialTheme.typography.bodyMedium)
                Text("RCS chats and app notifications are not available through SMS access.", color = Forest, style = MaterialTheme.typography.bodySmall)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StepTitle("01", "Connect your bank sender")
            OutlinedTextField(value = sender, onValueChange = { sender = it.take(80); error = null },
                label = { Text("Bank SMS sender") }, placeholder = { Text("e.g. MYBANK or +123456789") },
                supportingText = { Text("Use the number or sender code shown in the SMS conversation, not your saved contact name or account number.") },
                singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = { if (smsAllowed) pickerOpen = true else onSmsPermission() }, shape = CircleShape) {
                Text(if (smsAllowed) "Choose from SMS inbox" else "Allow SMS to choose from inbox")
            }
            OutlinedTextField(value = currency, onValueChange = { currency = it.take(8); error = null },
                label = { Text("Currency label") }, placeholder = { Text("USD, EUR, IRR...") },
                supportingText = { Text("Use the unit your bank reports. Amounts are not converted. The log shows the selected sender and currency.") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            if (settings.configured) Text("Changing sender or currency keeps the previous log. Select it again to see those entries.", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        HorizontalDivider()
        Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
            StepTitle("02", "Make room for the reason")
            PermissionRow("Read and receive SMS", "Save messages only from your chosen bank sender.", smsAllowed, "Allow SMS access", onSmsPermission)
            PermissionRow("Transaction prompts", "A notification asks what each income or expense was for. Reply right there, or add it in the app.", notificationsAllowed, "Enable notifications", onNotificationPermission)
            TextButton(onClick = onAppSettings, contentPadding = PaddingValues(0.dp)) { Text("Open Android app settings") }
        }
        HorizontalDivider()
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StepTitle("03", "Check your bank's format")
            Text("Paste an actual bank SMS to see how it will be logged. You can remove account details first. This preview does not add an entry.", color = Muted, style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(value = sample, onValueChange = { sample = it.take(10000) },
                label = { Text("Sample bank SMS (optional)") }, minLines = 3, maxLines = 7,
                shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            preview?.let { parsed ->
                Surface(color = if (parsed.kind == EntryKind.REVIEW) Peach else Lime, shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(when (parsed.kind) {
                            EntryKind.INCOME -> "Recognized as income"
                            EntryKind.EXPENSE -> "Recognized as an expense"
                            EntryKind.BALANCE -> "Balance update only"
                            EntryKind.IGNORED -> "Not logged as financial activity"
                            EntryKind.REVIEW -> "Will be saved for you to review"
                        }, fontWeight = FontWeight.SemiBold)
                        parsed.amount?.let { Text("Amount: ${currency.uppercase(Locale.ROOT)} ${formatAmount(it)}") }
                        parsed.balance?.let { Text("Balance: ${currency.uppercase(Locale.ROOT)} ${formatAmount(it)}") }
                        parsed.issue?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
                        if (parsed.kind == EntryKind.REVIEW) Text("Customize the format below, or confirm the amount manually after import.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            TextButton(onClick = { advanced = !advanced }, contentPadding = PaddingValues(0.dp)) {
                Text(if (advanced) "Hide format settings" else "Customize bank format")
            }
            AnimatedVisibility(advanced) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Start with the words your bank uses. Separate words or phrases with commas.", style = MaterialTheme.typography.bodySmall, color = Muted)
                    OutlinedTextField(value = incomeWords, onValueChange = { incomeWords = it.take(2000) },
                        label = { Text("Income words") }, minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                    OutlinedTextField(value = expenseWords, onValueChange = { expenseWords = it.take(2000) },
                        label = { Text("Expense words") }, minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                    Text("Number format", fontWeight = FontWeight.Medium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(DecimalMode.AUTO to "Auto", DecimalMode.DOT to "1,234.56", DecimalMode.COMMA to "1.234,56").forEach { (mode, label) ->
                            FilterChip(selected = decimalMode == mode, onClick = { decimalMode = mode }, label = { Text(label) })
                        }
                    }
                    Text("For unusual formats, supply regular expressions. The first capturing group must contain the amount. Leave blank for automatic detection.", style = MaterialTheme.typography.bodySmall, color = Muted)
                    OutlinedTextField(value = amountPattern, onValueChange = { amountPattern = it.take(500) },
                        label = { Text("Transaction amount regex (optional)") },
                        placeholder = { Text("""amount:\s*([\d,.]+)""", fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                    OutlinedTextField(value = balancePattern, onValueChange = { balancePattern = it.take(500) },
                        label = { Text("Balance regex (optional)") },
                        placeholder = { Text("""balance:\s*([\d,.]+)""", fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                }
            }
            (error ?: validation)?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
        Button(onClick = {
            error = when {
                sender.isBlank() || normalizeSender(sender).isBlank() -> "Enter the bank's SMS number or sender code."
                currency.isBlank() -> "Enter the currency shown in your bank messages."
                validation != null -> validation
                else -> null
            }
            if (error == null) onSave(BankSettings(sender.trim(), currency.trim().uppercase(Locale.ROOT), rules))
        }, shape = CircleShape, modifier = Modifier.fillMaxWidth()) {
            Text(if (settings.configured) "Save bank settings" else "Connect bank", modifier = Modifier.padding(vertical = 8.dp))
        }
        if (settings.configured) {
            Card(colors = CardDefaults.cardColors(containerColor = ColorSurface), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("Already have bank messages?", fontFamily = FontFamily.Serif, fontSize = 22.sp)
                    Text("Save any settings changes first, then import older SMS or retry messages waiting for review.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = onImport, enabled = !importing, shape = CircleShape) { Text(if (importing) "Importing..." else "Import SMS history") }
                    TextButton(onClick = onReparse, enabled = !importing) { Text("Retry messages in review") }
                }
            }
        }
        Text("On Redmi / HyperOS: allow Autostart for Spense and set Battery saver to No restrictions if prompts stop arriving. After a force stop, open Spense again and import missed SMS.",
            style = MaterialTheme.typography.bodySmall, color = Muted)
        Spacer(Modifier.size(8.dp))
    }
    if (pickerOpen) {
        var senders by remember { mutableStateOf<List<String>?>(null) }
        var search by rememberSaveable { mutableStateOf("") }
        var pickerError by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(Unit) {
            try { senders = loadSenders() }
            catch (_: Exception) { pickerError = "Could not read the SMS inbox. Check SMS access in Android settings."; senders = emptyList() }
        }
        ModalBottomSheet(onDismissRequest = { pickerOpen = false }, containerColor = Paper) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Choose your bank's sender", fontFamily = FontFamily.Serif, fontSize = 26.sp)
                Text("Recent SMS senders. No contact permission needed.", style = MaterialTheme.typography.bodySmall, color = Muted)
                OutlinedTextField(value = search, onValueChange = { search = it }, placeholder = { Text("Search sender") }, singleLine = true,
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                if (senders == null) CircularProgressIndicator(Modifier.padding(20.dp))
                else if (senders!!.isEmpty()) Text(pickerError ?: "No SMS senders found. You can enter the bank sender manually.", Modifier.padding(vertical = 24.dp))
                else LazyColumn(Modifier.heightIn(max = 400.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
                    items(senders!!.filter { it.contains(search, true) }) { address ->
                        TextButton(onClick = { sender = address; pickerOpen = false }, modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 15.dp, horizontal = 8.dp)) {
                            Text(address, modifier = Modifier.fillMaxWidth(), color = Ink)
                        }
                    }
                }
            }
        }
    }
}

private val ColorSurface = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.65f)

@Composable
private fun StepTitle(number: String, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(30.dp).background(Lime, CircleShape), contentAlignment = Alignment.Center) {
            Text(number, fontSize = 11.sp, color = Forest, fontWeight = FontWeight.Bold)
        }
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PermissionRow(title: String, description: String, granted: Boolean, action: String, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            if (granted) Icon(Icons.Default.Check, contentDescription = "Allowed", tint = Forest, modifier = Modifier.size(18.dp))
        }
        Text(description, color = Muted, style = MaterialTheme.typography.bodySmall)
        if (!granted) OutlinedButton(onClick = onClick, shape = CircleShape) { Text(action) }
    }
}
