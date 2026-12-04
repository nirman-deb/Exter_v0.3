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
import com.tokdoi.exter.data.Loan
import com.tokdoi.exter.data.LoanStatus
import java.util.UUID

@Composable
fun DebtsScreen(
    accounts: List<Account>,
    loans: List<Loan>,
    onAddFriendClick: () -> Unit,
    onAddLoanClick: () -> Unit,
    onFriendClick: (Account) -> Unit,
    onLoanClick: (Loan) -> Unit,
    onEditFriend: (Account) -> Unit,
    onDeleteFriend: (Account) -> Unit,
    onEditLoan: (Loan) -> Unit,
    onDeleteLoan: (Loan) -> Unit
) {
    val isPrivate = LocalPrivacyMode.current
    var selectedTab by remember { mutableIntStateOf(1) } // 0 = Lent Out, 1 = Lent In (Loans)

    val friendAccounts = accounts.filter { it.type == AccountType.FRIEND }
    val totalLentOut = friendAccounts.sumOf { it.balance }

    val activeLoans = loans.filter { it.status == LoanStatus.ACTIVE }
    val totalOutstandingDebt = activeLoans.sumOf { it.remainingPrincipal }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Lent Out (Friends)", fontWeight = FontWeight.SemiBold) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Lent In (Loans)", fontWeight = FontWeight.SemiBold) }
            )
        }

        if (selectedTab == 0) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Total Money Lent Out",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                        )
                        IconButton(onClick = onAddFriendClick) {
                            Icon(Icons.Default.Add, contentDescription = "Add Friend")
                        }
                    }
                    Text(
                        formatAmt(totalLentOut, isPrivate),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                if (friendAccounts.isEmpty()) {
                    item {
                        Text(
                            "No debts logged. Tap + to add a friend's ledger.",
                            modifier = Modifier.padding(16.dp),
                            color = Color.Gray
                        )
                    }
                } else {
                    items(friendAccounts) { friend ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .clickable { onFriendClick(friend) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    friend.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        formatAmt(friend.balance, isPrivate),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (friend.balance > 0) MaterialTheme.colorScheme.primary else Color.Gray
                                    )
                                    var expandedMenu by remember { mutableStateOf(false) }
                                    Box {
                                        IconButton(onClick = { expandedMenu = true }) {
                                            Icon(Icons.Default.MoreVert, contentDescription = "Options")
                                        }
                                        DropdownMenu(expanded = expandedMenu, onDismissRequest = { expandedMenu = false }) {
                                            DropdownMenuItem(text = { Text("Edit") }, onClick = { onEditFriend(friend); expandedMenu = false })
                                            DropdownMenuItem(text = { Text("Delete", color = Color.Red) }, onClick = { onDeleteFriend(friend); expandedMenu = false })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Total Outstanding Debt",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
                        )
                        IconButton(onClick = onAddLoanClick) {
                            Icon(Icons.Default.Add, contentDescription = "Add Loan")
                        }
                    }
                    Text(
                        formatAmt(totalOutstandingDebt, isPrivate),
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
                if (loans.isEmpty()) {
                    item {
                        Text(
                            "No active loans. Tap + to add an EMI schedule.",
                            modifier = Modifier.padding(16.dp),
                            color = Color.Gray
                        )
                    }
                } else {
                    items(loans) { loan ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .clickable { onLoanClick(loan) },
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
                                    Text(
                                        loan.lenderName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "${loan.loanType.name} - EMI Day: ${loan.emiDayOfMonth}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        formatAmt(loan.remainingPrincipal, isPrivate),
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
                                            DropdownMenuItem(text = { Text("Edit Details") }, onClick = { onEditLoan(loan); expandedMenu = false })
                                            DropdownMenuItem(text = { Text("Delete Loan", color = Color.Red) }, onClick = { onDeleteLoan(loan); expandedMenu = false })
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
}

@Composable
fun AddFriendDialog(
    friendToEdit: Account? = null,
    onDismiss: () -> Unit,
    onSave: (Account) -> Unit
) {
    var friendName by remember { mutableStateOf(friendToEdit?.name ?: "") }
    var initialBalance by remember { mutableStateOf(friendToEdit?.balance?.toString() ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (friendToEdit != null) "Edit Friend" else "Add Friend Ledger") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = friendName,
                    onValueChange = { friendName = it },
                    label = { Text("Friend's Name") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = initialBalance,
                    onValueChange = { initialBalance = it },
                    label = { Text("Owed Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bal = initialBalance.toDoubleOrNull() ?: 0.0
                    if (friendName.isNotBlank()) {
                        onSave(
                            Account(
                                id = friendToEdit?.id ?: UUID.randomUUID().toString(),
                                name = friendName.trim(),
                                type = AccountType.FRIEND,
                                balance = bal
                            )
                        )
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}