package com.tokdoi.exter.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.MoreVert
import com.tokdoi.exter.data.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// --- Upgraded Data Models ---
data class CycleStat(val cycleName: String, val timestamp: Long, val spend: Double, val earned: Double, val collected: Double, val unclaimed: Double)

data class CardRewardStats(
    val rule: RewardRule, val thisMonthEarned: Double, val lifetimeEarned: Double, val lifetimeCollected: Double,
    val unclaimed: Double, val cycleSpend: Double, val cycleProgress: Float, val billedAmount: Double = 0.0,
    val unbilledAmount: Double = 0.0, val statementDateStr: String = "", val dueDateStr: String = "", val daysUntilDue: Int = 0,
    val history: List<CycleStat> = emptyList(),
    val currentCycleEarned: Double = 0.0, val currentCycleCollected: Double = 0.0, val currentCycleUnclaimed: Double = 0.0
)

data class OptimizerResult(val rule: RewardRule, val projectedCashback: Double, val reason: String)
data class CollectAction(val amount: Double, val cardName: String, val ruleId: String, val cycleName: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RewardsScreen(
    rewardRules: List<RewardRule>,
    transactions: List<Transaction>,
    accounts: List<Account>,
    onAddRuleClick: () -> Unit,
    onEditRule: (RewardRule) -> Unit,
    onDeleteRule: (RewardRule) -> Unit,
    onCollectCashback: (Double, String, String, String, String) -> Unit
){
    val isPrivate = LocalPrivacyMode.current
    val currentCal = Calendar.getInstance()
    val dateFormat = SimpleDateFormat("dd MMM", Locale.getDefault())
    val monthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    var collectAction by remember { mutableStateOf<CollectAction?>(null) }
    var showOptimizerDialog by remember { mutableStateOf(false) }
    var showLedgerDialog by remember { mutableStateOf<CardRewardStats?>(null) }

    // --- Core Reward Engine Math ---
    val cardStatsList = rewardRules.map { rule ->
        val cardExpenses = transactions.filter { it.paymentModeId == rule.id && it.type == TransactionType.EXPENSE }
        val eligibleExpenses = if (rule.requiredCategory.isNotBlank()) cardExpenses.filter { it.category.contains(rule.requiredCategory, ignoreCase = true) } else cardExpenses

        // Establish the "Current" Calendar boundary, applying the Credit Card Statement Shift
        val currentCycleCal = Calendar.getInstance()
        if (rule.isCreditCard && currentCycleCal.get(Calendar.DAY_OF_MONTH) > rule.statementDate) {
            currentCycleCal.add(Calendar.MONTH, 1)
        }
        val currentMonthAdjusted = currentCycleCal.get(Calendar.MONTH)
        val currentYearAdjusted = currentCycleCal.get(Calendar.YEAR)

        val cycleGroups = eligibleExpenses.groupBy { tx ->
            val txCal = Calendar.getInstance().apply { timeInMillis = tx.timestamp }

            // Shift the transaction into the next billing cycle if it occurred after the statement date
            if (rule.isCreditCard && txCal.get(Calendar.DAY_OF_MONTH) > rule.statementDate) {
                txCal.add(Calendar.MONTH, 1)
            }

            val m = monthNames[txCal.get(Calendar.MONTH)]
            val y = txCal.get(Calendar.YEAR)
            val suffix = if (rule.isCreditCard) " Bill" else ""

            when (rule.limitCycle) {
                LimitCycle.MONTHLY -> "$m $y$suffix"
                LimitCycle.QUARTERLY -> "Q${(txCal.get(Calendar.MONTH) / 3) + 1} $y$suffix"
                LimitCycle.UNLIMITED -> "$m $y$suffix"
            }
        }

        val allCollections = transactions.filter { it.paymentModeId == rule.id && it.type == TransactionType.INCOME }

        val tempCycleStats = cycleGroups.map { (cycleName, txList) ->
            val spend = txList.sumOf { it.amount }
            val rawReward = spend * rule.cashbackRate
            val earned = if (rule.limitAmount > 0) rawReward.coerceAtMost(rule.limitAmount) else rawReward
            val collectedSpecifically = allCollections.filter { it.category.contains("($cycleName)") }.sumOf { it.amount }
            val unclaimed = (earned - collectedSpecifically).coerceAtLeast(0.0)

            CycleStat(cycleName, txList.first().timestamp, spend, earned, collectedSpecifically, unclaimed)
        }.sortedBy { it.timestamp }

        // Legacy Collection Math
        var legacyCollected = allCollections.filter { !it.category.contains("(") }.sumOf { it.amount }

        val finalCycleStats = tempCycleStats.map { stat ->
            var col = stat.collected
            var unc = stat.unclaimed
            if (legacyCollected > 0 && unc > 0) {
                val applied = legacyCollected.coerceAtMost(unc)
                col += applied
                unc -= applied
                legacyCollected -= applied
            }
            CycleStat(stat.cycleName, stat.timestamp, stat.spend, stat.earned, col, unc)
        }.sortedByDescending { it.timestamp }

        val totalEarnedLifetime = finalCycleStats.sumOf { it.earned }
        val lifetimeCollected = allCollections.sumOf { it.amount }
        val unclaimed = (totalEarnedLifetime - lifetimeCollected).coerceAtLeast(0.0)

        // Find precise cycle metrics using the shifted cycle calculations
        val currentCycleKey = when (rule.limitCycle) {
            LimitCycle.MONTHLY -> "${monthNames[currentMonthAdjusted]} $currentYearAdjusted${if (rule.isCreditCard) " Bill" else ""}"
            LimitCycle.QUARTERLY -> "Q${(currentMonthAdjusted / 3) + 1} $currentYearAdjusted${if (rule.isCreditCard) " Bill" else ""}"
            LimitCycle.UNLIMITED -> "${monthNames[currentMonthAdjusted]} $currentYearAdjusted${if (rule.isCreditCard) " Bill" else ""}"
        }

        val currentCycleStat = finalCycleStats.find { it.cycleName == currentCycleKey }
        val currentCycleEarned = currentCycleStat?.earned ?: 0.0
        val currentCycleCollected = currentCycleStat?.collected ?: 0.0
        val currentCycleUnclaimed = currentCycleStat?.unclaimed ?: 0.0
        val currentCycleSpend = currentCycleStat?.spend ?: 0.0

        val thisMonthSpend = eligibleExpenses.filter {
            val c = Calendar.getInstance().apply { timeInMillis = it.timestamp }
            if (rule.isCreditCard && c.get(Calendar.DAY_OF_MONTH) > rule.statementDate) {
                c.add(Calendar.MONTH, 1)
            }
            c.get(Calendar.YEAR) == currentYearAdjusted && c.get(Calendar.MONTH) == currentMonthAdjusted
        }.sumOf { it.amount }

        val thisMonthRaw = thisMonthSpend * rule.cashbackRate
        val thisMonthEarned = if (rule.limitCycle == LimitCycle.MONTHLY && rule.limitAmount > 0) thisMonthRaw.coerceAtMost(rule.limitAmount) else thisMonthRaw

        val progress = if (rule.limitAmount > 0) (currentCycleEarned / rule.limitAmount).toFloat().coerceIn(0f, 1f) else 0f

        var billedAmt = 0.0; var unbilledAmt = 0.0; var sDateStr = ""; var dDateStr = ""; var daysLeft = 0
        if (rule.isCreditCard) {
            val statementCal = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, rule.statementDate); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0) }
            if (statementCal.timeInMillis > currentCal.timeInMillis) statementCal.add(Calendar.MONTH, -1)
            val lastStatementMillis = statementCal.timeInMillis
            val previousStatementMillis = (statementCal.clone() as Calendar).apply { add(Calendar.MONTH, -1) }.timeInMillis
            val dueDateCal = (statementCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, rule.dueDateOffset) }

            sDateStr = dateFormat.format(statementCal.time)
            dDateStr = dateFormat.format(dueDateCal.time)
            daysLeft = ((dueDateCal.timeInMillis - currentCal.timeInMillis) / (1000 * 60 * 60 * 24)).toInt()

            billedAmt = cardExpenses.filter { it.timestamp in previousStatementMillis until lastStatementMillis }.sumOf { it.amount }
            unbilledAmt = cardExpenses.filter { it.timestamp >= lastStatementMillis }.sumOf { it.amount }
        }

        CardRewardStats(rule, thisMonthEarned, totalEarnedLifetime, lifetimeCollected, unclaimed, currentCycleSpend, progress, billedAmt, unbilledAmt, sDateStr, dDateStr, daysLeft, finalCycleStats, currentCycleEarned, currentCycleCollected, currentCycleUnclaimed)
    }

    val globalThisMonth = cardStatsList.sumOf { it.thisMonthEarned }
    val globalLifetime = cardStatsList.sumOf { it.lifetimeEarned }
    val globalUnclaimed = cardStatsList.sumOf { it.unclaimed }
    val eligibleDepositAccounts = accounts.filter { it.type != AccountType.FRIEND }

    Column(modifier = Modifier.fillMaxSize()) {
        Card(modifier = Modifier.fillMaxWidth().padding(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Cashback & Rewards", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer)
                    Row {
                        IconButton(onClick = { showOptimizerDialog = true }) { Icon(Icons.Default.ShoppingCart, contentDescription = "Card Optimizer", tint = MaterialTheme.colorScheme.onTertiaryContainer) }
                        IconButton(onClick = onAddRuleClick) { Icon(Icons.Default.Add, contentDescription = "Add Card", tint = MaterialTheme.colorScheme.onTertiaryContainer) }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        // Updated wording to reflect the dynamic billing cycles
                        Text("Current Cycle Yield", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f))
                        Text(formatAmt(globalThisMonth, isPrivate), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Ready to Collect", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f))
                        Text(formatAmt(globalUnclaimed, isPrivate), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.15f))
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Lifetime Earned", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f))
                    Text(formatAmt(globalLifetime, isPrivate), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer)
                }
            }
        }

        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 80.dp)) {
            items(cardStatsList) { stat ->
                val rule = stat.rule
                val hasLifetimeUnclaimed = stat.unclaimed > 0.0

                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp).fillMaxWidth()) {

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.cardName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("Rate: ${rule.cashbackRate * 100}% ${if (rule.requiredCategory.isNotBlank()) "on ${rule.requiredCategory}" else ""}", style = MaterialTheme.typography.bodySmall)
                            }

                            var expandedMenu by remember { mutableStateOf(false) }
                            Box {
                                IconButton(onClick = { expandedMenu = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Card Options")
                                }
                                DropdownMenu(expanded = expandedMenu, onDismissRequest = { expandedMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Edit Card") },
                                        onClick = { onEditRule(rule); expandedMenu = false }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete Card", color = MaterialTheme.colorScheme.error) },
                                        onClick = { onDeleteRule(rule); expandedMenu = false }
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(formatAmt(stat.currentCycleUnclaimed, isPrivate), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = if (stat.currentCycleUnclaimed > 0) Color(0xFF2E7D32) else Color.Gray)
                                Text("Available", style = MaterialTheme.typography.labelSmall, color = if (stat.currentCycleUnclaimed > 0) Color(0xFF2E7D32) else Color.Gray)

                                Spacer(modifier = Modifier.height(4.dp))

                                Text(formatAmt(stat.currentCycleCollected, isPrivate), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text("Collected", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }

                        if (rule.limitAmount > 0) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(progress = { stat.cycleProgress }, modifier = Modifier.fillMaxWidth().height(6.dp), color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                            Spacer(modifier = Modifier.height(4.dp))

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Collected: ${formatAmt(stat.currentCycleCollected, isPrivate)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                                Text("Cap: ${formatAmt(rule.limitAmount, isPrivate)} / ${rule.limitCycle.name.lowercase()}", style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        if (rule.isCreditCard) {
                            Spacer(modifier = Modifier.height(12.dp)); HorizontalDivider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)); Spacer(modifier = Modifier.height(8.dp))
                            val dueColor = if (stat.daysUntilDue < 3) Color.Red else if (stat.daysUntilDue < 7) Color(0xFFF57F17) else Color(0xFF2E7D32)
                            val dueText = if (stat.daysUntilDue < 0) "Overdue by ${-stat.daysUntilDue} days" else "Due in ${stat.daysUntilDue} days"
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column { Text("Billed (${stat.statementDateStr})", style = MaterialTheme.typography.labelSmall); Text(formatAmt(stat.billedAmount, isPrivate), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                                Column(horizontalAlignment = Alignment.End) { Text("Due: ${stat.dueDateStr}", style = MaterialTheme.typography.labelSmall, color = dueColor, fontWeight = FontWeight.Bold); Text(dueText, style = MaterialTheme.typography.bodySmall, color = dueColor) }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Unbilled (Current Cycle): ${formatAmt(stat.unbilledAmount, isPrivate)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { showLedgerDialog = stat },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (hasLifetimeUnclaimed) "View Ledger & Collect" else "View Ledger (All Claimed)")
                        }
                    }
                }
            }
        }
    }

    // --- Interactive Ledger History Dialog ---
    showLedgerDialog?.let { stat ->
        AlertDialog(
            onDismissRequest = { showLedgerDialog = null },
            title = { Text("${stat.rule.cardName} Ledger") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (stat.history.isEmpty()) {
                        item { Text("No rewards generated yet.", color = Color.Gray) }
                    } else {
                        items(stat.history) { cycle ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(cycle.cycleName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Spent: ${formatAmt(cycle.spend, isPrivate)} | Earned: ${formatAmt(cycle.earned, isPrivate)}", style = MaterialTheme.typography.bodySmall)
                                    Spacer(modifier = Modifier.height(8.dp))

                                    if (cycle.unclaimed > 0) {
                                        Button(
                                            onClick = {
                                                collectAction = CollectAction(cycle.unclaimed, stat.rule.cardName, stat.rule.id, cycle.cycleName)
                                                showLedgerDialog = null
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Collect ${formatAmt(cycle.unclaimed, isPrivate)}")
                                        }
                                    } else {
                                        Text("Collected", color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.End))
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLedgerDialog = null }) { Text("Close") } }
        )
    }

    // --- Card Optimizer Dialog ---
    if (showOptimizerDialog) {
        var optAmount by remember { mutableStateOf("") }
        var optCategory by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showOptimizerDialog = false },
            title = { Text("Checkout Optimizer") },
            text = {
                Column {
                    Text("Enter your intended spend to find the best card.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(value = optAmount, onValueChange = { optAmount = it }, label = { Text("Spend Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = optCategory, onValueChange = { optCategory = it }, label = { Text("Category (e.g., Flipkart)") }, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(16.dp))

                    val amount = optAmount.toDoubleOrNull() ?: 0.0
                    if (amount > 0) {
                        val recommendations = cardStatsList.mapNotNull { stat ->
                            val rule = stat.rule
                            if (rule.requiredCategory.isNotBlank() && !optCategory.contains(rule.requiredCategory, ignoreCase = true)) {
                                return@mapNotNull OptimizerResult(rule, 0.0, "Category mismatch (Requires ${rule.requiredCategory})")
                            }

                            val potentialReward = amount * rule.cashbackRate
                            val currentCycleEarned = stat.cycleSpend * rule.cashbackRate

                            if (rule.limitAmount > 0 && currentCycleEarned >= rule.limitAmount) {
                                return@mapNotNull OptimizerResult(rule, 0.0, "Cycle limit exhausted")
                            }

                            val remainingCap = if (rule.limitAmount > 0) rule.limitAmount - currentCycleEarned else Double.MAX_VALUE
                            val actualReward = potentialReward.coerceAtMost(remainingCap)

                            OptimizerResult(rule, actualReward, "Yields ${formatAmt(actualReward, isPrivate)}")
                        }.sortedByDescending { it.projectedCashback }

                        if (recommendations.isEmpty() || recommendations.all { it.projectedCashback == 0.0 }) {
                            Text("No cards yield a reward for this spend.", color = MaterialTheme.colorScheme.error)
                        } else {
                            val bestCard = recommendations.first()
                            Text("Recommended:", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text("${bestCard.rule.cardName} (${bestCard.reason})", fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Other options:", style = MaterialTheme.typography.labelSmall)
                            recommendations.drop(1).forEach { res ->
                                Text("${res.rule.cardName}: ${res.reason}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showOptimizerDialog = false }) { Text("Close") } }
        )
    }

    // --- Collect Cashback Deposit Dialog ---
    collectAction?.let { action ->
        var selectedAccountId by remember { mutableStateOf(eligibleDepositAccounts.firstOrNull()?.id ?: "main_wallet") }
        var expandedAccountDropdown by remember { mutableStateOf(false) }
        val selectedAccountName = eligibleDepositAccounts.find { it.id == selectedAccountId }?.name ?: "Main Wallet"

        AlertDialog(
            onDismissRequest = { collectAction = null },
            title = { Text("Collect Cashback") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Select the destination account where ${formatAmt(action.amount, isPrivate)} from ${action.cardName} will be deposited:")
                    ExposedDropdownMenuBox(expanded = expandedAccountDropdown, onExpandedChange = { expandedAccountDropdown = !expandedAccountDropdown }) {
                        OutlinedTextField(value = selectedAccountName, onValueChange = {}, readOnly = true, label = { Text("Deposit To") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedAccountDropdown) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth())
                        ExposedDropdownMenu(expanded = expandedAccountDropdown, onDismissRequest = { expandedAccountDropdown = false }) {
                            DropdownMenuItem(text = { Text("Main Wallet") }, onClick = { selectedAccountId = "main_wallet"; expandedAccountDropdown = false })
                            eligibleDepositAccounts.forEach { acc ->
                                DropdownMenuItem(text = { Text("${acc.name} (${formatAmt(acc.balance, isPrivate)})") }, onClick = { selectedAccountId = acc.id; expandedAccountDropdown = false })
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCollectCashback(action.amount, action.cardName, action.ruleId, selectedAccountId, action.cycleName)
                    collectAction = null
                }) { Text("Confirm Deposit") }
            },
            dismissButton = { TextButton(onClick = { collectAction = null }) { Text("Cancel") } }
        )
    }
}