/*
 * From the repository root, run in Bash with JDK 17 and Kotlin/JVM 2.3.20.
 * The checkout must include the baseline commit 00cb408.
 *
 *   src=app/src/main/java/dev/burooj/speedbreaker
 *   out=$(mktemp -d)
 *   git show "00cb408:$src/enforcement/EnforcementEngine.kt" > "$out/EnforcementEngine.kt"
 *   for version in before after; do
 *     engine="$src/enforcement/EnforcementEngine.kt"
 *     if [[ $version == before ]]; then engine="$out/EnforcementEngine.kt"; fi
 *     kotlinc -jvm-target 17 "$engine" "$src/enforcement/EngineDecisions.kt" \
 *       "$src"/model/{Settings,Schedule,Redirects}.kt tools/enforcement/EnforcementBenchmark.kt \
 *       -include-runtime -d "$out/$version.jar"
 *   done
 *   for version in before after after before before after; do
 *     echo "$version"
 *     java -Xms256m -Xmx256m -jar "$out/$version.jar"
 *   done
 *
 * Each sample averages five batches of 2,000 updates, with 250 ms of simulated time
 * per update. A batch starts after Continue (app.0) or with a non-target foreground
 * app (other). It ends before the default 10-minute check-in. No pauses or schedules.
 * Timing includes copying the observation and draining decisions, and excludes Android services.
 * Columns show target count, foreground app, median ns/update and all nine samples.
 * For each workload, compare the median of the three JVM medians per version.
 */
package dev.burooj.speedbreaker.enforcement

import dev.burooj.speedbreaker.model.AppPolicy
import dev.burooj.speedbreaker.model.Settings
import java.time.ZoneId
import kotlin.random.Random

private val zone = ZoneId.of("America/New_York")
private const val start = 1781000000000L

private fun timeBatch(settings: Settings, visible: Set<String>, count: Int): Long {
    val engine = EnforcementEngine()
    val observation = Observation(visible, true, false, elapsedMs = 0L, epochMs = start, zoneId = zone)
    engine.update(settings, observation)
    engine.choose(Choice.Continue, settings, observation.copy(elapsedMs = 12_000, epochMs = start + 12_000))
    engine.takeDecisions()
    var checksum = 0
    val before = System.nanoTime()
    repeat(count) {
        val t = 12_250L + it * 250L
        val result = engine.update(settings, observation.copy(elapsedMs = t, epochMs = start + t))
        checksum += result.effects.size + result.pauses.size +
            (result.breaker?.breathSeconds ?: 0) + engine.takeDecisions().size
    }
    val duration = System.nanoTime() - before
    check(checksum == 0) { checksum }
    return duration / count
}

fun main() {
    val cases = listOf(1, 10, 50, 100).flatMap { n ->
        val settings = Settings(consentAccepted = true, apps = (0 until n).shuffled(Random(21)).associate {
            "app.$it" to AppPolicy()
        })
        listOf("other", "app.0").map { name -> settings to setOf(name) }
    }
    repeat(15) { cases.forEach { (settings, visible) -> timeBatch(settings, visible, 2_000) } }
    val results = cases.associateWith { mutableListOf<Long>() }
    repeat(9) { r ->
        for (case in cases.shuffled(Random(r))) {
            val (settings, visible) = case
            results.getValue(case).add((1..5).sumOf { timeBatch(settings, visible, 2_000) } / 5)
        }
    }
    for ((case, times) in results) {
        println("${case.first.apps.size} ${case.second.first()} ${times.sorted()[4]} ns $times")
    }
}
