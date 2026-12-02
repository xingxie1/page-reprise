package app.pagereprise.core

import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class ConceptsTest {
    private val day = LocalDate.of(2026, 11, 25)
    private val at = day.atTime(12, 0).atZone(StudyDays.zone).toInstant().toEpochMilli()
    private fun note(subject: String) = Concepts.create(subject, Body(title = Subjects.name(subject)), at)

    @Test fun minimumWeightRequiresFiveConsecutiveRemembers() {
        val history = mutableListOf(note("math"))
        val original = Concepts.concept(history)!!
        fun rate(remembered: Boolean): Double {
            history += original.rate(newId(), remembered, at + history.size)
            return Concepts.project((history + history).reversed()).single().baseWeight
        }

        assertEquals(4.0, original.baseWeight, 0.0)
        assertEquals(listOf(2.0, 1.5, 1.0, 0.75), List(4) { rate(true) })
        assertEquals(8.0, rate(false), 0.0)
        assertEquals(listOf(4.0, 2.0, 1.0, 0.75, 0.5, 0.5), List(6) { rate(true) })
        assertEquals(8.0, rate(false), 0.0)
        assertEquals(16.0, rate(false), 0.0)
        assertEquals(listOf(8.0, 4.0, 2.0, 1.0, 0.5), List(5) { rate(true) })
    }

    @Test fun reviewsSurviveReplaysAndNeverEnterQuestionSchedules() {
        val root = note("math")
        val seed = Concepts.concept(listOf(root))!!
        val question = Event.create("math", Body(title = "题面").withManualTopic("错题标签"), at)
        val votes = List(5) { seed.rate(newId(), true, at + it) }
        val all = listOf(question, root) + votes
        val concept = Concepts.project((all + all).shuffled(Random(5))).single()
        assertEquals(5, concept.remembered)
        assertEquals(0.5, concept.weight(day), 0.0)
        assertEquals(0.75, concept.weight(day.plusDays(7)), 0.0)
        assertEquals(1.0, concept.weight(day.plusDays(70)), 0.0)
        assertEquals(0.5, concept.weight(day.minusDays(2)), 0.0)
        assertEquals(listOf(question.id), Library.project(all).map { it.id })
        assertEquals(listOf(question.id), Library.due(Library.project(all), day.plusDays(2)).map { it.id })
        val missed = concept.rate(newId(), false, at + 7)
        val firstMiss = Concepts.project(all + missed).single()
        assertEquals(8.0, firstMiss.baseWeight, 0.0)
        val more = List(3) { firstMiss.rate(newId(), false, at + 8 + it) }
        val weak = Concepts.project(all + missed + more).single()
        assertEquals(16.0, weak.baseWeight, 0.0)
        assertEquals(4, weak.forgotten)
        assertNull(Library.card(listOf(root, missed)))
        assertTrue(Concepts.project(listOf(question)).isEmpty())
    }

    @Test fun weightedDrawRespectsScopeRecencyAndThePreviousCardEvenWithTwoCards() {
        val a = note("math")
        val b = note("english")
        val new = Concepts.concept(listOf(a))!!
        val weak = Concepts.concept(listOf(b))!!
        val pool = Concepts.project(listOf(a, b, weak.rate(newId(), false, at)))
        val rng = Random(43)
        fun probability(previous: String?) = (1..12000).count { Concepts.draw(pool, null, previous, day, rng)?.id == b.id } / 12000.0
        assertEquals(2.0 / 3, probability(null), 0.02)
        assertEquals(1.0 / 3, probability(b.id), 0.02)
        assertEquals(new, Concepts.draw(pool, "math", new.id, day, rng))
        assertNull(Concepts.draw(pool, "cs-os", null, day, rng))
        assertNull(Concepts.draw(emptyList(), null, null, day, rng))
    }

    @Test fun editingOrResolvingAConcurrentChangePreservesBothDevicesFeedback() {
        val root = note("cs-os")
        val original = Concepts.concept(listOf(root))!!
        val a = original.edit("cs-os", Body(title = "死锁条件"))
        val b = original.edit("cs-net", Body(title = "拥塞控制"))
        val one = original.rate(newId(), true, at + 1)
        val two = original.rate(newId(), false, at + 2)
        val events = listOf(root, a, b, one, two)
        val conflict = Concepts.project(events.reversed()).single()
        assertTrue(conflict.conflict)
        assertNull(Concepts.draw(listOf(conflict), null, null, day))
        val choice = conflict.edit(a.value, a.body!!)
        val fixed = Concepts.project(events + events + choice).single()
        assertFalse(fixed.conflict)
        assertEquals("cs-os", fixed.subject)
        assertEquals("死锁条件", fixed.cue)
        assertEquals(1, fixed.remembered)
        assertEquals(1, fixed.forgotten)
    }

    @Test fun deletionSurvivesOfflineEditsAndRestoresTheSameContentAndFeedback() {
        val root = note("cs-os")
        val seed = Concepts.concept(listOf(root))!!
        val mark = seed.trash(at + 10)
        val edit = seed.edit("cs-os", Body(title = "死锁", solution = "四个必要条件"))
        val vote = seed.rate(newId(), false, at + 20)
        val history = listOf(root, mark, edit, vote)
        val removed = Concepts.project((history + history).reversed()).single()
        assertTrue(removed.trashed)
        assertEquals(mark.at + TRASH_LIFETIME, removed.expiresAt)
        assertNull(Concepts.draw(listOf(removed), null, null, day))
        assertThrows(IllegalArgumentException::class.java) { removed.rate(newId(), true) }
        assertThrows(IllegalArgumentException::class.java) { removed.edit("math", Body(title = "过时编辑")) }
        val restoration = removed.restore(mark.at + TRASH_LIFETIME - 1)
        val restored = Concepts.project(history + restoration + restoration).single()
        assertFalse(restored.trashed)
        assertEquals("死锁", restored.cue)
        assertEquals(1, restored.forgotten)
        assertEquals(8.0, restored.baseWeight, 0.0)
        assertEquals(restored, Concepts.draw(listOf(restored), "cs-os", null, day))
        assertThrows(IllegalArgumentException::class.java) { removed.restore(mark.at + TRASH_LIFETIME) }
        assertTrue(Concepts.project(history + restoration.copy(at = mark.at + TRASH_LIFETIME)).single().trashed)
        assertTrue(Library.project(history + restoration).isEmpty())
    }

    @Test fun concurrentDeletesRequireExplicitRestorationAndPurgesWinOverOldBackups() {
        val root = note("math")
        val seed = Concepts.concept(listOf(root))!!
        val one = seed.trash(at + 1)
        val two = seed.trash(at + 2)
        val restoredOne = Concepts.concept(listOf(root, one))!!.restore(at + 3)
        val history = listOf(root, one, two, restoredOne)
        val partial = Concepts.project(history).single()
        assertTrue(partial.trashed)
        assertEquals(listOf(two), partial.removals)
        val restoredBoth = partial.restore(at + 4)
        assertFalse(Concepts.project(history + restoredBoth).single().trashed)
        val purge = Event(id = root.id, card = root.id, kind = Kind.PURGE, at = two.at + TRASH_LIFETIME)
        for (events in listOf(history + purge, listOf(purge) + history + restoredBoth)) {
            assertTrue(Concepts.project(events).isEmpty())
            assertNull(Concepts.concept(events))
        }
    }
}
