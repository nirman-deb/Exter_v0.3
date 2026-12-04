package com.tokdoi.exter.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tokdoi.exter.data.Account
import com.tokdoi.exter.data.Transaction
import com.tokdoi.exter.data.TransactionType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtDetailScreen(
    friend: Account,
    transactions: List<Transaction>,
    onBack: () -> Unit,
    onAddDebtTransaction: () -> Unit,
    onTransactionClick: (Transaction) -> Unit
) {
    BackHandler { onBack() }

    val isPrivate = LocalPrivacyMode.current
    val friendTransactions = transactions
        .filter { it.fromAccountId == friend.id }
        .sortedByDescending { it.timestamp }
    val dateFormat = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(friend.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddDebtTransaction) {
                Icon(Icons.Default.Add, contentDescription = "Add Borrow/Repayment")
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text("Current Balance Owed", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                    Text(formatAmt(friend.balance, isPrivate), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(friendTransactions) { tx ->
                    val isBorrow = tx.type == TransactionType.EXPENSE
                    val amountColor = if (isBorrow) Color(0xFFE53935) else Color(0xFF4CAF50)
                    val label = if (isBorrow) "Borrowed More" else "Returned Money"

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onTransactionClick(tx) }
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(tx.category, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            if (tx.comment.isNotBlank()) {
                                Text(tx.comment, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                            }
                            Text("$label • ${dateFormat.format(Date(tx.timestamp))}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                        }
                        Text(formatAmt(tx.amount, isPrivate), style = MaterialTheme.typography.titleMedium, color = amountColor, fontWeight = FontWeight.Bold)
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = Color.LightGray)
                }
            }
        }
    }
}