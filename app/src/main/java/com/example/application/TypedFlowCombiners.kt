package com.example.application

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Helper `combine` bertipe kuat untuk menggabungkan >5 Flow tanpa `Array<Any?>`
 * maupun `@Suppress("UNCHECKED_CAST")`.
 */
private data class PairHolder<A, B>(val first: A, val second: B)
private data class TripleHolder<A, B, C>(val first: A, val second: B, val third: C)
private data class QuadHolder<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
private data class QuintHolder<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)

internal fun <T1, T2, T3, T4, T5, T6, R> combine6(
    f1: Flow<T1>,
    f2: Flow<T2>,
    f3: Flow<T3>,
    f4: Flow<T4>,
    f5: Flow<T5>,
    f6: Flow<T6>,
    transform: suspend (T1, T2, T3, T4, T5, T6) -> R
): Flow<R> = combine(
    combine(f1, f2, f3, ::TripleHolder),
    combine(f4, f5, f6, ::TripleHolder)
) { a, b ->
    transform(a.first, a.second, a.third, b.first, b.second, b.third)
}

internal fun <T1, T2, T3, T4, T5, T6, T7, R> combine7(
    f1: Flow<T1>,
    f2: Flow<T2>,
    f3: Flow<T3>,
    f4: Flow<T4>,
    f5: Flow<T5>,
    f6: Flow<T6>,
    f7: Flow<T7>,
    transform: suspend (T1, T2, T3, T4, T5, T6, T7) -> R
): Flow<R> = combine(
    combine(f1, f2, f3, f4, ::QuadHolder),
    combine(f5, f6, f7, ::TripleHolder)
) { a, b ->
    transform(a.first, a.second, a.third, a.fourth, b.first, b.second, b.third)
}

internal fun <T1, T2, T3, T4, T5, T6, T7, T8, T9, R> combine9(
    f1: Flow<T1>,
    f2: Flow<T2>,
    f3: Flow<T3>,
    f4: Flow<T4>,
    f5: Flow<T5>,
    f6: Flow<T6>,
    f7: Flow<T7>,
    f8: Flow<T8>,
    f9: Flow<T9>,
    transform: suspend (T1, T2, T3, T4, T5, T6, T7, T8, T9) -> R
): Flow<R> = combine(
    combine(f1, f2, f3, f4, f5, ::QuintHolder),
    combine(f6, f7, f8, f9, ::QuadHolder)
) { a, b ->
    transform(
        a.first, a.second, a.third, a.fourth, a.fifth,
        b.first, b.second, b.third, b.fourth
    )
}

internal fun <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, R> combine10(
    f1: Flow<T1>,
    f2: Flow<T2>,
    f3: Flow<T3>,
    f4: Flow<T4>,
    f5: Flow<T5>,
    f6: Flow<T6>,
    f7: Flow<T7>,
    f8: Flow<T8>,
    f9: Flow<T9>,
    f10: Flow<T10>,
    transform: suspend (T1, T2, T3, T4, T5, T6, T7, T8, T9, T10) -> R
): Flow<R> = combine(
    combine(f1, f2, f3, f4, f5, ::QuintHolder),
    combine(f6, f7, f8, f9, f10, ::QuintHolder)
) { a, b ->
    transform(
        a.first, a.second, a.third, a.fourth, a.fifth,
        b.first, b.second, b.third, b.fourth, b.fifth
    )
}
