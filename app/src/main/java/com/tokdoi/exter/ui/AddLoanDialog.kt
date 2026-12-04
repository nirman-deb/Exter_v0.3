package com.tokdoi.exter.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tokdoi.exter.data.*
import java.util.Calendar
import java.util.UUID
import kotlin.math.pow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddLoanDialog(
    loanToEdit: Loan? = null,
    onDismiss: () -> Unit,
    onSave: (Loan, List<LoanSchedule>) -> Unit
) {
    val context = LocalContext.current
    var lenderName by remember { mutableStateOf(loanToEdit?.lenderName ?: "") }
    var loanReferenceId by remember { mutableStateOf(loanToEdit?.loanReferenceId ?: "") }
    var totalPrincipal by remember { mutableStateOf(loanToEdit?.totalPrincipal?.toString() ?: "") }
    var interestRate by remember { mutableStateOf(loanToEdit?.interestRate?.toString() ?: "") }
    var emiDay by remember { mutableStateOf(loanToEdit?.emiDayOfMonth?.toString() ?: "5") }

    var isCreditCard by remember { mutableStateOf(loanToEdit?.isCreditCardLoan ?: false) }
    var penaltyPercent by remember { mutableStateOf(loanToEdit?.preclosurePenaltyPercent?.toString() ?: "3.0") }
    var selectedType by remember { mutableStateOf(loanToEdit?.loanType ?: LoanType.PERSONAL) }

    val currentCal = Calendar.getInstance()
    var startMonthIndex by remember { mutableIntStateOf((currentCal.get(Calendar.MONTH) + 1) % 12) }
    var startYear by remember { mutableStateOf(currentCal.get(Calendar.YEAR).toString()) }
    var expandedMonthDropdown by remember { mutableStateOf(false) }

    val monthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    var manualTenure by remember { mutableStateOf("") }

    val tempLoanId = remember { loanToEdit?.id ?: UUID.randomUUID().toString() }
    var parsedSchedules by remember { mutableStateOf<List<LoanSchedule>>(emptyList()) }
    var statusMessage by remember { mutableStateOf("") }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            statusMessage = "Analyzing schedule rows..."
            val dayInt = emiDay.toIntOrNull() ?: 5
            val yearInt = startYear.toIntOrNull() ?: currentCal.get(Calendar.YEAR)

            LoanParserUtil.parseScheduleImage(
                context = context,
                imageUri = it,
                loanId = tempLoanId,
                emiDayOfMonth = dayInt,
                startMonth = startMonthIndex,
                startYear = yearInt,
                onSuccess = { schedules ->
                    parsedSchedules = schedules
                    statusMessage = "Extracted ${schedules.size} monthly installments via OCR."
                },
                onError = { err -> statusMessage = err }
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (loanToEdit != null) "Edit Loan Details" else "Add Loan / EMI") },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = lenderName,
                        onValueChange = { lenderName = it },
                        label = { Text("Bank / Lender Name *") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = loanReferenceId,
                        onValueChange = { loanReferenceId = it },
                        label = { Text("Loan Reference / ID (Optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = totalPrincipal,
                            onValueChange = { totalPrincipal = it },
                            label = { Text("Principal (₹) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = interestRate,
                            onValueChange = { interestRate = it },
                            label = { Text("Interest Rate (%) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item { HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp)) }

                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isCreditCard, onCheckedChange = { isCreditCard = it })
                        Text("Credit Card EMI (Adds 18% GST)", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                item {
                    OutlinedTextField(
                        value = penaltyPercent,
                        onValueChange = { penaltyPercent = it },
                        label = { Text("Preclosure Penalty (%)") },
                        placeholder = { Text("e.g. 3.0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item { HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp)) }

                item {
                    OutlinedTextField(
                        value = emiDay,
                        onValueChange = { emiDay = it },
                        label = { Text("Payment Date (Day 1-28) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (loanToEdit == null) {
                    item {
                        Text("First EMI Due Date", style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExposedDropdownMenuBox(
                                expanded = expandedMonthDropdown,
                                onExpandedChange = { expandedMonthDropdown = !expandedMonthDropdown },
                                modifier = Modifier.weight(1f)
                            ) {
                                OutlinedTextField(
                                    value = monthNames[startMonthIndex],
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Start Month") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedMonthDropdown) },
                                    modifier = Modifier.menuAnchor()
                                )
                                ExposedDropdownMenu(
                                    expanded = expandedMonthDropdown,
                                    onDismissRequest = { expandedMonthDropdown = false }
                                ) {
                                    monthNames.forEachIndexed { index, name ->
                                        DropdownMenuItem(
                                            text = { Text(name) },
                                            onClick = {
                                                startMonthIndex = index
                                                expandedMonthDropdown = false
                                            }
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = startYear,
                                onValueChange = { startYear = it },
                                label = { Text("Start Year") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = manualTenure,
                            onValueChange = { manualTenure = it },
                            label = { Text("Tenure (Months) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    item {
                        Button(
                            onClick = {
                                val p = totalPrincipal.toDoubleOrNull() ?: 0.0
                                val rate = interestRate.toDoubleOrNull() ?: 0.0
                                val tenure = manualTenure.toIntOrNull() ?: 0
                                val dayInt = emiDay.toIntOrNull() ?: 5
                                val yearInt = startYear.toIntOrNull() ?: currentCal.get(Calendar.YEAR)
                                val safeDay = if (dayInt in 1..28) dayInt else 5

                                if (p > 0 && rate > 0 && tenure > 0) {
                                    val generated = mutableListOf<LoanSchedule>()
                                    val calendar = Calendar.getInstance()
                                    calendar.set(Calendar.YEAR, yearInt)
                                    calendar.set(Calendar.MONTH, startMonthIndex)
                                    calendar.set(Calendar.DAY_OF_MONTH, safeDay)

                                    val r = (rate / 12) / 100
                                    val baseEmi = p * (r * (1 + r).pow(tenure)) / ((1 + r).pow(tenure) - 1)
                                    var outstanding = p

                                    for (i in 1..tenure) {
                                        val interestPart = outstanding * r
                                        val principalPart = baseEmi - interestPart
                                        val gst = if (isCreditCard) interestPart * 0.18 else 0.0
                                        val finalEmi = baseEmi + gst
                                        outstanding -= principalPart

                                        val dueCal = calendar.clone() as Calendar
                                        dueCal.add(Calendar.MONTH, i - 1)

                                        generated.add(
                                            LoanSchedule(
                                                id = UUID.randomUUID().toString(),
                                                loanId = tempLoanId,
                                                installmentNumber = i,
                                                dueDate = dueCal.timeInMillis,
                                                principalPart = principalPart,
                                                interestPart = interestPart,
                                                gstAmount = gst,
                                                emiAmount = finalEmi,
                                                isPaid = false
                                            )
                                        )
                                    }
                                    parsedSchedules = generated
                                    statusMessage = "Algorithmic Math Complete: $tenure installments generated."
                                } else {
                                    statusMessage = "Error: Enter Principal, Interest %, and Tenure."
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Calculate Schedule via Math")
                        }
                    }

                    item {
                        OutlinedButton(
                            onClick = { photoPickerLauncher.launch("image/*") },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Scan Document (OCR - No GST Split)")
                        }
                    }

                    if (statusMessage.isNotEmpty()) {
                        item {
                            Text(text = statusMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }

                    if (parsedSchedules.isNotEmpty()) {
                        item { Text("Schedule Preview", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
                        itemsIndexed(parsedSchedules) { idx, item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Month #${item.installmentNumber}: ₹${String.format("%.2f", item.emiAmount)}", fontWeight = FontWeight.SemiBold)
                                    Text("P: ₹${String.format("%.0f", item.principalPart)} | I: ₹${String.format("%.0f", item.interestPart)} | GST: ₹${String.format("%.0f", item.gstAmount)}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                }
                                IconButton(onClick = {
                                    parsedSchedules = parsedSchedules.toMutableList().also { it.removeAt(idx) }
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val principal = totalPrincipal.toDoubleOrNull() ?: 0.0
                    val rate = interestRate.toDoubleOrNull() ?: 0.0
                    val penalty = penaltyPercent.toDoubleOrNull() ?: 0.0
                    val day = emiDay.toIntOrNull() ?: 5
                    val safeDay = if (day in 1..28) day else 5

                    if (lenderName.isNotBlank() && principal > 0 && (parsedSchedules.isNotEmpty() || loanToEdit != null)) {
                        val loan = Loan(
                            id = tempLoanId,
                            lenderName = lenderName,
                            totalPrincipal = principal,
                            remainingPrincipal = loanToEdit?.remainingPrincipal ?: principal,
                            interestRate = rate,
                            loanType = selectedType,
                            emiDayOfMonth = safeDay,
                            status = loanToEdit?.status ?: LoanStatus.ACTIVE,
                            startDate = loanToEdit?.startDate ?: System.currentTimeMillis(),
                            loanReferenceId = loanReferenceId,
                            isCreditCardLoan = isCreditCard,
                            preclosurePenaltyPercent = penalty
                        )
                        onSave(loan, parsedSchedules)
                    } else if (parsedSchedules.isEmpty() && loanToEdit == null) {
                        statusMessage = "Please Generate Schedule first."
                    }
                }
            ) { Text("Save Loan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}