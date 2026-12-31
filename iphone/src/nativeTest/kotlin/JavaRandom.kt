package java.util

class Random(seed: Int) { private val r = kotlin.random.Random(seed); fun nextInt() = r.nextInt(); fun nextInt(n: Int) = r.nextInt(n) }
