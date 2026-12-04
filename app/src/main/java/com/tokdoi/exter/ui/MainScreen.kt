package com.tokdoi.exter.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tokdoi.exter.data.*
import com.tokdoi.exter.viewmodel.AppViewModel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

// --- GLOBAL PRIVACY ENGINE ---
val LocalPrivacyMode = compositionLocalOf { false }

fun formatAmt(amount: Double, isPrivacyMode: Boolean): String {
    return if (isPrivacyMode) "₹ ••••••" else "₹${String.format(Locale.US, "%.2f", amount)}"
}
// -----------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: AppViewModel, onLogout: () -> Unit) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    // Privacy Toggle State - Defaults to True
    var isPrivacyMode by remember { mutableStateOf(true) }

    // Dialog Triggers
    var showAddDialog by remember { mutableStateOf(false) }
    var showAddAccountDialog by remember { mutableStateOf(false) }
    var showAddFriendDialog by remember { mutableStateOf(false) }
    var showAddLoanDialog by remember { mutableStateOf(false) }
    var showAddRuleDialog by remember { mutableStateOf(false) }

    // Edit Tracking States
    var ruleToEdit by remember { mutableStateOf<RewardRule?>(null) }
    var accountToEdit by remember { mutableStateOf<Account?>(null) }
    var friendToEdit by remember { mutableStateOf<Account?>(null) }
    var loanToEdit by remember { mutableStateOf<Loan?>(null) }
    var txToEdit by remember { mutableStateOf<Transaction?>(null) }

    // Active Views
    var viewingAccount by remember { mutableStateOf<Account?>(null) }
    var viewingFriend by remember { mutableStateOf<Account?>(null) }
    var viewingLoan by remember { mutableStateOf<Loan?>(null) }
    var selectedPendingSms by remember { mutableStateOf<PendingSms?>(null) }

    // Database Streams
    val transactions by viewModel.transactions.collectAsState()
    val accounts by viewModel.accounts.collectAsState()
    val pendingSmsList by viewModel.pendingSms.collectAsState()
    val loans by viewModel.loans.collectAsState()
    val rewardRules by viewModel.rewardRules.collectAsState()
    val allUnpaidSchedules by viewModel.allUnpaidSchedules.collectAsState()
    val syncError by viewModel.syncError.collectAsState()

    val viewingLoanSchedules by (viewingLoan?.let { viewModel.getSchedulesForLoan(it.id) } ?: flowOf(emptyList())).collectAsState(initial = emptyList())

    // Strict Dual-Ledger Isolation: Dashboard only shows Main Wallet cash and hides Item Split ghosts
    val dashboardTransactions = transactions.filter { it.fromAccountId == "main_wallet" && it.category != "Item Split" }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // Start Real-Time Cloud Listeners
    LaunchedEffect(Unit) {
        viewModel.startCloudSync()
    }

    // Broadcast Privacy State to all screens
    CompositionLocalProvider(LocalPrivacyMode provides isPrivacyMode) {
        // Navigation Routing
        if (viewingFriend != null) {
            val liveFriend = accounts.find { it.id == viewingFriend!!.id } ?: viewingFriend!!
            DebtDetailScreen(
                friend = liveFriend,
                transactions = transactions,
                onBack = { viewingFriend = null },
                onAddDebtTransaction = { showAddDialog = true },
                onTransactionClick = { tx -> txToEdit = tx; showAddDialog = true }
            )
        } else if (viewingAccount != null) {
            val liveAccount = accounts.find { it.id == viewingAccount!!.id } ?: viewingAccount!!
            AccountDetailScreen(
                account = liveAccount,
                transactions = transactions,
                onBack = { viewingAccount = null },
                onAddTransaction = { showAddDialog = true },
                onTransactionClick = { tx -> txToEdit = tx; showAddDialog = true }
            )
        } else if (viewingLoan != null) {
            LoanDetailScreen(
                loan = viewingLoan!!,
                schedules = viewingLoanSchedules,
                onBack = { viewingLoan = null },
                onMarkPaid = { schedule -> viewModel.markEmiPaid(context, schedule, viewingLoan!!) },
                onPreclose = { amount ->
                    viewModel.precloseLoan(context, viewingLoan!!, amount)
                    viewingLoan = null
                }
            )
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = { Text("Exter", fontWeight = FontWeight.Bold) },
                        actions = {
                            TextButton(onClick = { isPrivacyMode = !isPrivacyMode }) {
                                Text(if (isPrivacyMode) "Show ₹" else "Hide ₹", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = { viewModel.backupToCloud { msg -> coroutineScope.launch { snackbarHostState.showSnackbar(msg) } } }) {
                                Icon(Icons.Default.Share, contentDescription = "Backup")
                            }
                            IconButton(onClick = { viewModel.restoreFromCloud { msg -> coroutineScope.launch { snackbarHostState.showSnackbar(msg) } } }) {
                                Icon(Icons.Default.Refresh, contentDescription = "Restore")
                            }
                            IconButton(onClick = onLogout) {
                                Icon(Icons.Default.ExitToApp, contentDescription = "Logout")
                            }
                        }
                    )
                },
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(icon = { Icon(Icons.Default.Home, "Dashboard") }, label = { Text("Dashboard") }, selected = selectedTab == 0, onClick = { selectedTab = 0 })
                        NavigationBarItem(icon = { Icon(Icons.Default.List, "Accounts") }, label = { Text("Accounts") }, selected = selectedTab == 1, onClick = { selectedTab = 1 })
                        NavigationBarItem(icon = { Icon(Icons.Default.Person, "Debts") }, label = { Text("Debts") }, selected = selectedTab == 2, onClick = { selectedTab = 2 })
                        NavigationBarItem(icon = { Icon(Icons.Default.Star, "Rewards") }, label = { Text("Rewards") }, selected = selectedTab == 3, onClick = { selectedTab = 3 })
                    }
                },
                floatingActionButton = {
                    FloatingActionButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Default.Add, "Add")
                    }
                }
            ) { innerPadding ->
                Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                    // Visible Cloud Sync Failure Banner (prevents silent sync loss)
                    if (syncError != null) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "Sync Error",
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = syncError ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                TextButton(
                                    onClick = {
                                        viewModel.backupToCloud { msg ->
                                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text("Retry", color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.Bold)
                                }
                                IconButton(
                                    onClick = { viewModel.clearSyncError() },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Dismiss",
                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (selectedTab) {
                            0 -> DashboardScreen(
                                transactions = dashboardTransactions,
                                pendingSms = pendingSmsList,
                                allUnpaidSchedules = allUnpaidSchedules,
                                loans = loans,
                                onAcceptSms = { sms ->
                                    selectedPendingSms = sms
                                    showAddDialog = true
                                },
                                onDismissSms = { smsId -> viewModel.dismissSms(smsId) },
                                onTransactionClick = { tx -> txToEdit = tx; showAddDialog = true },
                                onMarkEmiPaid = { schedule, loan -> viewModel.markEmiPaid(context, schedule, loan) }
                            )
                            1 -> AccountsScreen(
                                accounts = accounts,
                                dashboardTransactions = dashboardTransactions,
                                onAddAccountClick = { showAddAccountDialog = true },
                                onAccountClick = { viewingAccount = it },
                                onEditAccount = { accountToEdit = it },
                                onDeleteAccount = { viewModel.deleteAccount(it) }
                            )
                            2 -> DebtsScreen(
                                accounts = accounts,
                                loans = loans,
                                onAddFriendClick = { showAddFriendDialog = true },
                                onAddLoanClick = { showAddLoanDialog = true },
                                onFriendClick = { viewingFriend = it },
                                onLoanClick = { viewingLoan = it },
                                onEditFriend = { friendToEdit = it },
                                onDeleteFriend = { viewModel.deleteAccount(it) },
                                onEditLoan = { loanToEdit = it },
                                onDeleteLoan = { viewModel.deleteLoan(it) }
                            )
                            3 -> RewardsScreen(
                                rewardRules = rewardRules,
                                transactions = transactions,
                                accounts = accounts,
                                onAddRuleClick = { showAddRuleDialog = true },
                                onEditRule = { ruleToEdit = it },
                                onDeleteRule = { viewModel.deleteRewardRule(it) },
                                onCollectCashback = { amount, cardName, ruleId, targetAccountId, cycleName ->
                                    viewModel.insertTransaction(
                                        Transaction(
                                            id = UUID.randomUUID().toString(),
                                            amount = amount,
                                            type = TransactionType.INCOME,
                                            fromAccountId = targetAccountId,
                                            toAccountId = "external",
                                            category = "Cashback Collected: $cardName ($cycleName)",
                                            timestamp = System.currentTimeMillis(),
                                            paymentModeId = ruleId,
                                            comment = ""
                                        )
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // --- Dialog Routing ---
    if (showAddDialog || txToEdit != null) {
        if (viewingFriend != null && txToEdit == null) {
            AddDebtTransactionDialog(
                targetAccountId = viewingFriend!!.id,
                friendName = viewingFriend!!.name,
                onDismiss = { showAddDialog = false; txToEdit = null },
                onSave = { newTx ->
                    viewModel.insertTransaction(newTx)
                    showAddDialog = false
                }
            )
        } else {
            AddTransactionDialog(
                txToEdit = txToEdit,
                targetAccountId = viewingFriend?.id ?: (viewingAccount?.id ?: "main_wallet"),
                initialAmount = selectedPendingSms?.extractedAmount?.toString() ?: "",
                initialCategory = selectedPendingSms?.merchant ?: "",
                rewardRules = rewardRules,
                friends = accounts.filter { it.type == AccountType.FRIEND },
                onDismiss = {
                    showAddDialog = false
                    txToEdit = null
                    selectedPendingSms = null
                },
                onDelete = {
                    txToEdit?.let { viewModel.deleteTransaction(it) }
                    showAddDialog = false
                    txToEdit = null
                },
                onSave = { newTransactions ->
                    if (txToEdit != null) {
                        viewModel.updateTransaction(newTransactions.first())
                    } else {
                        newTransactions.forEach { tx -> viewModel.insertTransaction(tx) }
                    }
                    selectedPendingSms?.let { viewModel.dismissSms(it.id) }
                    showAddDialog = false
                    txToEdit = null
                    selectedPendingSms = null
                }
            )
        }
    }

    if (showAddAccountDialog || accountToEdit != null) {
        AddAccountDialog(
            accountToEdit = accountToEdit,
            onDismiss = { showAddAccountDialog = false; accountToEdit = null },
            onSave = { acc ->
                if (accountToEdit != null) viewModel.updateAccount(acc) else viewModel.insertAccount(acc)
                showAddAccountDialog = false
                accountToEdit = null
            }
        )
    }

    if (showAddFriendDialog || friendToEdit != null) {
        AddFriendDialog(
            friendToEdit = friendToEdit,
            onDismiss = { showAddFriendDialog = false; friendToEdit = null },
            onSave = { friend ->
                if (friendToEdit != null) viewModel.updateAccount(friend) else viewModel.insertAccount(friend)
                showAddFriendDialog = false
                friendToEdit = null
            }
        )
    }

    if (showAddLoanDialog || loanToEdit != null) {
        AddLoanDialog(
            loanToEdit = loanToEdit,
            onDismiss = { showAddLoanDialog = false; loanToEdit = null },
            onSave = { loan, schedules ->
                if (loanToEdit != null) {
                    viewModel.updateLoan(loan)
                } else {
                    viewModel.insertLoanWithSchedules(context, loan, schedules)
                }
                showAddLoanDialog = false
                loanToEdit = null
            }
        )
    }

    if (showAddRuleDialog || ruleToEdit != null) {
        AddRewardRuleDialog(
            ruleToEdit = ruleToEdit,
            onDismiss = {
                showAddRuleDialog = false
                ruleToEdit = null
            },
            onSave = { newRule ->
                if (ruleToEdit != null) {
                    viewModel.updateRewardRule(newRule)
                } else {
                    viewModel.insertRewardRule(newRule)
                }
                showAddRuleDialog = false
                ruleToEdit = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    transactions: List<Transaction>,
    pendingSms: List<PendingSms>,
    allUnpaidSchedules: List<LoanSchedule>,
    loans: List<Loan>,
    onAcceptSms: (PendingSms) -> Unit,
    onDismissSms: (Int) -> Unit,
    onTransactionClick: (Transaction) -> Unit,
    onMarkEmiPaid: (LoanSchedule, Loan) -> Unit
) {
    val context = LocalContext.current
    val isPrivate = LocalPrivacyMode.current
    val totalIncome = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
    val totalExpense = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
    val currentBalance = totalIncome - totalExpense

    var searchQuery by remember { mutableStateOf("") }
    val isSearching = searchQuery.isNotBlank()

    val currentCal = Calendar.getInstance()
    val currentYear = currentCal.get(Calendar.YEAR)
    var selectedMonth by remember { mutableIntStateOf(currentCal.get(Calendar.MONTH)) }
    var selectedYear by remember { mutableIntStateOf(currentYear) }
    var expandedMonthDropdown by remember { mutableStateOf(false) }

    val monthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val dateFormat = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())

    // PDF Export Launcher
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            val monthTxs = transactions.filter { tx ->
                val txCal = Calendar.getInstance().apply { timeInMillis = tx.timestamp }
                txCal.get(Calendar.MONTH) == selectedMonth && txCal.get(Calendar.YEAR) == selectedYear
            }
            exportToPdf(context, uri, monthTxs, monthNames[selectedMonth], selectedYear)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search transactions...") },
            leadingIcon = { Icon(Icons.Default.Search, "Search") },
            trailingIcon = { if (isSearching) IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Default.Close, "Clear") } },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )

        if (!isSearching) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        "Total Balance",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        formatAmt(currentBalance, isPrivate),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            if (!isSearching) {
                val now = System.currentTimeMillis()
                val fiveDaysMillis = 5L * 24 * 60 * 60 * 1000
                val upcomingEmis = allUnpaidSchedules.filter { it.dueDate <= now + fiveDaysMillis }.sortedBy { it.dueDate }

                if (upcomingEmis.isNotEmpty()) {
                    items(upcomingEmis) { schedule ->
                        val loan = loans.find { it.id == schedule.loanId }
                        if (loan != null) {
                            val daysLeft = ((schedule.dueDate - now) / (1000 * 60 * 60 * 24)).toInt()
                            val dueText = when {
                                daysLeft < 0 -> "Overdue by ${-daysLeft} days"
                                daysLeft == 0 -> "Due Today"
                                else -> "Due in $daysLeft days"
                            }

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Upcoming: ${loan.lenderName} EMI", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                                        Text("${formatAmt(schedule.emiAmount, isPrivate)} • $dueText", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f))
                                    }
                                    Button(
                                        onClick = { onMarkEmiPaid(schedule, loan) },
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onErrorContainer, contentColor = MaterialTheme.colorScheme.errorContainer)
                                    ) {
                                        Text("Paid")
                                    }
                                }
                            }
                        }
                    }
                    item { HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp)) }
                }
            }

            if (isSearching) {
                val filteredTxs = transactions.filter {
                    it.category.contains(searchQuery, ignoreCase = true) ||
                            it.comment.contains(searchQuery, ignoreCase = true) ||
                            it.amount.toString().contains(searchQuery)
                }.sortedByDescending { it.timestamp }

                if (filteredTxs.isEmpty()) {
                    item { Text("No results found.", modifier = Modifier.padding(16.dp)) }
                } else {
                    items(filteredTxs) { tx ->
                        val isExpense = tx.type == TransactionType.EXPENSE
                        val amountColor = if (isExpense) Color(0xFFE53935) else Color(0xFF4CAF50)
                        val sign = if (isExpense) "-" else "+"

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clickable { onTransactionClick(tx) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(16.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(tx.category, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    if (tx.comment.isNotBlank()) {
                                        Text(tx.comment, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                                    }
                                    Text(dateFormat.format(Date(tx.timestamp)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                                }
                                Text("$sign${formatAmt(tx.amount, isPrivate)}", style = MaterialTheme.typography.titleMedium, color = amountColor, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                if (pendingSms.isNotEmpty()) {
                    item {
                        Text("Suggested from SMS", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    items(pendingSms) { sms ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(formatAmt(sms.extractedAmount, isPrivate), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                    Text(sms.rawMessage, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f))
                                }
                                Row {
                                    IconButton(onClick = { onDismissSms(sms.id) }) {
                                        Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = Color.Red)
                                    }
                                    IconButton(onClick = { onAcceptSms(sms) }) {
                                        Icon(Icons.Default.Check, contentDescription = "Accept", tint = Color(0xFF4CAF50))
                                    }
                                }
                            }
                        }
                    }
                    item { HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp)) }
                }

                item {
                    Text("Recent Transactions", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }

                val recentTxs = transactions.sortedByDescending { it.timestamp }.take(5)

                if (recentTxs.isEmpty()) {
                    item { Text("No transactions yet. Hit the + button to add one.", modifier = Modifier.padding(16.dp)) }
                } else {
                    items(recentTxs) { tx ->
                        val isExpense = tx.type == TransactionType.EXPENSE
                        val amountColor = if (isExpense) Color(0xFFE53935) else Color(0xFF4CAF50)
                        val sign = if (isExpense) "-" else "+"
                        val dateString = dateFormat.format(Date(tx.timestamp))

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clickable { onTransactionClick(tx) },
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(tx.category, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    if (tx.comment.isNotBlank()) {
                                        Text(tx.comment, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                                    }
                                    Text(dateString, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                                }
                                Text("$sign${formatAmt(tx.amount, isPrivate)}", style = MaterialTheme.typography.titleMedium, color = amountColor, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                item { HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp)) }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Expense Analytics", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(
                                onClick = { exportLauncher.launch("Exter_Statement_${monthNames[selectedMonth]}_${selectedYear}.pdf") },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Text("EXPORT PDF", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }

                        ExposedDropdownMenuBox(
                            expanded = expandedMonthDropdown,
                            onExpandedChange = { expandedMonthDropdown = !expandedMonthDropdown }
                        ) {
                            OutlinedTextField(
                                value = "${monthNames[selectedMonth]} $selectedYear",
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedMonthDropdown) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .width(140.dp)
                                    .height(50.dp),
                                textStyle = MaterialTheme.typography.bodySmall
                            )
                            ExposedDropdownMenu(
                                expanded = expandedMonthDropdown,
                                onDismissRequest = { expandedMonthDropdown = false }
                            ) {
                                for (i in 0..11) {
                                    DropdownMenuItem(
                                        text = { Text("${monthNames[i]} $currentYear") },
                                        onClick = {
                                            selectedMonth = i
                                            selectedYear = currentYear
                                            expandedMonthDropdown = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    val chartExpenses = transactions.filter { tx ->
                        val txCal = Calendar.getInstance().apply { timeInMillis = tx.timestamp }
                        tx.type == TransactionType.EXPENSE &&
                                txCal.get(Calendar.MONTH) == selectedMonth &&
                                txCal.get(Calendar.YEAR) == selectedYear
                    }

                    CategoryPieChart(chartExpenses)

                    val monthlyIncome = transactions.filter { tx ->
                        val txCal = Calendar.getInstance().apply { timeInMillis = tx.timestamp }
                        tx.type == TransactionType.INCOME &&
                                txCal.get(Calendar.MONTH) == selectedMonth &&
                                txCal.get(Calendar.YEAR) == selectedYear
                    }.sumOf { it.amount }

                    val monthlyExpense = chartExpenses.sumOf { it.amount }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 16.dp, top = 8.dp)
                    ) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9))
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(16.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Total Income This Month",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF2E7D32)
                                )
                                Text(
                                    formatAmt(monthlyIncome, isPrivate),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF2E7D32)
                                )
                            }
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE))
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(16.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Total Spends This Month",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFC62828)
                                )
                                Text(
                                    formatAmt(monthlyExpense, isPrivate),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFC62828)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryPieChart(expenses: List<Transaction>) {
    val isPrivate = LocalPrivacyMode.current
    if (expenses.isEmpty()) {
        Text("No expenses found for this month.", modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
        return
    }

    val categoryTotals = expenses.groupBy { it.category.uppercase() }.mapValues { it.value.sumOf { tx -> tx.amount } }.entries.sortedByDescending { it.value }
    val total = categoryTotals.sumOf { it.value }
    val colors = listOf(Color(0xFFE57373), Color(0xFF81C784), Color(0xFF64B5F6), Color(0xFFFFD54F), Color(0xFFBA68C8), Color(0xFF4DB6AC), Color(0xFFFF8A65))

    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(200.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(200.dp)) {
                var startAngle = -90f
                categoryTotals.forEachIndexed { index, entry ->
                    val sweepAngle = (entry.value / total).toFloat() * 360f
                    drawArc(
                        color = colors[index % colors.size],
                        startAngle = startAngle,
                        sweepAngle = sweepAngle,
                        useCenter = true,
                        size = size
                    )
                    startAngle += sweepAngle
                }
            }
            Canvas(modifier = Modifier.size(100.dp)) {
                drawCircle(color = Color.Black, radius = size.width / 2)
            }
            Text(
                formatAmt(total, isPrivate),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Column(modifier = Modifier.fillMaxWidth()) {
            categoryTotals.forEachIndexed { index, entry ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            modifier = Modifier.size(12.dp),
                            shape = MaterialTheme.shapes.small,
                            color = colors[index % colors.size]
                        ) {}
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            entry.key,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 150.dp)
                        )
                    }
                    Text(
                        "${formatAmt(entry.value, isPrivate)} (${String.format(Locale.US, "%.1f", (entry.value / total) * 100)}%)",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

// --- NATIVE PDF GENERATOR ENGINE ---
fun exportToPdf(context: android.content.Context, uri: android.net.Uri, transactions: List<Transaction>, monthName: String, year: Int) {
    try {
        val pdfDocument = android.graphics.pdf.PdfDocument()
        val pageInfo = android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, 1).create()
        var page = pdfDocument.startPage(pageInfo)
        var canvas = page.canvas
        val paint = android.graphics.Paint()

        // Draw Header
        paint.textSize = 24f
        paint.isFakeBoldText = true
        canvas.drawText("Exter Financial Statement", 50f, 50f, paint)

        paint.textSize = 14f
        paint.isFakeBoldText = false
        canvas.drawText("Billing Cycle: $monthName $year", 50f, 80f, paint)
        canvas.drawText("Generated on: ${SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())}", 50f, 100f, paint)

        paint.textSize = 12f
        var yPos = 140f

        // Draw Table Header
        paint.isFakeBoldText = true
        canvas.drawText("Date", 50f, yPos, paint)
        canvas.drawText("Category", 150f, yPos, paint)
        canvas.drawText("Amount", 350f, yPos, paint)
        canvas.drawText("Notes", 450f, yPos, paint)

        canvas.drawLine(50f, yPos + 5f, 545f, yPos + 5f, paint)
        yPos += 25f

        paint.isFakeBoldText = false
        val dateFormat = SimpleDateFormat("dd MMM", Locale.getDefault())

        var totalIncome = 0.0
        var totalExpense = 0.0

        transactions.sortedBy { it.timestamp }.forEach { tx ->
            if (yPos > 800f) {
                pdfDocument.finishPage(page)
                page = pdfDocument.startPage(pageInfo)
                canvas = page.canvas
                yPos = 50f
            }

            val dateStr = dateFormat.format(Date(tx.timestamp))
            val catStr = if (tx.category.length > 15) tx.category.take(12) + "..." else tx.category
            val noteStr = if (tx.comment.length > 15) tx.comment.take(12) + "..." else tx.comment

            if (tx.type == TransactionType.INCOME) {
                totalIncome += tx.amount
                paint.color = android.graphics.Color.parseColor("#2E7D32")
                canvas.drawText(dateStr, 50f, yPos, paint)
                canvas.drawText(catStr, 150f, yPos, paint)
                canvas.drawText("+ ₹${String.format(Locale.US, "%.2f", tx.amount)}", 350f, yPos, paint)
                canvas.drawText(noteStr, 450f, yPos, paint)
            } else {
                totalExpense += tx.amount
                paint.color = android.graphics.Color.parseColor("#C62828")
                canvas.drawText(dateStr, 50f, yPos, paint)
                canvas.drawText(catStr, 150f, yPos, paint)
                canvas.drawText("- ₹${String.format(Locale.US, "%.2f", tx.amount)}", 350f, yPos, paint)
                canvas.drawText(noteStr, 450f, yPos, paint)
            }

            paint.color = android.graphics.Color.BLACK
            yPos += 20f
        }

        // Draw Summary Totals
        if (yPos > 750f) {
            pdfDocument.finishPage(page)
            page = pdfDocument.startPage(pageInfo)
            canvas = page.canvas
            yPos = 50f
        }

        yPos += 10f
        canvas.drawLine(50f, yPos - 15f, 545f, yPos - 15f, paint)

        paint.isFakeBoldText = true
        paint.color = android.graphics.Color.parseColor("#2E7D32")
        canvas.drawText("Total Income: ₹${String.format(Locale.US, "%.2f", totalIncome)}", 50f, yPos, paint)

        paint.color = android.graphics.Color.parseColor("#C62828")
        canvas.drawText("Total Spends: ₹${String.format(Locale.US, "%.2f", totalExpense)}", 250f, yPos, paint)

        val net = totalIncome - totalExpense
        paint.color = if (net >= 0) android.graphics.Color.parseColor("#2E7D32") else android.graphics.Color.parseColor("#C62828")
        canvas.drawText("Net Balance: ₹${String.format(Locale.US, "%.2f", net)}", 430f, yPos, paint)

        pdfDocument.finishPage(page)

        val outputStream = context.contentResolver.openOutputStream(uri)
        if (outputStream != null) {
            pdfDocument.writeTo(outputStream)
            outputStream.close()
        }
        pdfDocument.close()

        android.widget.Toast.makeText(context, "Statement saved successfully!", android.widget.Toast.LENGTH_LONG).show()
    } catch (e: Exception) {
        e.printStackTrace()
        android.widget.Toast.makeText(context, "Error saving PDF", android.widget.Toast.LENGTH_SHORT).show()
    }
}