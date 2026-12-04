package com.tokdoi.exter.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tokdoi.exter.data.Loan
import com.tokdoi.exter.data.LoanSchedule
import com.tokdoi.exter.data.LoanStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.pow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanDetailScreen(
    loan: Loan,
    schedules: List<LoanSchedule>,
    onBack: () -> Unit,
    onMarkPaid: (LoanSchedule) -> Unit,
    onPreclose: (Double) -> Unit
) {
    BackHandler { onBack() }

    var showPrecloseDialog by remember { mutableStateOf(false) }
    var showCalculatorDialog by remember { mutableStateOf(false) }

    val totalPayable = schedules.sumOf { it.emiAmount }
    val totalPaid = schedules.filter { it.isPaid }.sumOf { it.emiAmount }
    val remainingEmiDebt = totalPayable - totalPaid
    val unpaidSchedules = schedules.filter { !it.isPaid }.sortedBy { it.installmentNumber }
    val remainingMonths = unpaidSchedules.size

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(loan.lenderName) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } }
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    if (loan.loanReferenceId.isNotBlank()) {
                        Text("Ref: ${loan.loanReferenceId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Text("Remaining EMI Debt (Inc. Interest & GST)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("₹${String.format("%.2f", remainingEmiDebt)}", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column { Text("Total Loan Cost", style = MaterialTheme.typography.bodySmall); Text("₹${String.format("%.2f", totalPayable)}", fontWeight = FontWeight.Bold) }
                        Column(horizontalAlignment = Alignment.End) { Text("Paid So Far", style = MaterialTheme.typography.bodySmall); Text("₹${String.format("%.2f", totalPaid)}", fontWeight = FontWeight.Bold, color = Color(0xFF4CAF50)) }
                    }

                    Spacer(modifier = Modifier.height(16.dp)); HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f)); Spacer(modifier = Modifier.height(8.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Status: ${loan.status.name}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Text(if (loan.isCreditCardLoan) "CC Loan (18% GST)" else "Standard Loan", style = MaterialTheme.typography.labelSmall)
                    }

                    if (loan.status == LoanStatus.ACTIVE) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { showCalculatorDialog = true }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)) { Text("Pre-pay Sandbox") }
                            Button(onClick = { showPrecloseDialog = true }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Preclose") }
                        }
                    }
                }
            }

            Text("Amortization Schedule", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(schedules) { schedule ->
                    val dateFormat = SimpleDateFormat("MMM yyyy", Locale.getDefault())
                    val dateString = dateFormat.format(Date(schedule.dueDate))

                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Month #${schedule.installmentNumber} - $dateString", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            if (schedule.isPaid) Text("PAID", color = Color(0xFF4CAF50), fontWeight = FontWeight.Bold)
                            else if (loan.status == LoanStatus.ACTIVE) OutlinedButton(onClick = { onMarkPaid(schedule) }) { Text("Mark Paid") }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("P: ₹${String.format("%.0f", schedule.principalPart)} | I: ₹${String.format("%.0f", schedule.interestPart)}${if(loan.isCreditCardLoan) " | GST: ₹${String.format("%.0f", schedule.gstAmount)}" else ""}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                            Text("₹${String.format("%.2f", schedule.emiAmount)}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = Color.LightGray)
                }
            }
        }
    }

    if (showPrecloseDialog) {
        var settlementAmount by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPrecloseDialog = false },
            title = { Text("Preclose Loan") },
            text = {
                Column {
                    Text("If you don't preclose, you will pay ₹${String.format("%.2f", remainingEmiDebt)} in future EMIs.", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Check your bank app for the exact foreclosure amount.", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(value = settlementAmount, onValueChange = { settlementAmount = it }, label = { Text("Final Settlement Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
            },
            confirmButton = { Button(onClick = { val amount = settlementAmount.toDoubleOrNull(); if (amount != null && amount >= 0) { onPreclose(amount); showPrecloseDialog = false } }) { Text("Confirm Preclosure") } },
            dismissButton = { TextButton(onClick = { showPrecloseDialog = false }) { Text("Cancel") } }
        )
    }

    if (showCalculatorDialog) {
        var outstandingPrincipal by remember { mutableStateOf(loan.remainingPrincipal.toString()) }
        var lumpSum by remember { mutableStateOf("") }
        var isFullForeclosure by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showCalculatorDialog = false },
            title = { Text("Advanced Pre-payment Calculator") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Factors in ${loan.preclosurePenaltyPercent}% penalty + 18% penalty GST to show true savings.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)

                    // --- Mode Switcher ---
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !isFullForeclosure,
                            onClick = { isFullForeclosure = false },
                            label = { Text("Part-Payment") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = isFullForeclosure,
                            onClick = { isFullForeclosure = true },
                            label = { Text("Full Foreclosure") },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = outstandingPrincipal,
                        onValueChange = { outstandingPrincipal = it },
                        label = { Text("Current Outstanding Principal (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (!isFullForeclosure) {
                        OutlinedTextField(
                            value = lumpSum,
                            onValueChange = { lumpSum = it },
                            label = { Text("Lump Sum Part-payment (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    val p = outstandingPrincipal.toDoubleOrNull() ?: 0.0
                    val rAnnual = loan.interestRate ?: 0.0
                    val n = remainingMonths.toDouble()
                    val penaltyPct = loan.preclosurePenaltyPercent / 100.0

                    val r = (rAnnual / 12) / 100
                    val oldTotalInterest = unpaidSchedules.sumOf { it.interestPart }
                    val oldTotalGst = unpaidSchedules.sumOf { it.gstAmount }

                    if (isFullForeclosure && p > 0) {
                        // --- FULL FORECLOSURE MATH ---
                        val penaltyAmt = p * penaltyPct
                        val penaltyGst = penaltyAmt * 0.18
                        val totalToClose = p + penaltyAmt + penaltyGst

                        val netSavings = (oldTotalInterest + oldTotalGst) - (penaltyAmt + penaltyGst)
                        val savingsColor = if (netSavings > 0) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                        Text("Foreclosure Costs: Penalty ₹${String.format("%.0f", penaltyAmt)} + GST ₹${String.format("%.0f", penaltyGst)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.height(8.dp))

                        Text("Total to Close Today", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text("₹${String.format("%.2f", totalToClose)}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(if (netSavings > 0) "True Net Savings: ₹${String.format("%.0f", netSavings)}" else "Loss (Cheaper to keep EMI): ₹${String.format("%.0f", -netSavings)}", style = MaterialTheme.typography.bodyMedium, color = savingsColor, fontWeight = FontWeight.Bold)

                    } else if (!isFullForeclosure && p > 0 && rAnnual > 0 && n > 0) {
                        // --- PART-PAYMENT MATH ---
                        val l = lumpSum.toDoubleOrNull() ?: 0.0
                        if (l > 0) {
                            val penaltyAmt = l * penaltyPct
                            val penaltyGst = penaltyAmt * 0.18
                            val prepaymentCost = penaltyAmt + penaltyGst

                            val newPrincipal = p - l

                            if (newPrincipal <= 0) {
                                Text("This payment clears your entire loan! Switch to 'Full Foreclosure' mode to see exact closure metrics.", color = Color(0xFF4CAF50), fontWeight = FontWeight.Bold)
                            } else {
                                val baseEmi = unpaidSchedules.firstOrNull()?.let { it.principalPart + it.interestPart } ?: 0.0

                                // Scenario 1: Reduce Tenure
                                val newTenureExact = -(ln(1 - (newPrincipal * r) / baseEmi)) / ln(1 + r)
                                val newTenure = ceil(newTenureExact).toInt()
                                val monthsSaved = n.toInt() - newTenure
                                val newTotalInterest1 = (baseEmi * newTenureExact) - newPrincipal
                                val newTotalGst1 = if (loan.isCreditCardLoan) newTotalInterest1 * 0.18 else 0.0

                                val netSavings1 = (oldTotalInterest + oldTotalGst) - (newTotalInterest1 + newTotalGst1 + prepaymentCost)

                                // Scenario 2: Reduce EMI
                                val newEmi2 = newPrincipal * (r * (1 + r).pow(n)) / ((1 + r).pow(n) - 1)
                                val newTotalInterest2 = (newEmi2 * n) - newPrincipal
                                val newTotalGst2 = if (loan.isCreditCardLoan) newTotalInterest2 * 0.18 else 0.0
                                val emiReduction = baseEmi - newEmi2
                                val netSavings2 = (oldTotalInterest + oldTotalGst) - (newTotalInterest2 + newTotalGst2 + prepaymentCost)

                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                                Text("Hidden Bank Costs: Penalty ₹${String.format("%.0f", penaltyAmt)} + GST ₹${String.format("%.0f", penaltyGst)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                Spacer(modifier = Modifier.height(8.dp))

                                Text("Scenario A: Keep EMI, Reduce Tenure", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text("New Tenure: $newTenure months (Saved $monthsSaved months)", style = MaterialTheme.typography.bodySmall)
                                Text("True Net Savings: ₹${String.format("%.0f", netSavings1)}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)

                                Spacer(modifier = Modifier.height(12.dp))

                                Text("Scenario B: Reduce EMI, Keep Tenure", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text("New Base EMI: ₹${String.format("%.0f", newEmi2)} (Drops by ₹${String.format("%.0f", emiReduction)})", style = MaterialTheme.typography.bodySmall)
                                Text("True Net Savings: ₹${String.format("%.0f", netSavings2)}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCalculatorDialog = false }) { Text("Close") } }
        )
    }
}