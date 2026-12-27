package aniyomi.lib.byseaccess

/**
 * Memory-hard proof of work required by Byse before playback: an input of `nonce:counter` bytes is
 * hashed into eight 32-bit words and the counter is accepted when the output has at least
 * [difficulty] leading zero bits.
 */
internal object BysePow {
    private const val MEMORY_WORDS = 512
    private const val MEMORY_MASK = MEMORY_WORDS - 1
    private const val MIX_ROUNDS = 2
    private const val OUTPUT_WORDS = 8
    private const val WORDS_PER_OUTPUT = MEMORY_WORDS / OUTPUT_WORDS
    private const val CHECK_INTERVAL = 1024L
    private const val DEFAULT_TIMEOUT_MS = 20_000L

    private const val INITIAL_CONSTANT = 2654435761L.toInt()
    private const val FINAL_CONSTANT = 2246822519L.toInt()

    private val initialState = intArrayOf(
        1779033703,
        3144134277L.toInt(),
        1013904242,
        2773480762L.toInt(),
    )

    /**
     * Finds a counter that satisfies the challenge, or returns null if none is found before
     * [timeoutMs] elapses.
     */
    fun solve(nonce: String, difficulty: Int, timeoutMs: Long = DEFAULT_TIMEOUT_MS): String? {
        if (difficulty <= 0) return "0"

        val hasher = Hasher()
        val deadline = System.currentTimeMillis() + timeoutMs
        var counter = 0L
        while (true) {
            if (hasher.digest("$nonce:$counter").countLeadingZeroBits() >= difficulty) {
                return counter.toString()
            }
            counter++
            if (counter % CHECK_INTERVAL == 0L && System.currentTimeMillis() > deadline) {
                return null
            }
        }
    }

    private class Hasher {
        private val state = initialState.copyOf()
        private val memory = IntArray(MEMORY_WORDS)
        private val output = IntArray(OUTPUT_WORDS)

        fun digest(input: String): IntArray {
            initialState.copyInto(state)
            for (byte in input.toByteArray(Charsets.ISO_8859_1)) {
                state[0] += byte.toInt() and 0xFF
                state[0] = Integer.rotateLeft(state[0], 7)
                quarterRound()
            }
            repeat(8) { quarterRound() }

            repeat(MEMORY_WORDS) { index ->
                quarterRound()
                memory[index] = state[0] xor state[2]
            }

            repeat(MIX_ROUNDS) {
                for (index in 0 until MEMORY_WORDS) {
                    val selected = memory[index] and MEMORY_MASK
                    var mixed = Integer.rotateLeft(memory[index] + memory[selected], 13)
                    mixed = mixed xor (memory[(index + 1) and MEMORY_MASK] * INITIAL_CONSTANT)
                    memory[index] = mixed
                    state[0] = state[0] xor mixed
                    quarterRound()
                }
            }

            for (word in 0 until OUTPUT_WORDS) {
                quarterRound()
                var mixed = state[0]
                val start = word * WORDS_PER_OUTPUT
                repeat(WORDS_PER_OUTPUT) { offset ->
                    val item = memory[start + offset]
                    mixed += item
                    mixed = Integer.rotateLeft(mixed, 5)
                    mixed = mixed xor (item * FINAL_CONSTANT)
                }
                output[word] = mixed xor state[2]
            }
            return output
        }

        private fun quarterRound() {
            state[0] += state[1]
            state[3] = Integer.rotateLeft(state[3] xor state[0], 16)
            state[2] += state[3]
            state[1] = Integer.rotateLeft(state[1] xor state[2], 12)
            state[0] += state[1]
            state[3] = Integer.rotateLeft(state[3] xor state[0], 8)
            state[2] += state[3]
            state[1] = Integer.rotateLeft(state[1] xor state[2], 7)
        }
    }

    private fun IntArray.countLeadingZeroBits(): Int {
        var total = 0
        for (word in this) {
            if (word != 0) return total + Integer.numberOfLeadingZeros(word)
            total += 32
        }
        return total
    }
}
