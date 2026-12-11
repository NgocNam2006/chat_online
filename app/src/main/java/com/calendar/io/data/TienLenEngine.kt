package com.calendar.io.data

enum class TienLenComboType {
    INVALID,
    SINGLE,
    PAIR,
    TRIPLE,
    FOUR_OF_A_KIND,
    STRAIGHT,
    DOUBLE_SEQ
}

data class TienLenCombo(
    val type: TienLenComboType,
    val cards: List<Int>,
    val maxCard: Int
) {
    val size: Int get() = cards.size
}

/**
 * Bộ luật Tiến Lên Miền Nam (52 lá):
 * card = rank * 4 + suit
 * rank: 0=3, 1=4, 2=5, 3=6, 4=7, 5=8, 6=9, 7=10, 8=J, 9=Q, 10=K, 11=A, 12=2 (Heo)
 * suit: 0=♠, 1=♣, 2=♦, 3=♥
 * => Lá bài có giá trị số lớn hơn luôn mạnh hơn (3♠ = 0 nhỏ nhất, 2♥ = 51 lớn nhất).
 */
object TienLenEngine {
    private val RANKS = listOf("3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K", "A", "2")
    private val SUITS = listOf("♠", "♣", "♦", "♥")

    fun rankOf(card: Int): Int = card / 4
    fun suitOf(card: Int): Int = card % 4
    fun rankLabel(card: Int): String = RANKS.getOrElse(rankOf(card)) { "?" }
    fun suitSymbol(card: Int): String = SUITS.getOrElse(suitOf(card)) { "" }
    fun isRedSuit(card: Int): Boolean = suitOf(card) >= 2
    fun isTwo(card: Int): Boolean = rankOf(card) == 12

    fun cardDisplay(card: Int): String = "${rankLabel(card)}${suitSymbol(card)}"

    fun classify(rawCards: List<Int>): TienLenCombo {
        val cards = rawCards.distinct().sorted()
        if (cards.isEmpty()) return TienLenCombo(TienLenComboType.INVALID, emptyList(), -1)
        val n = cards.size
        val maxCard = cards.last()

        if (n == 1) return TienLenCombo(TienLenComboType.SINGLE, cards, maxCard)

        val ranks = cards.map { rankOf(it) }
        val allSameRank = ranks.all { it == ranks.first() }
        if (allSameRank) {
            return when (n) {
                2 -> TienLenCombo(TienLenComboType.PAIR, cards, maxCard)
                3 -> TienLenCombo(TienLenComboType.TRIPLE, cards, maxCard)
                4 -> TienLenCombo(TienLenComboType.FOUR_OF_A_KIND, cards, maxCard)
                else -> TienLenCombo(TienLenComboType.INVALID, cards, -1)
            }
        }

        // Sảnh: >= 3 lá liên tiếp, không chứa 2 (rank 12)
        if (n >= 3 && ranks.none { it == 12 } && ranks.distinct().size == n) {
            var isSeq = true
            for (i in 1 until n) {
                if (ranks[i] != ranks[i - 1] + 1) {
                    isSeq = false
                    break
                }
            }
            if (isSeq) return TienLenCombo(TienLenComboType.STRAIGHT, cards, maxCard)
        }

        // Đôi thông: >= 3 đôi liên tiếp (6, 8, 10, 12 lá), không chứa 2 (rank 12)
        if (n >= 6 && n % 2 == 0 && ranks.none { it == 12 }) {
            val pairCount = n / 2
            var ok = true
            for (p in 0 until pairCount) {
                if (ranks[p * 2] != ranks[p * 2 + 1]) {
                    ok = false
                    break
                }
                if (p > 0 && ranks[p * 2] != ranks[(p - 1) * 2] + 1) {
                    ok = false
                    break
                }
            }
            if (ok) return TienLenCombo(TienLenComboType.DOUBLE_SEQ, cards, maxCard)
        }

        return TienLenCombo(TienLenComboType.INVALID, cards, -1)
    }

    fun comboLabel(cards: List<Int>): String {
        val c = classify(cards)
        return when (c.type) {
            TienLenComboType.SINGLE -> "Lẻ ${cardDisplay(c.maxCard)}"
            TienLenComboType.PAIR -> "Đôi ${rankLabel(c.maxCard)}"
            TienLenComboType.TRIPLE -> "Sám cô ${rankLabel(c.maxCard)}"
            TienLenComboType.FOUR_OF_A_KIND -> "Tứ quý ${rankLabel(c.maxCard)}"
            TienLenComboType.STRAIGHT -> "Sảnh ${c.size} lá (${rankLabel(c.cards.first())}–${rankLabel(c.maxCard)})"
            TienLenComboType.DOUBLE_SEQ -> "${c.size / 2} đôi thông"
            TienLenComboType.INVALID -> ""
        }
    }

    fun canBeat(playCards: List<Int>, tableCards: List<Int>): Boolean {
        val play = classify(playCards)
        if (play.type == TienLenComboType.INVALID) return false
        if (tableCards.isEmpty()) return true

        val table = classify(tableCards)
        if (table.type == TienLenComboType.INVALID) return true

        // Cùng loại & cùng số lượng lá
        if (play.type == table.type && play.size == table.size) {
            return play.maxCard > table.maxCard
        }

        // Luật chặt Heo (2) & hàng đặc biệt
        val tableSingleTwo = table.type == TienLenComboType.SINGLE && isTwo(table.maxCard)
        val tablePairTwo = table.type == TienLenComboType.PAIR && isTwo(table.maxCard)
        val tableThreePairSeq = table.type == TienLenComboType.DOUBLE_SEQ && table.size == 6
        val tableFourKind = table.type == TienLenComboType.FOUR_OF_A_KIND

        val playThreePairSeq = play.type == TienLenComboType.DOUBLE_SEQ && play.size == 6
        val playFourPairSeq = play.type == TienLenComboType.DOUBLE_SEQ && play.size >= 8
        val playFourKind = play.type == TienLenComboType.FOUR_OF_A_KIND

        if (tableSingleTwo && (playThreePairSeq || playFourKind || playFourPairSeq)) return true
        if (tablePairTwo && (playFourKind || playFourPairSeq)) return true
        if (tableThreePairSeq && (playFourKind || playFourPairSeq)) return true
        if (tableFourKind && playFourPairSeq) return true

        return false
    }

    /**
     * AI Bot chọn nước đi hợp lệ nhỏ nhất để đánh hoặc trả về rỗng (Bỏ lượt).
     */
    fun chooseBotMove(handRaw: List<Int>, tableCards: List<Int>): List<Int> {
        val hand = handRaw.distinct().sorted()
        if (hand.isEmpty()) return emptyList()

        val byRank = hand.groupBy { rankOf(it) }

        // Đi đầu (lượt mới): ưu tiên sảnh -> đôi -> sám -> lẻ nhỏ nhất
        if (tableCards.isEmpty()) {
            val straights = findAllStraights(hand, minLen = 3)
            if (straights.isNotEmpty()) return straights.first()

            val lowPair = byRank.entries.sortedBy { it.key }.firstOrNull { it.value.size >= 2 && it.key < 12 }
            if (lowPair != null) return lowPair.value.take(2)

            val lowTriple = byRank.entries.sortedBy { it.key }.firstOrNull { it.value.size >= 3 }
            if (lowTriple != null) return lowTriple.value.take(3)

            return listOf(hand.first())
        }

        val table = classify(tableCards)
        val candidates = mutableListOf<List<Int>>()

        when (table.type) {
            TienLenComboType.SINGLE -> {
                hand.filter { it > table.maxCard }.forEach { candidates.add(listOf(it)) }
                if (isTwo(table.maxCard)) {
                    candidates.addAll(findFourOfAKinds(byRank))
                    candidates.addAll(findDoubleSeqs(byRank, 3))
                }
            }

            TienLenComboType.PAIR -> {
                byRank.values.filter { it.size >= 2 }.forEach { group ->
                    val sorted = group.sorted()
                    for (i in sorted.indices) {
                        for (j in i + 1 until sorted.size) {
                            val pair = listOf(sorted[i], sorted[j])
                            if (canBeat(pair, tableCards)) candidates.add(pair)
                        }
                    }
                }
                if (isTwo(table.maxCard)) {
                    candidates.addAll(findFourOfAKinds(byRank))
                    candidates.addAll(findDoubleSeqs(byRank, 4))
                }
            }

            TienLenComboType.TRIPLE -> {
                byRank.values.filter { it.size >= 3 }.forEach { group ->
                    val triple = group.sorted().take(3)
                    if (canBeat(triple, tableCards)) candidates.add(triple)
                }
            }

            TienLenComboType.FOUR_OF_A_KIND -> {
                findFourOfAKinds(byRank).filter { canBeat(it, tableCards) }.forEach { candidates.add(it) }
                findDoubleSeqs(byRank, 4).filter { canBeat(it, tableCards) }.forEach { candidates.add(it) }
            }

            TienLenComboType.STRAIGHT -> {
                findAllStraights(hand, minLen = table.size, exactLen = table.size)
                    .filter { canBeat(it, tableCards) }
                    .forEach { candidates.add(it) }
            }

            TienLenComboType.DOUBLE_SEQ -> {
                findDoubleSeqs(byRank, table.size / 2)
                    .filter { canBeat(it, tableCards) }
                    .forEach { candidates.add(it) }
                if (table.size == 6) {
                    candidates.addAll(findFourOfAKinds(byRank))
                    candidates.addAll(findDoubleSeqs(byRank, 4))
                }
            }

            TienLenComboType.INVALID -> return listOf(hand.first())
        }

        return candidates.minByOrNull { it.maxOrNull() ?: Int.MAX_VALUE } ?: emptyList()
    }

    private fun findFourOfAKinds(byRank: Map<Int, List<Int>>): List<List<Int>> {
        return byRank.entries.sortedBy { it.key }.filter { it.value.size == 4 }.map { it.value.sorted() }
    }

    private fun findDoubleSeqs(byRank: Map<Int, List<Int>>, pairCount: Int): List<List<Int>> {
        val pairRanks = byRank.entries.filter { it.key < 12 && it.value.size >= 2 }.map { it.key }.sorted()
        val results = mutableListOf<List<Int>>()
        for (i in 0..pairRanks.size - pairCount) {
            var ok = true
            for (k in 1 until pairCount) {
                if (pairRanks[i + k] != pairRanks[i + k - 1] + 1) {
                    ok = false
                    break
                }
            }
            if (ok) {
                val cards = mutableListOf<Int>()
                for (k in 0 until pairCount) {
                    cards.addAll(byRank[pairRanks[i + k]]!!.sorted().take(2))
                }
                results.add(cards.sorted())
            }
        }
        return results
    }

    private fun findAllStraights(hand: List<Int>, minLen: Int, exactLen: Int? = null): List<List<Int>> {
        val byRank = hand.filter { rankOf(it) < 12 }.groupBy { rankOf(it) }
        val ranks = byRank.keys.sorted()
        val results = mutableListOf<List<Int>>()
        val targetLen = exactLen ?: minLen
        if (ranks.size < targetLen) return emptyList()

        for (i in 0..ranks.size - targetLen) {
            var ok = true
            for (k in 1 until targetLen) {
                if (ranks[i + k] != ranks[i + k - 1] + 1) {
                    ok = false
                    break
                }
            }
            if (ok) {
                val seq = mutableListOf<Int>()
                for (k in 0 until targetLen) {
                    val list = byRank[ranks[i + k]]!!.sorted()
                    // Lá cuối lấy lá lớn nhất có thể khi chặn, còn lại lấy lá nhỏ nhất
                    seq.add(if (k == targetLen - 1 && exactLen != null) list.last() else list.first())
                }
                results.add(seq.sorted())
            }
        }
        return results
    }
}
