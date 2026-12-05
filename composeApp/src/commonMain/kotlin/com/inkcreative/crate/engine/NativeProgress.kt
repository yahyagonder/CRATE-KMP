//
//  NativeProgress.kt
//  crate
//
//  The callback native engines report decode/encode progress through.
//

package com.inkcreative.crate.engine

/// Called from native code, possibly on a library's own worker thread, with a value in 0…1.
fun interface NativeProgress {
    fun report(value: Double)
}
