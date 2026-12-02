package app.pagereprise.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.random.Random

// A concept starts with a namespaced content edit, never a question CREATE. Older clients
// can carry the same journal and images without putting concepts in their question books.
private const val CONTENT = "concept/content/v1"
private val recallRound = digest("concept/recall/v1".toByteArray())
private val trashRound = digest("concept/trash/v1".toByteArray())
val Event.isConceptContent get() = kind == Kind.EDIT && base == CONTENT
private val Event.isRecall get() = kind == Kind.REVIEW && base == recallRound
private val eventOrder = compareBy<Event> { it.at }.thenBy { it.id }
val Body.conceptCue get() = title.ifBlank { knowledgePoint }

data class Concept(
    val id: String, val createdAt: Long, val versions: List<Event>, val remembered: Int,
    val forgotten: Int, val lastReview: Long?, val baseWeight: Double, val removals: List<Event> = emptyList()
) {
    val version get() = versions.last()
    val subject get() = version.value
    val body get() = requireNotNull(version.body)
    val cue get() = body.conceptCue
    val conflict get() = versions.distinctBy { it.value to it.body }.size > 1
    val label get() = cue.ifBlank { "图片知识点" }
    val trashed get() = removals.isNotEmpty()
    val expiresAt get() = removals.minOfOrNull { it.at }?.plus(TRASH_LIFETIME)

    fun trash(at: Long = System.currentTimeMillis()): Event {
        require(!trashed) { "这条知识点已移入回收站" }
        return Event(card = id, kind = Kind.TRASH, base = trashRound, at = at).checked()
    }

    fun restore(at: Long = System.currentTimeMillis()): Event {
        require(trashed && at < requireNotNull(expiresAt) && removals.all { at >= it.at }) { "这条知识点已超过恢复期限" }
        return Event(card = id, kind = Kind.RESTORE, refs = removals.map { it.id }, at = at).checked()
    }

    fun weight(today: LocalDate): Double {
        val days = ChronoUnit.DAYS.between(StudyDays.date(lastReview ?: createdAt), today).coerceIn(0, 14)
        return baseWeight * (1.0 + days / 14.0)
    }

    fun edit(subject: String, body: Body, parents: List<String> = versions.map { it.id }): Event {
        require(!trashed) { "这条知识点已移入回收站" }
        return Event(card = id, kind = Kind.EDIT, base = CONTENT, value = subject, body = body, refs = parents).checked()
    }

    fun rate(drawId: String, remembered: Boolean, at: Long = System.currentTimeMillis()): Event {
        require(!trashed) { "这条知识点已移入回收站" }
        return Event(id = drawId, card = id, kind = Kind.REVIEW, base = recallRound,
            value = if (remembered) "right" else "wrong", at = at).checked()
    }
}

object Concepts {
    private val weightFloorsByStreak = doubleArrayOf(2.0, 1.5, 1.0, 0.75, 0.5)

    fun create(subject: String, body: Body, at: Long = System.currentTimeMillis(), id: String = newId()): Event {
        return Event(id = id, card = id, kind = Kind.EDIT, base = CONTENT, value = subject, body = body, at = at).checked()
    }

    fun project(events: Collection<Event>) = events
        .groupBy { it.card }.values.mapNotNull(::concept)
        .sortedWith(compareByDescending<Concept> { it.createdAt }.thenBy { it.id })

    fun concept(input: List<Event>): Concept? {
        if (input.any { it.kind == Kind.PURGE }) return null
        val events = input.distinctBy { it.id }
        val content = events.filter { it.isConceptContent }
        val root = content.firstOrNull { it.id == it.card } ?: return null
        val replaced = content.flatMap { it.refs }.toSet()
        val versions = content.filterNot { it.id in replaced }.sortedWith(eventOrder)
        if (versions.isEmpty()) return null
        val reviews = events.filter { it.isRecall }.distinctBy { it.id }.sortedWith(eventOrder)
        var weight = 4.0
        var remembered = 0
        var streak = 0
        for (review in reviews) {
            if (review.value == "right") {
                remembered++
                streak = (streak + 1).coerceAtMost(weightFloorsByStreak.size)
                weight = maxOf(weight / 2, weightFloorsByStreak[streak - 1])
            } else {
                streak = 0
                weight = (weight * 2).coerceIn(8.0, 16.0)
            }
        }
        val restores = events.filter { it.kind == Kind.RESTORE }
        // Only an explicit restoration supersedes a deletion, including when an offline device edits or reviews.
        val removals = events.filter { mark ->
            mark.kind == Kind.TRASH && mark.base == trashRound && restores.none { restored ->
                mark.id in restored.refs && restored.at >= mark.at && restored.at < mark.at + TRASH_LIFETIME
            }
        }.sortedBy { it.id }
        return Concept(root.id, root.at, versions, remembered, reviews.size - remembered, reviews.lastOrNull()?.at, weight, removals)
    }

    fun draw(concepts: List<Concept>, subject: String?, previous: String?, today: LocalDate,
             random: Random = Random.Default): Concept? {
        val eligible = concepts.filter { !it.trashed && !it.conflict && (subject == null || subject == it.subject) }
        if (eligible.isEmpty()) return null
        val weights = eligible.map { item ->
            item.weight(today) * if (eligible.size > 1 && item.id == previous) 0.25 else 1.0
        }
        var ticket = random.nextDouble(weights.sum())
        for (index in eligible.indices) {
            ticket -= weights[index]
            if (ticket < 0) return eligible[index]
        }
        return eligible.last()
    }
}
