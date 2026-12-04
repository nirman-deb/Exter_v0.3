package com.tokdoi.exter.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tokdoi.exter.data.LimitCycle
import com.tokdoi.exter.data.RewardRule
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRewardRuleDialog(
    ruleToEdit: RewardRule? = null, // Injects existing data if editing
    onDismiss: () -> Unit,
    onSave: (RewardRule) -> Unit
) {
    var cardName by remember { mutableStateOf(ruleToEdit?.cardName ?: "") }
    var ratePercent by remember { mutableStateOf(ruleToEdit?.let { (it.cashbackRate * 100).toString() } ?: "") }
    var limitAmount by remember { mutableStateOf(ruleToEdit?.limitAmount?.let { if (it == 0.0) "" else it.toString() } ?: "") }
    var requiredCategory by remember { mutableStateOf(ruleToEdit?.requiredCategory ?: "") }
    var selectedCycle by remember { mutableStateOf(ruleToEdit?.limitCycle ?: LimitCycle.MONTHLY) }

    var isCreditCard by remember { mutableStateOf(ruleToEdit?.isCreditCard ?: false) }
    var statementDate by remember { mutableStateOf(ruleToEdit?.statementDate?.toString() ?: "15") }
    var dueDateOffset by remember { mutableStateOf(ruleToEdit?.dueDateOffset?.toString() ?: "20") }

    val dialogTitle = if (ruleToEdit == null) "Add Reward Card" else "Edit Reward Card"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = cardName,
                    onValueChange = { cardName = it },
                    label = { Text("Card Name (e.g., Axis CC)") },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ratePercent,
                        onValueChange = { ratePercent = it },
                        label = { Text("Cashback %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = limitAmount,
                        onValueChange = { limitAmount = it },
                        label = { Text("Max Cap (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Limit Cycle", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    LimitCycle.values().forEach { cycle ->
                        FilterChip(
                            selected = selectedCycle == cycle,
                            onClick = { selectedCycle = cycle },
                            label = { Text(cycle.name, style = MaterialTheme.typography.bodySmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = requiredCategory,
                    onValueChange = { requiredCategory = it },
                    label = { Text("Category Restriction (Optional)") },
                    placeholder = { Text("e.g., Flipkart") },
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isCreditCard, onCheckedChange = { isCreditCard = it })
                    Text("This is a Credit Card (Track Bills)")
                }

                if (isCreditCard) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = statementDate,
                            onValueChange = { statementDate = it },
                            label = { Text("Statement Date (1-28)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dueDateOffset,
                            onValueChange = { dueDateOffset = it },
                            label = { Text("Grace Period (Days)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val rate = (ratePercent.toDoubleOrNull() ?: 0.0) / 100.0
                    val limit = limitAmount.toDoubleOrNull() ?: 0.0
                    val sDate = statementDate.toIntOrNull()?.coerceIn(1, 28) ?: 1
                    val offset = dueDateOffset.toIntOrNull() ?: 20

                    if (cardName.isNotBlank() && rate > 0) {
                        onSave(
                            RewardRule(
                                id = ruleToEdit?.id ?: UUID.randomUUID().toString(), // Keep ID if editing
                                cardName = cardName,
                                cashbackRate = rate,
                                limitAmount = limit,
                                limitCycle = selectedCycle,
                                requiredCategory = requiredCategory.trim(),
                                isCreditCard = isCreditCard,
                                statementDate = sDate,
                                dueDateOffset = offset
                            )
                        )
                    }
                }
            ) { Text("Save Card") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}