package com.umn.wezzon.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

data class SavedCard(
    val id: String,
    val brand: CardBrand,
    val last4: String,
    val expMonth: Int,
    val expYear: Int,
    val holderName: String,
    val zipDigits: String // ✅ NEW
)

enum class CardBrand { VISA, MASTERCARD, AMEX, DISCOVER, UNKNOWN }

private val Context.paymentDataStore by preferencesDataStore(name = "payment_cards")

class PaymentCardsRepository(
    private val context: Context
) {
    private object Keys {
        val COUNT = intPreferencesKey("cards_count")
        val SELECTED_ID = stringPreferencesKey("selected_card_id")

        fun id(i: Int) = stringPreferencesKey("card_${i}_id")
        fun brand(i: Int) = stringPreferencesKey("card_${i}_brand")
        fun last4(i: Int) = stringPreferencesKey("card_${i}_last4")
        fun expMonth(i: Int) = intPreferencesKey("card_${i}_exp_month")
        fun expYear(i: Int) = intPreferencesKey("card_${i}_exp_year")
        fun holder(i: Int) = stringPreferencesKey("card_${i}_holder")
        fun zip(i: Int) = stringPreferencesKey("card_${i}_zip") // ✅ NEW
    }

    val cards: Flow<List<SavedCard>> = context.paymentDataStore.data.map { prefs ->
        buildList {
            // Fixed slots 0..4
            for (i in 0 until 5) {
                val id = prefs[Keys.id(i)] ?: continue
                val brandStr = prefs[Keys.brand(i)] ?: CardBrand.UNKNOWN.name
                val last4 = prefs[Keys.last4(i)] ?: "0000"
                val expM = prefs[Keys.expMonth(i)] ?: 1
                val expY = prefs[Keys.expYear(i)] ?: 2000
                val holder = prefs[Keys.holder(i)] ?: ""
                val zip = prefs[Keys.zip(i)] ?: "" // ✅ NEW

                add(
                    SavedCard(
                        id = id,
                        brand = runCatching { CardBrand.valueOf(brandStr) }
                            .getOrElse { CardBrand.UNKNOWN },
                        last4 = last4,
                        expMonth = expM,
                        expYear = expY,
                        holderName = holder,
                        zipDigits = zip // ✅ NEW
                    )
                )
            }
        }
    }

    val selectedCardId: Flow<String?> = context.paymentDataStore.data.map { prefs ->
        prefs[Keys.SELECTED_ID]
    }

    suspend fun selectCard(cardId: String) {
        context.paymentDataStore.edit { prefs ->
            prefs[Keys.SELECTED_ID] = cardId
        }
    }

    suspend fun removeCard(cardId: String) {
        context.paymentDataStore.edit { prefs ->
            // Remove matching slot
            for (i in 0 until 5) {
                if (prefs[Keys.id(i)] == cardId) {
                    prefs.remove(Keys.id(i))
                    prefs.remove(Keys.brand(i))
                    prefs.remove(Keys.last4(i))
                    prefs.remove(Keys.expMonth(i))
                    prefs.remove(Keys.expYear(i))
                    prefs.remove(Keys.holder(i))
                    prefs.remove(Keys.zip(i)) // ✅ NEW
                    break
                }
            }

            // Fix selected id if needed
            val selected = prefs[Keys.SELECTED_ID]
            if (selected == cardId) {
                var newSelected: String? = null
                for (i in 0 until 5) {
                    val id = prefs[Keys.id(i)]
                    if (id != null) {
                        newSelected = id
                        break
                    }
                }
                if (newSelected == null) prefs.remove(Keys.SELECTED_ID)
                else prefs[Keys.SELECTED_ID] = newSelected
            }

            // Recompute count
            var count = 0
            for (i in 0 until 5) if (prefs[Keys.id(i)] != null) count++
            prefs[Keys.COUNT] = count
        }
    }

    /**
     * Stores only: brand + last4 + expiry + holder + zip.
     * (No server validation.)
     */
    suspend fun addCard(
        fullNumberDigits: String,
        holderName: String,
        expMonth: Int,
        expYear: Int,
        zipDigits: String // ✅ NEW
    ): Result<Unit> {
        val digits = fullNumberDigits.filter(Char::isDigit).take(19)
        val brand = detectBrand(digits)
        val last4 = digits.takeLast(4)

        return runCatching {
            context.paymentDataStore.edit { prefs ->
                var slot: Int? = null
                for (i in 0 until 5) {
                    if (prefs[Keys.id(i)] == null) {
                        slot = i
                        break
                    }
                }
                if (slot == null) error("Max 5 cards reached")

                val id = UUID.randomUUID().toString()
                val i = slot!!

                prefs[Keys.id(i)] = id
                prefs[Keys.brand(i)] = brand.name
                prefs[Keys.last4(i)] = last4
                prefs[Keys.expMonth(i)] = expMonth
                prefs[Keys.expYear(i)] = expYear
                prefs[Keys.holder(i)] = holderName
                prefs[Keys.zip(i)] = zipDigits // ✅ NEW

                // Auto-select first card if nothing selected
                if (prefs[Keys.SELECTED_ID].isNullOrBlank()) {
                    prefs[Keys.SELECTED_ID] = id
                }

                // Recompute count
                var count = 0
                for (k in 0 until 5) if (prefs[Keys.id(k)] != null) count++
                prefs[Keys.COUNT] = count
            }
        }
    }

    suspend fun clearAll() {
        context.paymentDataStore.edit { it.clear() }
    }

    companion object {
        fun detectBrand(numberDigits: String): CardBrand {
            val n = numberDigits.filter(Char::isDigit)
            if (n.isEmpty()) return CardBrand.UNKNOWN

            // VISA: 4..., 13..19 digits
            if (n.startsWith("4") && n.length in 13..19) return CardBrand.VISA

            // AMEX: 34/37, 15 digits
            if ((n.startsWith("34") || n.startsWith("37")) && n.length == 15) return CardBrand.AMEX

            // DISCOVER: 6011, 65, 644-649, 16..19 digits
            if (n.startsWith("6011") || n.startsWith("65") ||
                (n.length >= 3 && n.take(3).toIntOrNull() in 644..649)
            ) {
                if (n.length in 16..19) return CardBrand.DISCOVER
            }

            // MASTERCARD: 51-55 (16)
            val first2 = n.take(2).toIntOrNull()
            if (first2 in 51..55 && n.length == 16) return CardBrand.MASTERCARD

            // MASTERCARD: 2221-2720 (16)
            val first4 = n.take(4).toIntOrNull()
            if (first4 in 2221..2720 && n.length == 16) return CardBrand.MASTERCARD

            return CardBrand.UNKNOWN
        }
    }
}
