package com.tokdoi.exter.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tokdoi.exter.data.Account
import com.tokdoi.exter.data.AccountType
import com.tokdoi.exter.data.Transaction
import java.util.UUID

@Composable
fun AccountsScreen(
    accounts: List<Account>,
    dashboardTransactions: List<Transaction>,
    onAddAccountClick: () -> Unit,
    onAccountClick: (Account) -> Unit,
    onEditAccount: (Account) -> Unit,
    onDeleteAccount: (Account) -> Unit
) {
    val isPrivate = LocalPrivacyMode.current
    val myAccounts = accounts.filter { it.type != AccountType.FRIEND }
    val totalNetWorth = myAccounts.sumOf { it.balance }

    Column(modifier = Modifier.fillMaxSize()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Global Net Worth",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
                    )
                    IconButton(onClick = onAddAccountClick) {
                        Icon(Icons.Default.Add, contentDescription = "Add Account")
                    }
                }
                Text(
                    formatAmt(totalNetWorth, isPrivate),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            if (myAccounts.isEmpty()) {
                item {
                    Text(
                        "No accounts found. Click the + button to add your Bank or Cash wallet.",
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                items(myAccounts) { account ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clickable { onAccountClick(account) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(account.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(account.type.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    formatAmt(account.balance, isPrivate),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                var expandedMenu by remember { mutableStateOf(false) }
                                Box {
                                    IconButton(onClick = { expandedMenu = true }) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "Options")
                                    }
                                    DropdownMenu(expanded = expandedMenu, onDismissRequest = { expandedMenu = false }) {
                                        DropdownMenuItem(text = { Text("Edit") }, onClick = { onEditAccount(account); expandedMenu = false })
                                        DropdownMenuItem(text = { Text("Delete", color = Color.Red) }, onClick = { onDeleteAccount(account); expandedMenu = false })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAccountDialog(
    accountToEdit: Account? = null,
    onDismiss: () -> Unit,
    onSave: (Account) -> Unit
) {
    var accountName by remember { mutableStateOf(accountToEdit?.name ?: "") }
    var initialBalance by remember { mutableStateOf(accountToEdit?.balance?.toString() ?: "") }
    var selectedType by remember { mutableStateOf(accountToEdit?.type ?: AccountType.BANK) }

    val accountTypes = AccountType.values().filter { it != AccountType.FRIEND }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (accountToEdit != null) "Edit Account" else "Add Account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = accountName,
                    onValueChange = { accountName = it },
                    label = { Text("Account Name") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = initialBalance,
                    onValueChange = { initialBalance = it },
                    label = { Text("Balance (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Account Type", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    accountTypes.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.name) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val balance = initialBalance.toDoubleOrNull() ?: 0.0
                    if (accountName.isNotBlank()) {
                        onSave(
                            Account(
                                id = accountToEdit?.id ?: UUID.randomUUID().toString(),
                                name = accountName,
                                type = selectedType,
                                balance = balance
                            )
                        )
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}