package com.tokdoi.exter.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tokdoi.exter.data.Account
import com.tokdoi.exter.data.RewardRule
import com.tokdoi.exter.data.Transaction
import com.tokdoi.exter.data.TransactionType
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionDialog(
    txToEdit: Transaction? = null,
    targetAccountId: String,
    initialAmount: String = "",
    initialCategory: String = "",
    rewardRules: List<RewardRule>,
    friends: List<Account>, // Kept for interface compatibility, but unused in new Ghost Split
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onSave: (List<Transaction>) -> Unit
) {
    var amountStr by remember { mutableStateOf(txToEdit?.amount?.toString() ?: initialAmount) }
    var type by remember { mutableStateOf(txToEdit?.type ?: TransactionType.EXPENSE) }
    var comment by remember { mutableStateOf(txToEdit?.comment ?: "") }

    // Dynamic Category Dropdown (Defaults to Food if empty)
    val defaultCat = if (initialCategory.isNotBlank()) initialCategory else "Food"
    var category by remember { mutableStateOf(txToEdit?.category ?: defaultCat) }
    var expandedCatDropdown by remember { mutableStateOf(false) }

    // Credit Card Selection
    var expandedCardDropdown by remember { mutableStateOf(false) }
    var selectedCardId by remember { mutableStateOf<String?>(txToEdit?.paymentModeId) }

    // Ghost Split Engine State
    var isSplit by remember { mutableStateOf(false) }
    var splitCount by remember { mutableIntStateOf(1) } // Default: 1 other person (total 2)
    var expandedSplitDropdown by remember { mutableStateOf(false) }
    var myShareStr by remember { mutableStateOf("") }

    // Auto-calculate equal split whenever Total Amount or Split Count changes
    LaunchedEffect(amountStr, splitCount, isSplit) {
        val amt = amountStr.toDoubleOrNull() ?: 0.0
        if (isSplit && amt > 0) {
            val ways = splitCount + 1
            myShareStr = String.format("%.2f", amt / ways)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (txToEdit != null) "Edit Transaction" else "Log Transaction") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    FilterChip(
                        selected = type == TransactionType.EXPENSE,
                        onClick = { type = TransactionType.EXPENSE; selectedCardId = null },
                        label = { Text("Expense") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.errorContainer)
                    )
                    FilterChip(
                        selected = type == TransactionType.INCOME,
                        onClick = { type = TransactionType.INCOME; isSplit = false; selectedCardId = null },
                        label = { Text("Income") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFFC8E6C9))
                    )
                }

                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text(if (isSplit) "Total Bill Amount (₹)" else "Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                // Category Dropdown Implementation
                ExposedDropdownMenuBox(
                    expanded = expandedCatDropdown,
                    onExpandedChange = { expandedCatDropdown = !expandedCatDropdown }
                ) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedCatDropdown) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = expandedCatDropdown,
                        onDismissRequest = { expandedCatDropdown = false }
                    ) {
                        listOf("Food", "Travel", "Shopping", "Bills", "Miscellaneous").forEach { cat ->
                            DropdownMenuItem(text = { Text(cat) }, onClick = { category = cat; expandedCatDropdown = false })
                        }
                    }
                }

                // New Comment / Reason Field
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Comment / Reason (e.g. Chai, Fuel)") },
                    modifier = Modifier.fillMaxWidth()
                )

                if (type == TransactionType.EXPENSE && rewardRules.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = expandedCardDropdown,
                        onExpandedChange = { expandedCardDropdown = !expandedCardDropdown }
                    ) {
                        val cardName = rewardRules.find { it.id == selectedCardId }?.cardName ?: "Paid via Bank / Cash"
                        OutlinedTextField(
                            value = cardName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Payment Method") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedCardDropdown) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = expandedCardDropdown,
                            onDismissRequest = { expandedCardDropdown = false }
                        ) {
                            DropdownMenuItem(text = { Text("Paid via Bank / Cash") }, onClick = { selectedCardId = null; expandedCardDropdown = false })
                            rewardRules.forEach { rule ->
                                DropdownMenuItem(text = { Text(rule.cardName) }, onClick = { selectedCardId = rule.id; expandedCardDropdown = false })
                            }
                        }
                    }
                }

                // --- ADVANCED GHOST SPLIT ENGINE (Disabled during direct edit mode) ---
                if (type == TransactionType.EXPENSE && txToEdit == null) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isSplit, onCheckedChange = { isSplit = it })
                        Text("Ghost Split (Save only your share)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }

                    if (isSplit) {
                        ExposedDropdownMenuBox(
                            expanded = expandedSplitDropdown,
                            onExpandedChange = { expandedSplitDropdown = !expandedSplitDropdown }
                        ) {
                            OutlinedTextField(
                                value = "$splitCount other ${if (splitCount == 1) "person" else "people"} (Total ${splitCount + 1})",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Split bill with") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedSplitDropdown) },
                                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = expandedSplitDropdown,
                                onDismissRequest = { expandedSplitDropdown = false }
                            ) {
                                for (i in 1..8) {
                                    DropdownMenuItem(
                                        text = { Text("$i other ${if (i == 1) "person" else "people"} (Total ${i + 1})") },
                                        onClick = { splitCount = i; expandedSplitDropdown = false }
                                    )
                                }
                            }
                        }

                        val totalAmt = amountStr.toDoubleOrNull() ?: 0.0
                        if (totalAmt > 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedTextField(
                                value = myShareStr,
                                onValueChange = { myShareStr = it },
                                label = { Text("Your Custom Share (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = amountStr.toDoubleOrNull() ?: 0.0
                    if (amount > 0 && category.isNotBlank()) {
                        val transactionsToSave = mutableListOf<Transaction>()
                        val timestamp = txToEdit?.timestamp ?: System.currentTimeMillis()

                        if (!isSplit) {
                            // Standard Full Save
                            transactionsToSave.add(
                                Transaction(
                                    id = txToEdit?.id ?: UUID.randomUUID().toString(),
                                    amount = amount,
                                    type = type,
                                    fromAccountId = targetAccountId,
                                    toAccountId = "external",
                                    category = category,
                                    timestamp = timestamp,
                                    paymentModeId = selectedCardId,
                                    comment = comment.trim()
                                )
                            )
                        } else {
                            // Ghost Split Save (Only logs your specific share)
                            val myParsedShare = myShareStr.toDoubleOrNull() ?: 0.0
                            if (myParsedShare > 0) {
                                transactionsToSave.add(
                                    Transaction(
                                        id = txToEdit?.id ?: UUID.randomUUID().toString(),
                                        amount = myParsedShare,
                                        type = TransactionType.EXPENSE,
                                        fromAccountId = targetAccountId,
                                        toAccountId = "external",
                                        category = category,
                                        timestamp = timestamp,
                                        paymentModeId = selectedCardId,
                                        comment = comment.trim()
                                    )
                                )
                            }
                        }
                        onSave(transactionsToSave)
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (txToEdit != null && onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}