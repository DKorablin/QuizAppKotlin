package com.dkorablin.quizapp.core.time

/**
 * Монотонные часы. На устройстве реализуются через `SystemClock.elapsedRealtime()`: они идут и в режиме сна
 * и не зависят от изменения системного времени (FR-16). В тестах подменяются управляемыми часами.
 */
fun interface Clock {
    /** Время в миллисекундах от произвольной, но неизменной точки отсчёта. */
    fun elapsedRealtimeMillis(): Long
}
