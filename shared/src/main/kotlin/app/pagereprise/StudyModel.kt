package app.pagereprise

import androidx.compose.runtime.*
import app.pagereprise.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.time.LocalDate

enum class Page { HOME, TODAY, BOOK, REVIEW, DETAIL, EDITOR, SETTINGS, ISSUES, TRASH, CONCEPTS, CONCEPT_LIBRARY, CONCEPT_DETAIL, CONCEPT_REVIEW, CONCEPT_TRASH }
data class Turn(val card: String, val round: String, val subject: String, val focus: Boolean) {
    constructor(card: Card) : this(card.id, card.round, card.subject, card.plan.focus)
}
data class ConceptDraw(val concept: String, val version: String, val id: String = newId(), val remembered: Boolean? = null)
data class AnswerShare(val editorId: String, val serial: Int)
data class ViewedPhoto(val hash: String, val label: String)
data class ReadingPage(val answer: Boolean, val hash: String)
private data class SharedImages(val account: String, val files: List<InputFile>, val concept: Boolean, val readingTicket: Long?)
data class Editor(val draft: String = newId(), val card: String? = null, val subject: String = "",
    val body: Body = Body(), val parents: List<String> = emptyList(), val back: Page = Page.HOME, val concept: Boolean = false)
private data class LibrarySnapshot(val cards: List<Card>, val concepts: List<Concept>, val drafts: List<Draft>, val pending: Int)

internal fun syncFailureMessage(failure: Exception): String {
    val reason = when (failure) {
        is javax.net.ssl.SSLException -> "无法建立安全连接，请检查网络、系统代理和证书。"
        is java.net.SocketTimeoutException -> "连接超时，请检查网络后重试。"
        is java.net.UnknownHostException, is java.net.SocketException -> "无法连接服务器，请检查网络和系统代理。"
        else -> failure.localizedMessage?.takeIf { it.isNotBlank() } ?: "请稍后重试。"
    }
    return "同步失败 · " + reason
}

class StudyModel(private val platform: StudyPlatform, private val scope: CoroutineScope,
    private val reader: ImageTranscriber = DeepSeekReader()) {
    private val store = platform.store
    private val vault = platform.vault
    private val prefs = platform.prefs
    val updates = platform.updates(scope)
    val canInstallUpdate get() = updates?.let { it.active && ready && !busy && !syncing && viewedPhoto == null &&
        (page == Page.HOME || page == Page.SETTINGS) } == true
    private val cloud = Cloud()
    private val guest = prefs.getString("guest", null) ?: ("local:" + newId()).also { prefs.putString("guest", it) }
    var session by mutableStateOf(runCatching { vault.read() }.getOrNull()); private set
    val owner get() = session?.owner ?: guest
    var hasReadingKey by mutableStateOf(runCatching { vault.readingKey(owner) != null }.getOrDefault(false)); private set
    private val choicePreference get() = "auto-transcribe:" + owner
    private fun savedReadingChoice() = prefs.getLong(choicePreference, if (hasReadingKey) 1L else 0L) != 0L
    private var readingChoice by mutableStateOf(savedReadingChoice())
    private val conceptChoicePreference get() = "auto-transcribe-concepts:" + owner
    private var conceptReadingChoice by mutableStateOf(prefs.getLong(conceptChoicePreference, 0L) != 0L)
    fun automaticReadingFor(concept: Boolean) = hasReadingKey && if (concept) conceptReadingChoice else readingChoice
    val automaticReading get() = automaticReadingFor(page == Page.EDITOR && editor.concept)
    private var readingRevision = 0L
    private fun readingTicket(concept: Boolean = page == Page.EDITOR && editor.concept) = readingRevision.takeIf { automaticReadingFor(concept) }
    fun setAutomaticReading(enabled: Boolean, concept: Boolean = page == Page.EDITOR && editor.concept) {
        prefs.putLong(if (concept) conceptChoicePreference else choicePreference, if (enabled) 1L else 0L)
        if (enabled != (if (concept) conceptReadingChoice else readingChoice)) readingRevision++
        if (concept) conceptReadingChoice = enabled else readingChoice = enabled
        if (!enabled) stopReading()
    }
    var darkMode by mutableStateOf(prefs.getLong("dark-mode", 0L) == 1L); private set
    private var warmPaper by mutableStateOf(prefs.getLong("warm-paper", 1L) == 1L)
    internal val readingTone get() = when {
        darkMode -> ReadingTone.NIGHT
        warmPaper -> ReadingTone.PAPER
        else -> ReadingTone.WHITE
    }
    fun changeDarkMode(enabled: Boolean) {
        prefs.putLong("dark-mode", if (enabled) 1L else 0L)
        darkMode = enabled
    }

    internal fun selectReadingTone(tone: ReadingTone) {
        if (tone != ReadingTone.NIGHT) {
            warmPaper = tone == ReadingTone.PAPER
            prefs.putLong("warm-paper", if (warmPaper) 1L else 0L)
        }
        changeDarkMode(tone == ReadingTone.NIGHT)
    }

    var readingSize by mutableIntStateOf(prefs.getLong("reading-size", 17).toInt().coerceIn(15, 25)); private set
    fun resizeReading(step: Int) {
        readingSize = (readingSize + step).coerceIn(15, 25)
        prefs.putLong("reading-size", readingSize.toLong())
    }
    private val readingLane = Semaphore(1)
    private val readingJobs = mutableStateMapOf<ReadingPage, Job>()
    private val readingErrors = mutableStateMapOf<ReadingPage, String>()
    val readingCount get() = readingJobs.size
    fun readingError(page: ReadingPage) = readingErrors[page]
    fun recognizing(page: ReadingPage) = page in readingJobs
    val media get() = platform.media(owner)
    var cards by mutableStateOf(emptyList<Card>()); private set
    var concepts by mutableStateOf(emptyList<Concept>()); private set
    var discardedConcepts by mutableStateOf(emptyList<Concept>()); private set
    var conceptSubject by mutableStateOf<String?>(null); private set
    var selectedConcept by mutableStateOf(""); private set
    var conceptDraw by mutableStateOf<ConceptDraw?>(null); private set
    var discarded by mutableStateOf(emptyList<Card>()); private set
    var drafts by mutableStateOf(emptyList<Draft>()); private set
    var pending by mutableIntStateOf(0); private set
    var ready by mutableStateOf(false); private set
    var busy by mutableStateOf(false); private set
    var syncing by mutableStateOf(false); private set
    var syncFailed by mutableStateOf(false); private set
    var syncText by mutableStateOf(""); private set
    var lastSync by mutableLongStateOf(0); private set
    var message by mutableStateOf<String?>(null)
    var today by mutableStateOf(StudyDays.today())
    private var currentPage by mutableStateOf(Page.HOME)
    var page: Page
        get() = currentPage
        private set(value) {
            if (currentPage == Page.EDITOR && value != Page.EDITOR) {
                clearReadingTasks()
                MediaFiles.protect(owner, null)
            }
            currentPage = value
        }
    var subject by mutableStateOf("math"); private set
    var focus by mutableStateOf(false); private set
    var selected by mutableStateOf(""); private set
    internal var bookEntry by mutableStateOf<String?>(null); private set
    var queue by mutableStateOf(emptyList<Turn>()); private set
    var manual by mutableStateOf(false); private set
    internal var reviewTotal by mutableIntStateOf(0); private set
    internal var reviewed by mutableIntStateOf(0); private set
    private var currentEditor by mutableStateOf(Editor())
    var editor: Editor
        get() = currentEditor
        private set(value) {
            if (value.draft != currentEditor.draft) clearReadingTasks()
            currentEditor = value
            MediaFiles.protect(owner, value.body)
        }
    var preview by mutableStateOf<Staged?>(null); private set
    var mediaRevision by mutableIntStateOf(0); private set
    var answerShare by mutableStateOf<AnswerShare?>(null); private set
    var viewedPhoto by mutableStateOf<ViewedPhoto?>(null); private set
    fun viewPhoto(hash: String, label: String) { viewedPhoto = ViewedPhoto(hash, label) }
    fun closePhoto() { viewedPhoto = null }
    val serviceAddress get() = prefs.getString("service-site", "").orEmpty()
    val publishableKey get() = prefs.getString("service-public-key", "").orEmpty()
    private var refreshNumber = 0
    private var again = false
    private val shares = ArrayDeque<SharedImages>()
    val selectable = Subjects.selectable
    val subjects get() = if ((cards + discarded).any { it.subject == "cs" }) Subjects.all.keys.toList() else selectable
    val dueCards by derivedStateOf { Library.due(cards, today) }
    val waitingForLibrary get() = !ready || (session != null && lastSync == 0L && cards.isEmpty())
    private var reviewOrigin = Page.BOOK
    val book get() = Library.book(cards, subject, focus)
    internal val reviewFromBook get() = reviewOrigin == Page.BOOK
    internal val canContinueReview get() = if (reviewFromBook) book.any { it.due(today) } else dueCards.isNotEmpty()

    private var expiryJob: Job? = null

    init {
        scope.launch { reload() }
        scope.launch {
            while (isActive) {
                today = StudyDays.today()
                val midnight = today.plusDays(1).atStartOfDay(StudyDays.zone).toInstant().toEpochMilli()
                delay((midnight - System.currentTimeMillis()).coerceIn(30L, 60000L))
            }
        }
    }

    private suspend fun reload() {
        val scope = owner
        val ticket = ++refreshNumber
        val snapshot = withContext(Dispatchers.IO) {
            store.maintain(scope)?.let { platform.scheduleCleanup(scope, it) }
            val rows = store.dao.entries(scope)
            val events = rows.map { Codec.decode(it.payload) }
            LibrarySnapshot(Library.project(events), Concepts.project(events), store.dao.drafts(scope), rows.count { it.pending })
        }
        if (owner != scope || ticket != refreshNumber) return
        cards = snapshot.cards.filterNot { it.trashed }
        discarded = snapshot.cards.filter { (it.expiresAt ?: 0L) > System.currentTimeMillis() }
        concepts = snapshot.concepts.filterNot { it.trashed }
        discardedConcepts = snapshot.concepts.filter { (it.expiresAt ?: 0L) > System.currentTimeMillis() }
        if (conceptDraw != null && concepts.none { it.id == conceptDraw?.concept }) {
            conceptDraw = null
            conceptRevealed = false
        }
        expiryJob?.cancel()
        (discarded.mapNotNull { it.expiresAt } + discardedConcepts.mapNotNull { it.expiresAt }).minOrNull()?.let { next ->
            expiryJob = this.scope.launch {
                delay((next - System.currentTimeMillis()).coerceAtLeast(1))
                if (owner == scope) reload()
            }
        }
        drafts = snapshot.drafts
        pending = snapshot.pending
        lastSync = prefs.getLong("synced:" + scope, 0)
        ready = true
    }

    private fun perform(work: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { work() }
            catch (failure: CancellationException) { throw failure }
            catch (failure: Exception) { message = failure.localizedMessage ?: "操作失败，请重试" }
            finally { busy = false; receiveNextShare() }
        }
    }

    fun foreground() {
        updates?.foreground()
        today = StudyDays.today()
        scope.launch { reload() }
        sync()
    }
    fun openTrash() { if (!focus) page = Page.TRASH }
    fun deleteCard(card: Card) = perform {
        store.act(owner, card.id) { fresh ->
            require(fresh.subject == card.subject && fresh.scoreVersion == card.scoreVersion) { "题目已更新，请重新确认" }
            fresh.trash()
        }
        updated(); openBook(card.subject, false); message = "已移入回收站，7 天内可以恢复"
    }
    fun restoreCard(card: Card) = perform {
        store.act(owner, card.id, allowTrashed = true) { fresh -> fresh.restore() }
        updated(); message = "已恢复到" + Subjects.name(card.subject) + "普通本"
    }

    fun sync() {
        val auth = session ?: return
        if (syncing) { again = true; return }
        syncFailed = false
        syncing = true
        scope.launch {
            try {
                do {
                    again = false
                    syncText = "正在同步…"
                    val current = withContext(Dispatchers.IO) { cloud.fresh(requireNotNull(session)) }
                    check(current.owner == auth.owner && auth.owner == owner)
                    if (session != current) { vault.write(current); session = current }
                    val files = media
                    withContext(Dispatchers.IO) {
                        cloud.sync(current, store, files) {
                            withContext(Dispatchers.Main) { reload(); syncText = "正在核对题图…" }
                        }
                    }
                    prefs.putLong("synced:" + owner, System.currentTimeMillis())
                    mediaRevision++
                    reload()
                    syncText = "已同步"
                } while (again)
            } catch (failure: CancellationException) { throw failure }
            catch (failure: Exception) {
                syncFailed = true
                syncText = syncFailureMessage(failure)
                reload()
            }
            finally { syncing = false }
        }
    }

    private suspend fun updated() { reload(); sync() }
    fun openToday() { page = Page.TODAY }
    var recentBooks by mutableStateOf(emptyList<Pair<String, Boolean>>()); private set
    fun openBook(key: String, important: Boolean, entry: String? = null) {
        subject = key
        focus = important
        bookEntry = entry
        recentBooks = (listOf(key to important) + recentBooks.filterNot { it.first == key }).take(3)
        page = Page.BOOK
    }
    fun settings() { page = Page.SETTINGS }
    fun issues() { page = Page.ISSUES }
    fun detail(card: Card) {
        // A save confirmation from the previous screen can cover the answer button on phones.
        message = null
        subject = card.subject
        focus = card.plan.focus
        selected = card.id
        page = Page.DETAIL
    }
    private val studyPage get() = if (conceptDraw == null) Page.CONCEPTS else Page.CONCEPT_REVIEW
    private var conceptDetailOrigin = Page.CONCEPTS
    var conceptRevealed by mutableStateOf(false); private set

    fun openConcepts() { page = studyPage }
    fun openConceptLibrary() { page = Page.CONCEPT_LIBRARY }
    fun openConceptTrash() { page = Page.CONCEPT_TRASH }
    fun deleteConcept(item: Concept) = perform {
        store.transaction {
            val fresh = Concepts.concept(store.dao.item(owner, item.id).map { Codec.decode(it.payload) })
                ?: error("找不到这条知识点")
            require(fresh.versions == item.versions) { "知识点内容已更新，请重新确认" }
            store.merge(owner, listOf(fresh.trash()), true)
        }
        if (page == Page.CONCEPT_DETAIL && selectedConcept == item.id) page = Page.CONCEPT_LIBRARY
        updated()
        message = "知识点已移入回收站，7 天内可以恢复"
    }
    fun restoreConcept(item: Concept) = perform {
        store.transaction {
            val fresh = Concepts.concept(store.dao.item(owner, item.id).map { Codec.decode(it.payload) })
                ?: error("这条知识点已超过恢复期限")
            store.merge(owner, listOf(fresh.restore()), true)
        }
        updated()
        message = "已恢复到" + Subjects.name(item.subject) + "知识点库"
    }
    fun revealConcept() { conceptRevealed = true }
    fun selectConceptSubject(key: String?) {
        require(key == null || key in selectable)
        if (key == conceptSubject) return
        conceptSubject = key
        conceptDraw = null
        conceptRevealed = false
        if (page == Page.CONCEPT_REVIEW) page = Page.CONCEPTS
    }
    fun showConcept(item: Concept) {
        conceptDetailOrigin = when (page) {
            Page.HOME, Page.CONCEPT_LIBRARY -> page
            else -> studyPage
        }
        selectedConcept = item.id
        page = Page.CONCEPT_DETAIL
    }
    internal fun selectConceptForReview(item: Concept) {
        if (busy || (conceptSubject != null && item.subject != conceptSubject)) return
        if (item.conflict) { showConcept(item); return }
        if (conceptDraw?.let { it.concept == item.id && it.version == item.version.id } == true) return
        startConcept(item)
    }
    fun drawConcept() {
        if (!busy) showNextConcept()
    }
    private fun showNextConcept() {
        val item = Concepts.draw(concepts, conceptSubject, conceptDraw?.concept, today) ?: return
        startConcept(item)
    }
    private fun startConcept(item: Concept) {
        message = null
        conceptRevealed = false
        conceptDraw = ConceptDraw(item.id, item.version.id)
        page = Page.CONCEPT_REVIEW
    }
    fun rateConcept(draw: ConceptDraw, remembered: Boolean, advance: Boolean = false) = perform {
        if (page != Page.CONCEPT_REVIEW || conceptDraw != draw || draw.remembered != null) return@perform
        val recorded = store.transaction {
            val existing = store.dao.existing(owner, draw.id)
            if (existing != null) Codec.decode(existing.payload).value == "right"
            else {
                val item = requireNotNull(Concepts.concept(store.dao.item(owner, draw.concept).map { Codec.decode(it.payload) }))
                require(!item.conflict && item.version.id == draw.version) { "知识点内容已更新，请重新抽取" }
                store.merge(owner, listOf(item.rate(draw.id, remembered)), true)
                remembered
            }
        }
        if (conceptDraw?.id == draw.id) conceptDraw = draw.copy(remembered = recorded)
        updated()
        if (advance && page == Page.CONCEPT_REVIEW && conceptDraw?.id == draw.id &&
            concepts.any { it.id != draw.concept && !it.conflict && (conceptSubject == null || it.subject == conceptSubject) }) {
            showNextConcept()
        }
    }
    fun resolveConcept(item: Concept, version: Event) = perform {
        store.transaction {
            val fresh = requireNotNull(Concepts.concept(store.dao.item(owner, item.id).map { Codec.decode(it.payload) }))
            require(fresh.versions == item.versions && version in fresh.versions) { "版本已更新，请重新核对" }
            store.merge(owner, listOf(fresh.edit(version.value, requireNotNull(version.body))), true)
        }
        updated()
    }
    fun home() { page = Page.HOME }
    fun back() {
        if (busy) return
        page = when(page) {
            Page.REVIEW -> reviewOrigin
            Page.DETAIL, Page.TRASH -> Page.BOOK
            Page.CONCEPT_LIBRARY -> studyPage
            Page.CONCEPT_TRASH -> Page.CONCEPT_LIBRARY
            Page.CONCEPT_DETAIL -> if (conceptDetailOrigin == Page.CONCEPT_REVIEW) studyPage else conceptDetailOrigin
            Page.EDITOR -> editor.back
            else -> Page.HOME
        }
    }
    // Only an explicit start from the dashboard follows the full, chronological due list.
    // Capture the subject and book per turn so an external move cannot be scored in the wrong book.
    fun startToday() {
        if (busy || dueCards.isEmpty()) return
        beginReview(dueCards, practice = false, origin = Page.HOME)
    }

    fun selectTurn(turn: Turn) {
        if (page != Page.REVIEW || busy || turn !in queue) return
        if (queue.first() != turn) queue = listOf(turn) + queue.filterNot { it == turn }
        subject = turn.subject
        focus = turn.focus
    }

    fun reviewToday(card: Card) {
        if (dueCards.none { it.id == card.id && it.round == card.round }) return
        subject = card.subject
        focus = card.plan.focus
        start(false, listOf(card))
    }

    fun start(practice: Boolean, items: List<Card> = book) {
        if (busy) return
        val scoped = items.filter { it.subject == subject && it.plan.focus == focus && !it.conflict && (practice || it.due(today)) }
        if (scoped.isEmpty()) { message = "这本没有可复习的题"; return }
        beginReview(scoped, practice, if (page == Page.TODAY) Page.TODAY else Page.BOOK)
    }
    private fun beginReview(items: List<Card>, practice: Boolean, origin: Page) {
        reviewOrigin = origin
        manual = practice
        queue = items.map(::Turn)
        reviewTotal = queue.size
        reviewed = 0
        val first = queue.first()
        subject = first.subject
        focus = first.focus
        page = Page.REVIEW
    }
    fun next() { if (!busy) advanceReview(count = manual) }

    internal fun postpone() {
        if (busy || page != Page.REVIEW || queue.isEmpty()) return
        if (queue.size == 1) advanceReview(count = false)
        else {
            queue = queue.drop(1) + queue.first()
            val first = queue.first()
            subject = first.subject
            focus = first.focus
        }
    }
    internal fun skipUnavailable() { if (!busy) advanceReview(count = false) }

    private fun advanceReview(count: Boolean) {
        if (page != Page.REVIEW || queue.isEmpty()) return
        if (count) reviewed++
        queue = queue.drop(1)
        queue.firstOrNull()?.let { subject = it.subject; focus = it.focus }
        if (queue.isEmpty() && reviewOrigin == Page.TODAY) page = Page.TODAY
    }
    internal fun continueReview() {
        if (reviewFromBook) start(false) else startToday()
    }

    fun grade(card: Card, right: Boolean, approved: Boolean) = perform {
        check(!manual && queue.firstOrNull() == Turn(card))
        store.act(owner, card.id) { fresh ->
            check(fresh.subject == subject && fresh.plan.focus == focus && fresh.round == card.round) { "题目已更新，请重新开本" }
            require(right || fresh.plan.resets != 1 || approved) { "请先确认升入永久重点本" }
            fresh.answer(right)
        }
        updated()
        val state = cards.first { it.id == card.id }
        advanceReview(count = true)
        message = Subjects.name(state.subject) + (if (state.plan.focus) " · 永久重点" else " · 普通") +
            (state.plan.due?.let { "｜下次：" + it } ?: "｜本轮已掌握，不再排期")
    }

    fun newEditor(key: String = "") {
        editor = Editor(subject = key.takeIf { it in selectable }.orEmpty(), back = if (page in listOf(Page.BOOK, Page.CONCEPTS, Page.CONCEPT_REVIEW)) page else Page.HOME)
        page = Page.EDITOR
    }
    fun editCard(card: Card) {
        editor = Editor(card = card.id, subject = card.subject, body = card.body, parents = card.edits.map { it.id }, back = Page.DETAIL)
        page = Page.EDITOR
    }
    fun newConcept(key: String? = conceptSubject) {
        editor = Editor(subject = key?.takeIf { it in selectable }.orEmpty(), back = if (page == Page.CONCEPT_LIBRARY) page else studyPage, concept = true)
        page = Page.EDITOR
    }
    fun editConcept(item: Concept) {
        selectedConcept = item.id
        editor = Editor(card = item.id, subject = item.subject, body = item.body, parents = item.versions.map { it.id },
            back = Page.CONCEPT_DETAIL, concept = true)
        page = Page.EDITOR
    }
    fun draft(record: Draft) {
        editor = Editor(draft = record.draftId, subject = record.subject.takeIf { it in selectable }.orEmpty(),
            body = Codec.json.fromJson(record.bodyJson, Body::class.java), concept = record.concept, back = if (!record.concept) Page.HOME else if (page == Page.CONCEPT_LIBRARY) page else studyPage)
        page = Page.EDITOR
    }
    fun resumeEditor(snapshot: String, account: String?) {
        if (owner != account || page != Page.HOME) return
        val saved = Codec.json.fromJson(snapshot, Editor::class.java)
        editor = if (saved.card == null && saved.subject !in selectable) saved.copy(subject = "") else saved
        if (saved.concept) selectedConcept = saved.card.orEmpty()
        else {
            selected = saved.card.orEmpty()
            if (saved.subject in Subjects.all) subject = saved.subject
        }
        page = Page.EDITOR
    }
    fun change(body: Body) {
        editor = editor.copy(body = body.keepAttachedReadings())
        fun detached(p: ReadingPage) = p.hash !in body.pages(p.answer)
        readingJobs.keys.toList().filter(::detached).forEach { readingJobs.remove(it)?.cancel() }
        readingErrors.keys.toList().filter(::detached).forEach(readingErrors::remove)
    }
    fun stopReading() {
        val jobs = readingJobs.values.toList()
        readingJobs.clear()
        jobs.forEach { it.cancel() }
    }
    private fun clearReadingTasks() {
        stopReading()
        readingErrors.clear()
    }
    fun setReadingKey(input: String?): Boolean {
        val key = input?.trim()
        if (key != null && (key.length !in 12..512 || key.any { it.code !in 33..126 })) {
            message = "请输入完整的 DeepSeek API Key"
            return false
        }
        try {
            prefs.putLong(choicePreference, if (readingChoice) 1L else 0L)
            vault.saveReadingKey(owner, key)
        } catch (_: Exception) { message = "系统未能安全保存密钥，请重试"; return false }
        stopReading()
        readingRevision++
        hasReadingKey = key != null
        message = if (key == null) "已清除此设备上当前账号的 Key" else "已保存本机 Key"
        return true
    }
    private fun imported(answer: Boolean, hashes: List<String>, ticket: Long? = readingTicket()) {
        if (ticket != null && ticket == readingTicket()) hashes.distinct().forEach { recognize(ReadingPage(answer, it)) }
    }
    fun recognize(target: ReadingPage, topicOnly: Boolean = false) {
        val (answer, hash) = target
        if (page != Page.EDITOR || !hasReadingKey || target in readingJobs || hash !in editor.body.pages(answer) ||
            (!topicOnly && editor.body.reading(answer, hash) != null)) return
        val draft = editor.draft
        val account = owner
        fun attached() = owner == account && page == Page.EDITOR && editor.draft == draft && hash in editor.body.pages(answer)
        readingErrors.remove(target)
        val task = scope.launch(start = CoroutineStart.LAZY) {
            try {
                readingLane.withPermit {
                    if (!attached() || (!topicOnly && editor.body.reading(answer, hash) != null)) return@withPermit
                    val key = runCatching { vault.readingKey(account) }.getOrNull() ?: error("请重新设置本机 Key")
                    val role = when { editor.concept -> ImageRole.CONCEPT; answer -> ImageRole.ANSWER; else -> ImageRole.QUESTION }
                    val result = reader.transcribe(key, media.file(hash), role, editor.subject)
                    ensureActive()
                    if (attached()) {
                        val current = editor.body
                        val body = if (topicOnly || current.reading(answer, hash) != null) current
                            else current.withReading(answer, hash, result.markdown)
                        change(body.withSuggestedTopic(answer, hash, result.knowledgePoint))
                        if (topicOnly && result.knowledgePoint == null) message = "这张图难以判断知识点，可以手动填写"
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { if (attached()) readingErrors[target] = e.message ?: "识别失败，可重试" }
            finally { if (readingJobs[target] === coroutineContext[Job]) readingJobs.remove(target) }
        }
        readingJobs[target] = task
        task.start()
    }
    fun correctReading(target: ReadingPage, value: String): Boolean {
        return try {
            val body = editor.body.withReading(target.answer, target.hash, value)
            readingJobs.remove(target)?.cancel()
            readingErrors.remove(target)
            change(body)
            true
        } catch (e: IllegalArgumentException) { message = e.message; false }
    }
    fun selectSubject(key: String) { editor = editor.copy(subject = key) }
    fun importImages(uris: List<InputFile>, answers: Boolean) {
        val ticket = readingTicket()
        perform { appendImages(uris, answers, ticket) }
    }
    private suspend fun appendImages(uris: List<InputFile>, answers: Boolean, ticket: Long?) {
        if (uris.isEmpty()) return
        val files = media
        val count = if (answers) editor.body.answers.size else editor.body.pictures.size
        require(count + uris.size <= 16) { "每栏最多 16 张图" }
        val hashes = withContext(Dispatchers.IO) { uris.map(files::import) }
        val body = editor.body
        change(if (answers) body.copy(answers = body.answers + hashes) else body.copy(pictures = body.pictures + hashes))
        imported(answers, hashes, ticket)
    }
    fun shared(uris: List<InputFile>) {
        if (uris.isNotEmpty()) {
            val concept = when (page) {
                Page.CONCEPTS, Page.CONCEPT_LIBRARY, Page.CONCEPT_DETAIL, Page.CONCEPT_REVIEW, Page.CONCEPT_TRASH -> true
                Page.EDITOR -> editor.concept
                else -> false
            }
            shares.addLast(SharedImages(owner, uris, concept, readingTicket(concept)))
            receiveNextShare()
        }
    }
    private fun receiveNextShare() {
        if (busy || shares.isEmpty()) return
        val (account, photos, concept, ticket) = shares.removeFirst()
        perform {
            if (account != owner) return@perform
            closePhoto()
            if (page != Page.EDITOR || editor.concept != concept) {
                if (concept) newConcept() else newEditor()
            }
            val answers = !concept && editor.body.pictures.isNotEmpty()
            appendImages(photos, answers, ticket)
            if (answers) answerShare = AnswerShare(editor.draft, (answerShare?.serial ?: 0) + 1)
        }
    }
    fun movePhoto(fromAnswers: Boolean, index: Int) {
        if (busy) return
        val body = editor.body
        val from = (if (fromAnswers) body.answers else body.pictures).toMutableList()
        val to = if (fromAnswers) body.pictures else body.answers
        if (index !in from.indices || to.size >= 16) return
        val moved = to + from.removeAt(index)
        change(if (fromAnswers) body.copy(answers = from, pictures = moved) else body.copy(pictures = from, answers = moved))
        imported(!fromAnswers, listOf(moved.last()))
    }
    fun cropPhoto(answer: Boolean, position: Int, bounds: List<Float>) {
        val ticket = readingTicket()
        perform {
            val images = editor.body.pages(answer).toMutableList()
            val files = media
            images[position] = withContext(Dispatchers.IO) { files.crop(images[position], bounds[0], bounds[1], bounds[2], bounds[3]) }
            val current = editor.body
            change(if (answer) current.copy(answers = images) else current.copy(pictures = images))
            imported(answer, listOf(images[position]), ticket)
        }
    }
    fun saveDraft(afterSave: () -> Unit = {}) = perform {
        require(editor.card == null)
        readingJobs.values.toList().joinAll()
        val current = editor
        store.dao.saveDraft(Draft(owner, current.draft, current.subject, Codec.json.toJson(current.body), System.currentTimeMillis(), current.concept))
        reload(); page = current.back; message = "已保存在本机草稿，不参加排期"
        afterSave()
    }
    fun saveCard(afterSave: () -> Unit = {}) = perform {
        readingJobs.values.toList().joinAll()
        val current = editor
        require(if (current.card == null) current.subject in selectable else current.subject in Subjects.all) { "请先选择科目" }
        current.body.checked()
        val existing = current.card
        if (current.concept) {
            store.transaction {
                val saved = store.dao.existing(owner, current.draft)?.let { Codec.decode(it.payload) }
                if (saved != null) {
                    require(saved.isConceptContent && saved.body == current.body && saved.value == current.subject)
                } else {
                    val event = if (existing == null) Concepts.create(current.subject, current.body, id = current.draft)
                    else {
                        val fresh = requireNotNull(Concepts.concept(store.dao.item(owner, existing).map { Codec.decode(it.payload) }))
                        fresh.edit(current.subject, current.body, current.parents).copy(id = current.draft)
                    }
                    store.merge(owner, listOf(event), true)
                }
                store.dao.discard(owner, current.draft)
            }
            if (conceptSubject != null) selectConceptSubject(current.subject)
            message = "已保存到" + Subjects.name(current.subject) + "知识点库"
        } else if (existing == null) {
            store.transaction {
                val event = Event.create(current.subject, current.body).copy(number = store.nextNumber(owner, current.subject))
                store.merge(owner, listOf(event), true)
                store.dao.discard(owner, current.draft)
            }
            message = "已存入" + Subjects.name(current.subject) + " · 普通本，明天开始复习"
        } else {
            store.act(owner, existing) { fresh -> fresh.edit(current.body).copy(refs = current.parents) }
            message = "题目已保存，排期不变"
        }
        if (readingErrors.isNotEmpty()) message = if (current.concept) "原图已保存，可在「编辑知识点」中重新识别文字" else "原图已保存，可在「编辑题目」中重新识别文字"
        updated(); page = current.back
        afterSave()
    }

    fun move(card: Card, target: String) = perform {
        store.act(owner, card.id) { fresh -> fresh.move(target).copy(refs = card.moves.map { it.id }, number = store.nextNumber(owner, target)) }
        updated(); detail(cards.first { it.id == card.id }); message = "科目已更新，历史与排期保留"
    }
    fun undo(card: Card) = perform {
        store.act(owner, card.id) { fresh -> check(fresh.round == card.round); fresh.undo() }
        updated(); message = "已撤销最近一轮"
    }
    fun resolve(card: Card, chosen: Event) = perform {
        store.act(owner, card.id) { fresh ->
            when(chosen.kind) {
                Kind.MOVE -> { require(chosen in fresh.moves && fresh.moves == card.moves) { "选项已更新，请重新核对" }; fresh.move(chosen.value).copy(number = store.nextNumber(owner, chosen.value)) }
                Kind.EDIT -> { require(chosen in fresh.edits && fresh.edits == card.edits) { "选项已更新，请重新核对" }; fresh.edit(requireNotNull(chosen.body)) }
                else -> { require(fresh.votes == card.votes) { "作答已更新，请重新核对" }; fresh.chooseVote(chosen) }
            }
        }
        updated(); detail(cards.first { it.id == card.id }); message = "已保存核对结果"
    }

    private suspend fun switch(auth: Session?) {
        recentBooks = emptyList()
        closePhoto()
        MediaFiles.protect(owner, null)
        vault.write(auth)
        session = auth; ready = false; cards = emptyList(); discarded = emptyList(); drafts = emptyList(); pending = 0
        concepts = emptyList(); discardedConcepts = emptyList(); conceptSubject = null; selectedConcept = ""; conceptDraw = null; conceptRevealed = false
        conceptDetailOrigin = Page.CONCEPTS
        bookEntry = null
        hasReadingKey = runCatching { vault.readingKey(owner) != null }.getOrDefault(false)
        readingChoice = savedReadingChoice()
        conceptReadingChoice = prefs.getLong(conceptChoicePreference, 0L) != 0L
        readingRevision++
        editor = Editor(); queue = emptyList(); selected = ""; restoreCancel()
        syncFailed = false; syncText = ""; page = Page.HOME
        reload(); sync()
    }
    fun login(site: String, key: String, email: String, pass: String, invite: String) = perform {
        check(!syncing)
        val auth = withContext(Dispatchers.IO) { cloud.login(site, key, email, pass, invite) }
        prefs.putString("service-site", auth.site)
        prefs.putString("service-public-key", auth.key)
        switch(auth)
    }
    fun logout() = perform { check(!syncing) { "请等本次同步结束" }; switch(null) }
    fun importGuest() = perform {
        require(session != null)
        withContext(Dispatchers.IO) {
            store.maintain(guest)
            val events = store.dao.entries(guest).map { Codec.decode(it.payload) }.filterNot { it.kind == Kind.PURGE }
            val origin = platform.media(guest)
            store.importWithImages(owner, events) { origin.file(it).inputStream() }
        }
        updated(); message = "已迁入本机试用的错题和知识点"
    }

    fun export(destination: OutputFile) = perform {
        val scope = owner
        val files = media
        withContext(Dispatchers.IO) {
            store.maintain(scope)
            val events = store.dao.entries(scope).map { Codec.decode(it.payload) }.groupBy { it.card }.values.filterNot {
                Library.card(it)?.expiresAt?.let { end -> end <= System.currentTimeMillis() } == true
            }.flatten()
            require(events.images().all { files.file(it).isFile }) { "请先同步所有题图再备份" }
            destination.write { out ->
                Backup.write(out, scope, events) { hash -> files.file(hash).inputStream() }
            }
        }
        message = "备份已导出，可手动上传夸克网盘"
    }
    fun exportReading(card: Card, destination: OutputFile) = perform {
        withContext(Dispatchers.IO) { destination.write { it.write(card.markdown().toByteArray(Charsets.UTF_8)) } }
        message = "已将题目导出为 Markdown"
    }
    fun stage(source: InputFile) = perform {
        restoreCancel()
        val scope = owner
        preview = withContext(Dispatchers.IO) {
            source.open().use { Backup.preview(it, scope, platform.cacheDir) }
        }
    }
    fun restoreCancel() { preview?.close(); preview = null }
    fun restore() = perform {
        val staged = requireNotNull(preview)
        require(staged.index.owner == owner)
        withContext(Dispatchers.IO) {
            store.importWithImages(owner, staged.index.events) { File(staged.directory, it).inputStream() }
        }
        restoreCancel(); updated(); message = "已合并备份，不覆盖较新记录"
    }
    fun close() { clearReadingTasks(); MediaFiles.protect(owner, null); restoreCancel() }
}
