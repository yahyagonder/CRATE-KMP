//
//  CompressedShares.kt
//  crate
//
//  Estimates per-file compressed sizes when a format only records one size for
//  many files (a solid 7z block, a single gzip stream).
//

package com.inkcreative.crate.engine

import com.inkcreative.crate.models.FileKind
import kotlin.math.roundToLong

object CompressedShares {
    /// Splits `packed` across files that were compressed together. Each file is
    /// weighted by its size and by how well its type usually compresses (the same
    /// model PACK's size estimate uses), and no file is given more than its own size.
    fun split(packed: Long, sizes: List<Long>, paths: List<String>): List<Long> {
        if (sizes.isEmpty()) return emptyList()
        val weights = sizes.indices.map { index ->
            val path = paths[index]
            val kind = FileKind.infer(path.split('/').lastOrNull { it.isNotEmpty() } ?: path)
            sizes[index].toDouble() * maxOf(0.02, 1 - kind.compressibility)
        }
        val shares = DoubleArray(sizes.size)
        var remaining = packed.toDouble()
        var open = sizes.indices.filter { sizes[it] > 0 }.toSet()

        // Hand out the budget by weight; a file that hits its own size is capped and
        // its excess goes back to the files that still have headroom.
        repeat(4) {
            if (remaining <= 0.5 || open.isEmpty()) return@repeat
            val total = open.sumOf { weights[it] }
            if (total <= 0) return@repeat
            var given = 0.0
            for (index in open) {
                val offer = remaining * weights[index] / total
                val take = minOf(offer, sizes[index] - shares[index])
                shares[index] += take
                given += take
            }
            remaining -= given
            open = open.filter { shares[it] < sizes[it] - 0.5 }.toSet()
        }
        return shares.map { it.roundToLong() }
    }
}
