package com.trades84.botstockity

/**
 * Compares read-only DOM control snapshots by their stable DOM-path keys.
 * Values and all other serialized control fields are compared as part of each
 * snapshot payload; duplicate CSS classes therefore remain distinct controls.
 */
internal object DomDiagnosticDiff {
    fun changedKeys(
        before: Map<String, String>,
        after: Map<String, String>
    ): List<String> = (before.keys + after.keys)
        .filter { before[it] != after[it] }
        .sorted()
}
