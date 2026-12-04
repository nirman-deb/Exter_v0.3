package com.tokdoi.exter.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tokdoi.exter.data.Transaction
import com.tokdoi.exter.data.TransactionType
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDebtTransactionDialog(
    targetAccountId: String,
    friendName: String,
    onDismiss: () -> Unit,
    onSave: (Transaction) -> Unit
) {
    var amount by remember { mutableStateOf("") }
    // Default to 'false' so "Returned Money" is selected automatically
    var isBorrowingMore by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Debt: $friendName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = isBorrowingMore, onClick = { isBorrowingMore = true }, label = { Text("Borrowed More") })
                    FilterChip(selected = !isBorrowingMore, onClick = { isBorrowingMore = false }, label = { Text("Returned Money") })
                }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amountDouble = amount.toDoubleOrNull() ?: 0.0
                    if (amountDouble > 0) {
                        onSave(
                            Transaction(
                                id = UUID.randomUUID().toString(),
                                amount = amountDouble,
                                // We swap the mapping here:
                                // Returning money = INCOME (decreases debt)
                                // Borrowing more = EXPENSE (increases debt)
                                type = if (isBorrowingMore) TransactionType.EXPENSE else TransactionType.INCOME,
                                fromAccountId = targetAccountId,
                                toAccountId = "friend",
                                category = if (isBorrowingMore) "Lent to $friendName" else "Repayment from $friendName",
                                timestamp = System.currentTimeMillis()
                            )
                        )
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}