package com.umn.wezzon.ui.payment

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.umn.wezzon.data.CardBrand
import com.umn.wezzon.data.PaymentCardsRepository
import com.umn.wezzon.data.SavedCard

// -------------------------------
// PAYMENT SCREEN (FULL PAGE)
// -------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentScreen(
    cards: List<SavedCard>,
    selectedCardId: String?,
    onBack: () -> Unit,
    onSelectCard: (String) -> Unit,
    onRemoveCard: (String) -> Unit,
    onAddCard: (numberDigits: String, holder: String, expMonth: Int, expYear: Int, zipDigits: String) -> Unit
) {
    val context = LocalContext.current

    var numberDigits by rememberSaveable { mutableStateOf("") }      // digits only
    var holderInput by rememberSaveable { mutableStateOf("") }
    var expMonthInput by rememberSaveable { mutableStateOf("") }
    var expYearInput by rememberSaveable { mutableStateOf("") }
    var cvvInput by rememberSaveable { mutableStateOf("") }         // UI only (not stored)
    var zipDigits by rememberSaveable { mutableStateOf("") }        // ✅ NEW

    val detectedBrand = remember(numberDigits) {
        PaymentCardsRepository.detectBrand(numberDigits)
    }

    val expMonthInt = expMonthInput.toIntOrNull()
    val expYearInt = expYearInput.toIntOrNull()

    val canAddMore = cards.size < 5
    val zipOk = remember(zipDigits) { zipDigits.length == 5 || zipDigits.length == 9 }

    val isFormValid = remember(numberDigits, holderInput, expMonthInt, expYearInt, cvvInput, zipDigits) {
        numberDigits.length in 13..19 &&
                holderInput.isNotBlank() &&
                (expMonthInt != null && expMonthInt in 1..12) &&
                (expYearInt != null && expYearInt in 2024..2099) &&
                (cvvInput.filter(Char::isDigit).length in 3..4) &&
                zipOk
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Payment") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text(
                text = "Saved cards (${cards.size}/5)",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(10.dp))

            if (cards.isEmpty()) {
                Text(
                    text = "No cards yet. Add your first card below.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                cards.forEach { card ->
                    SavedCardRow(
                        card = card,
                        selected = card.id == selectedCardId,
                        onSelect = { onSelectCard(card.id) },
                        onRemove = { onRemoveCard(card.id) }
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }

            Spacer(Modifier.height(10.dp))
            Divider()
            Spacer(Modifier.height(14.dp))

            Text(
                text = "Add a new card",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(10.dp))

            // ✅ Card number field with brand ICON (not text)
            OutlinedTextField(
                value = numberDigits,
                onValueChange = { input ->
                    numberDigits = input.filter(Char::isDigit).take(19)
                },
                label = { Text("Card number") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                visualTransformation = CardNumberVisualTransformation,
                trailingIcon = { CardBrandIcon(brand = detectedBrand) }
            )

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = holderInput,
                onValueChange = { holderInput = it },
                label = { Text("Cardholder name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = expMonthInput,
                    onValueChange = { expMonthInput = it.filter(Char::isDigit).take(2) },
                    label = { Text("MM") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = expYearInput,
                    onValueChange = { expYearInput = it.filter(Char::isDigit).take(4) },
                    label = { Text("YYYY") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = cvvInput,
                    onValueChange = { cvvInput = it.filter(Char::isDigit).take(4) },
                    label = { Text("CVV") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(10.dp))

            // ✅ ZIP CODE field
            OutlinedTextField(
                value = formatZip(zipDigits),
                onValueChange = { input ->
                    zipDigits = input.filter(Char::isDigit).take(9) // 5 or 9
                },
                label = { Text("ZIP code") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                supportingText = {
                    if (zipDigits.isNotBlank() && !zipOk) {
                        Text("Enter 5 digits (12345) or 9 digits (12345-6789)")
                    }
                }
            )

            Spacer(Modifier.height(14.dp))

            Button(
                onClick = {
                    if (!canAddMore) {
                        Toast.makeText(context, "Maximum 5 cards reached.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (!isFormValid) {
                        Toast.makeText(context, "Please fill the form correctly.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    // ❗ positional args (function type)
                    onAddCard(
                        numberDigits,
                        holderInput.trim(),
                        expMonthInt!!,
                        expYearInt!!,
                        zipDigits
                    )

                    // Clear form
                    numberDigits = ""
                    holderInput = ""
                    expMonthInput = ""
                    expYearInput = ""
                    cvvInput = ""
                    zipDigits = ""
                },
                enabled = canAddMore,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (canAddMore) "Add card" else "Card limit reached")
            }
        }
    }
}

@Composable
private fun SavedCardRow(
    card: SavedCard,
    selected: Boolean,
    onSelect: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        tonalElevation = 2.dp,
        shadowElevation = 1.dp,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelect() }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = onSelect)

            Spacer(Modifier.width(10.dp))

            // ✅ Icon for saved card brand
            CardBrandIcon(brand = card.brand)

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "•••• ${card.last4}",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "Exp: ${card.expMonth.toString().padStart(2, '0')}/${card.expYear}  •  ${card.holderName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Delete, contentDescription = "Remove card")
            }
        }
    }
}

/**
 * Shows a card brand ICON (not text).
 *
 * Optional drawables:
 *  - res/drawable/ic_visa.png
 *  - res/drawable/ic_mastercard.png
 *  - res/drawable/ic_amex.png
 *  - res/drawable/ic_discover.png
 */
@Composable
private fun CardBrandIcon(brand: CardBrand) {
    val context = LocalContext.current

    val resName = when (brand) {
        CardBrand.VISA -> "ic_visa"
        CardBrand.MASTERCARD -> "ic_mastercard"
        CardBrand.AMEX -> "ic_amex"
        CardBrand.DISCOVER -> "ic_discover"
        CardBrand.UNKNOWN -> null
    }

    val resId = remember(resName) {
        resName?.let { context.resources.getIdentifier(it, "drawable", context.packageName) } ?: 0
    }

    if (resId != 0) {
        Image(
            painter = painterResource(id = resId),
            contentDescription = brand.name,
            modifier = Modifier.size(28.dp)
        )
    } else {
        Icon(
            imageVector = Icons.Filled.CreditCard,
            contentDescription = "Card",
            modifier = Modifier.size(28.dp)
        )
    }
}

private object CardNumberVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text.take(19)
        if (digits.isEmpty()) {
            return TransformedText(AnnotatedString(""), OffsetMapping.Identity)
        }

        val formatted = buildString {
            digits.forEachIndexed { index, digit ->
                if (index > 0 && index % 4 == 0) append(' ')
                append(digit)
            }
        }

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val safeOffset = offset.coerceIn(0, digits.length)
                return safeOffset + insertedSpacesBefore(safeOffset)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val safeOffset = offset.coerceIn(0, formatted.length)
                return formatted
                    .take(safeOffset)
                    .count(Char::isDigit)
                    .coerceAtMost(digits.length)
            }
        }

        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }
}

private fun insertedSpacesBefore(offset: Int): Int {
    if (offset <= 0) return 0
    return (offset - 1) / 4
}

private fun formatZip(digits: String): String {
    return when {
        digits.length <= 5 -> digits
        else -> digits.take(5) + "-" + digits.drop(5)
    }
}
