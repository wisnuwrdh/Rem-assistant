package com.ecosystemku.assistant.ui.asisten

import com.ecosystemku.assistant.data.local.ContentProfileEntity
import com.ecosystemku.assistant.data.local.KronikEntryEntity
import com.ecosystemku.assistant.data.local.LinkkuBackupWrapperDto
import com.ecosystemku.assistant.data.local.LinkkuCategoryEntity
import com.ecosystemku.assistant.data.local.LinkkuEncryptedPrivatePayloadDto
import com.ecosystemku.assistant.data.local.LinkkuLinkEntity
import com.ecosystemku.assistant.ui.apps.kontenku.ContentCtaTemplateDto
import com.ecosystemku.assistant.ui.apps.kontenku.ContentFunnel
import com.ecosystemku.assistant.ui.apps.kontenku.ContentPersonaDto
import com.ecosystemku.assistant.ui.apps.kontenku.ContentReviewEntryDto
import com.ecosystemku.assistant.ui.apps.kontenku.ContentStage
import com.ecosystemku.assistant.ui.apps.kontenku.HookPattern
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuActions
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuHelpers
import com.ecosystemku.assistant.ui.apps.kronik.KronikActions
import com.ecosystemku.assistant.ui.apps.kronik.KronikHelpers
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuActions
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuCrypto
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuHelpers
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuHelpers.toEntity
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuImportResult
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Membangun implementasi aksi sub-aplikasi pengetahuan, jurnal, dan konten:
 * [LinkkuActions], [KronikActions], dan [KontenKuActions].
 */
internal fun buildLinkkuActions(deps: SubAppActionDeps): LinkkuActions {
    val linkkuDao = deps.db.linkkuDao()
    val linkkuPrefs = deps.linkkuPrefs
    val scope = deps.scope

    return LinkkuActions(
        onSaveLink = { editId, url, title, note, catId, tags, isPrivate ->
            val domain = LinkkuHelpers.extractDomain(url)
            val resolvedTitle = title.ifBlank { domain }
            val existing = if (editId != null) linkkuDao.getById(editId) else null
            val initialThumb = existing?.thumb?.takeIf { it.isNotBlank() } ?: LinkkuHelpers.youtubeThumb(url)
            val id = existing?.id ?: LinkkuHelpers.generateId()
            val entity = LinkkuLinkEntity(
                id = id,
                url = url,
                title = resolvedTitle,
                note = note,
                cat = if (isPrivate) "" else catId,
                pcat = if (isPrivate) catId else "",
                tagsJson = LinkkuHelpers.encodeTags(tags),
                isPrivate = isPrivate,
                thumb = initialThumb,
                ts = existing?.ts ?: System.currentTimeMillis()
            )
            linkkuDao.upsertLink(entity)
            if (existing == null) {
                scope.launch {
                    val meta = deps.linkkuMetaClient.fetchMetadata(url)
                    val cur = linkkuDao.getById(id) ?: return@launch
                    val updatedTitle = if (title.isBlank() && meta.title.isNotBlank()) meta.title else cur.title
                    val updatedThumb = meta.thumb.ifBlank { cur.thumb }
                    if (updatedTitle != cur.title || updatedThumb != cur.thumb) {
                        linkkuDao.upsertLink(cur.copy(title = updatedTitle, thumb = updatedThumb))
                    }
                }
            }
        },
        onDeleteLink = { id ->
            scope.launch { linkkuDao.deleteLinkById(id) }
        },
        onAddCategory = { name, isPrivate ->
            val slug = name.trim().lowercase().replace(Regex("\\s+"), "-")
            val prefix = if (isPrivate) "pc-" else ""
            val id = "$prefix$slug-${LinkkuHelpers.generateId().take(4)}"
            val count = linkkuDao.getAllCategories().count { it.isPrivate == isPrivate }
            linkkuDao.upsertCategory(
                LinkkuCategoryEntity(
                    id = id,
                    name = name.trim(),
                    isPrivate = isPrivate,
                    sortOrder = count
                )
            )
        },
        onDeleteCategory = { id, isPrivate ->
            scope.launch {
                linkkuDao.deleteCategoryById(id)
                if (isPrivate) linkkuDao.clearCategoryFromPrivateLinks(id)
                else linkkuDao.clearCategoryFromPublicLinks(id)
            }
        },
        onAddExtraTag = { tag, isPrivate ->
            val clean = tag.trim()
            if (clean.isNotEmpty()) {
                val key = if (isPrivate) "lk_tags_priv" else "lk_tags_normal"
                val cur = LinkkuHelpers.parseTags(linkkuPrefs.getString(key, "[]").orEmpty())
                if (clean !in cur) {
                    linkkuPrefs.edit().putString(key, LinkkuHelpers.encodeTags(cur + clean)).apply()
                    deps.onRefreshLinkkuPrefs()
                }
            }
        },
        onDeleteTagGlobally = { tag, isPrivate ->
            scope.launch {
                val key = if (isPrivate) "lk_tags_priv" else "lk_tags_normal"
                val curExtra = LinkkuHelpers.parseTags(linkkuPrefs.getString(key, "[]").orEmpty())
                linkkuPrefs.edit().putString(key, LinkkuHelpers.encodeTags(curExtra.filter { it != tag })).apply()
                val updatedLinks = linkkuDao.getAllLinks()
                    .filter { it.isPrivate == isPrivate }
                    .mapNotNull { link ->
                        val tags = LinkkuHelpers.parseTags(link.tagsJson)
                        if (tag in tags) link.copy(tagsJson = LinkkuHelpers.encodeTags(tags.filter { it != tag }))
                        else null
                    }
                if (updatedLinks.isNotEmpty()) linkkuDao.upsertLinks(updatedLinks)
                deps.onRefreshLinkkuPrefs()
            }
        },
        onFetchMeta = { url -> deps.linkkuMetaClient.fetchMetadata(url) },
        onLoadBitmap = { url -> deps.linkkuMetaClient.loadBitmap(url) },
        onVerifyPin = { pin ->
            val savedHash = linkkuPrefs.getString("lk_pin", null)
            !savedHash.isNullOrBlank() && LinkkuCrypto.hashPin(pin) == savedHash
        },
        onSetPin = { newPin ->
            val hash = LinkkuCrypto.hashPin(newPin)
            linkkuPrefs.edit().putString("lk_pin", hash).apply()
            deps.onRefreshLinkkuPrefs()
        },
        onExportJson = {
            LinkkuHelpers.buildExportJson(
                links = linkkuDao.getAllLinks(),
                categories = linkkuDao.getAllCategories(),
                pinHash = linkkuPrefs.getString("lk_pin", null)
            )
        },
        onImportJson = { raw, rawPin ->
            runCatching {
                val wrapper = LinkkuHelpers.json.decodeFromString<LinkkuBackupWrapperDto>(raw)
                val pubDtos = wrapper.L.ifEmpty { wrapper.links }
                val hasPrivate = !wrapper.ep.isNullOrBlank()
                if (hasPrivate && rawPin.isNullOrBlank()) {
                    return@runCatching LinkkuImportResult.NeedsPin(raw)
                }

                var incomingLinks = pubDtos.map { it.toEntity() }
                var incomingPrivCats = wrapper.PC.map {
                    LinkkuCategoryEntity(id = it.id, name = it.n, isPrivate = true)
                }

                if (hasPrivate && !rawPin.isNullOrBlank()) {
                    val pinHash = LinkkuCrypto.hashPin(rawPin)
                    val decJson = LinkkuCrypto.decryptPrivatePayload(wrapper.ep!!, pinHash)
                    val privPayload = LinkkuHelpers.json.decodeFromString<LinkkuEncryptedPrivatePayloadDto>(decJson)
                    incomingLinks = incomingLinks + privPayload.links.map { it.toEntity() }
                    incomingPrivCats = privPayload.cats.map {
                        LinkkuCategoryEntity(id = it.id, name = it.n, isPrivate = true)
                    }
                    linkkuPrefs.edit().putString("lk_pin", pinHash).apply()
                    deps.onRefreshLinkkuPrefs()
                }

                val existingLinkIds = linkkuDao.getAllLinks().map { it.id }.toSet()
                val newLinks = incomingLinks.filter { it.id !in existingLinkIds }
                if (newLinks.isNotEmpty()) linkkuDao.upsertLinks(newLinks)

                val existingCatIds = linkkuDao.getAllCategories().map { it.id }.toSet()
                val pubCats = wrapper.C.ifEmpty { wrapper.cats }
                    .map { LinkkuCategoryEntity(id = it.id, name = it.n, isPrivate = false) }
                val newCats = (pubCats + incomingPrivCats).filter { it.id.isNotBlank() && it.id !in existingCatIds }
                if (newCats.isNotEmpty()) linkkuDao.upsertCategories(newCats)

                LinkkuImportResult.Success(newLinks.size)
            }.getOrElse { err ->
                LinkkuImportResult.Error("Gagal decrypt atau format JSON tidak valid: ${err.message}")
            }
        },
        onResetLinkku = deps.onResetLinkku
    )
}

internal fun buildKronikActions(
    deps: SubAppActionDeps,
    getSaveJob: () -> Job?,
    setSaveJob: (Job?) -> Unit
): KronikActions {
    val kronikDao = deps.db.kronikDao()
    val scope = deps.scope

    return KronikActions(
        onCreateEntry = {
            val now = KronikHelpers.nowIsoStr()
            val entry = KronikEntryEntity(
                id = KronikHelpers.generateId(),
                date = KronikHelpers.todayDateStr(),
                title = "",
                content = "",
                sortOrder = 0,
                source = "manual",
                createdAt = now,
                updatedAt = now
            )
            kronikDao.upsert(entry)
            entry
        },
        onUpdateEntry = { id, title, content, date ->
            getSaveJob()?.cancel()
            setSaveJob(
                scope.launch {
                    if (date == null) delay(450L)
                    val existing = kronikDao.getById(id) ?: return@launch
                    kronikDao.upsert(
                        existing.copy(
                            title = title ?: existing.title,
                            content = content ?: existing.content,
                            date = date ?: existing.date,
                            updatedAt = KronikHelpers.nowIsoStr()
                        )
                    )
                }
            )
        },
        onFlushEntry = { id, title, content, date ->
            getSaveJob()?.cancel()
            scope.launch {
                val existing = kronikDao.getById(id) ?: return@launch
                if (existing.title != title || existing.content != content || existing.date != date) {
                    kronikDao.upsert(
                        existing.copy(
                            title = title,
                            content = content,
                            date = date,
                            updatedAt = KronikHelpers.nowIsoStr()
                        )
                    )
                }
            }
        },
        onTogglePin = { id ->
            scope.launch {
                val existing = kronikDao.getById(id) ?: return@launch
                kronikDao.upsert(
                    existing.copy(
                        pinned = !existing.pinned,
                        updatedAt = KronikHelpers.nowIsoStr()
                    )
                )
            }
        },
        onArchiveEntry = { id ->
            scope.launch {
                val now = KronikHelpers.nowIsoStr()
                kronikDao.archiveById(id = id, archivedAt = now, updatedAt = now)
            }
        },
        onDeleteEntries = { ids ->
            if (ids.isNotEmpty()) {
                scope.launch {
                    kronikDao.deleteByIds(ids.toList())
                }
            }
        },
        onSetMood = { id, mood ->
            scope.launch {
                val existing = kronikDao.getById(id) ?: return@launch
                kronikDao.upsert(
                    existing.copy(
                        moodStatus = mood?.status,
                        moodSvgKey = mood?.svgKey,
                        updatedAt = KronikHelpers.nowIsoStr()
                    )
                )
            }
        },
        onDetectMoodAi = { text -> deps.kronikMoodClient.detectMood(text) },
        onExportJson = {
            KronikHelpers.buildExportJson(kronikDao.getAllEntries())
        },
        onImportJson = { raw ->
            val imported = KronikHelpers.parseImportEntries(raw)
            val existingIds = kronikDao.getAllEntries().map { it.id }.toSet()
            val fresh = imported.filter { it.id !in existingIds }
            if (fresh.isNotEmpty()) {
                kronikDao.upsertAll(fresh)
            }
            fresh.size
        },
        onResetKronik = deps.onResetKronik
    )
}

internal fun buildKontenKuActions(deps: SubAppActionDeps): KontenKuActions {
    val kontenKuDao = deps.db.kontenKuDao()

    return KontenKuActions(
        onSaveItem = { item ->
            val now = System.currentTimeMillis()
            val cleanPlatform = item.platform.trim().ifBlank { "TikTok" }
            val cleanFormat = item.format.trim().ifBlank {
                KontenKuHelpers.PLATFORM_FORMATS[cleanPlatform]?.firstOrNull() ?: "Video"
            }
            val cleanTitle = item.title.trim()
            val normalized = item.copy(
                title = cleanTitle.ifBlank { item.hook.trim().take(48).ifBlank { "Draf Konten" } },
                platform = cleanPlatform,
                format = cleanFormat,
                status = ContentStage.fromKey(item.status).key,
                pillar = item.pillar.trim(),
                funnel = ContentFunnel.fromKey(item.funnel).key,
                hook = item.hook.trim(),
                body = item.body.trim(),
                cta = item.cta.trim(),
                scheduledDate = item.scheduledDate.trim(),
                targetNote = item.targetNote.trim(),
                actualNote = item.actualNote.trim(),
                learningNote = item.learningNote.trim(),
                origin = item.origin.trim().ifBlank { "manual" },
                createdAt = if (item.id <= 0L) now else item.createdAt,
                updatedAt = now
            )
            if (normalized.id > 0L) {
                kontenKuDao.updateItem(normalized)
                normalized.id
            } else {
                kontenKuDao.insertItem(normalized)
            }
        },
        onDeleteItem = { id ->
            kontenKuDao.deleteItemById(id)
        },
        onUpdateItemStage = { id, stage ->
            val existing = kontenKuDao.getItemById(id) ?: return@KontenKuActions
            kontenKuDao.updateItem(
                existing.copy(
                    status = stage.key,
                    updatedAt = System.currentTimeMillis()
                )
            )
        },
        onUpdateItemSchedule = { id, scheduledDate ->
            val existing = kontenKuDao.getItemById(id) ?: return@KontenKuActions
            kontenKuDao.updateItem(
                existing.copy(
                    scheduledDate = scheduledDate.trim(),
                    updatedAt = System.currentTimeMillis()
                )
            )
        },
        onSaveProfile = { profile ->
            val now = System.currentTimeMillis()
            val cleanPillars = KontenKuHelpers.decodePillars(profile.pillarsJson)
            val cleanPersonas = KontenKuHelpers.decodePersonas(profile.personasJson)
                .mapIndexedNotNull { idx, p ->
                    val name = p.name.trim()
                    if (name.isEmpty()) null
                    else ContentPersonaDto(
                        id = p.id.trim().ifBlank { "persona_${idx}_$now" },
                        name = name,
                        ageRange = p.ageRange.trim(),
                        painPoints = p.painPoints.map { it.trim() }.filter { it.isNotEmpty() },
                        favoriteWords = p.favoriteWords.trim()
                    )
                }
            val cleanCtas = KontenKuHelpers.decodeCtas(profile.ctaTemplatesJson)
                .mapIndexedNotNull { idx, c ->
                    val label = c.label.trim()
                    val text = c.text.trim()
                    if (label.isEmpty() && text.isEmpty()) null
                    else ContentCtaTemplateDto(
                        id = c.id.trim().ifBlank { "cta_${idx}_$now" },
                        label = label.ifBlank { text.take(28) },
                        funnel = ContentFunnel.fromKey(c.funnel).key,
                        text = text
                    )
                }
            val cleanReviews = KontenKuHelpers.decodeReviews(profile.reviewsJson)
                .mapNotNull { r ->
                    val summary = r.summary.trim()
                    val kept = r.kept.map { it.trim() }.filter { it.isNotEmpty() }
                    val stopped = r.stopped.map { it.trim() }.filter { it.isNotEmpty() }
                    val iterate = r.iterate.map { it.trim() }.filter { it.isNotEmpty() }
                    if (summary.isEmpty() && kept.isEmpty() && stopped.isEmpty() && iterate.isEmpty()) null
                    else ContentReviewEntryDto(
                        date = r.date.trim().ifBlank { LocalDate.now().toString() },
                        kept = kept,
                        stopped = stopped,
                        iterate = iterate,
                        summary = summary
                    )
                }
            kontenKuDao.upsertProfile(
                ContentProfileEntity(
                    id = 1L,
                    audienceSummary = profile.audienceSummary.trim(),
                    brandTone = profile.brandTone.trim(),
                    guardrails = profile.guardrails.trim(),
                    pillarsJson = KontenKuHelpers.encodePillars(cleanPillars),
                    personasJson = KontenKuHelpers.encodePersonas(cleanPersonas),
                    ctaTemplatesJson = KontenKuHelpers.encodeCtas(cleanCtas),
                    reviewsJson = KontenKuHelpers.encodeReviews(cleanReviews),
                    updatedAt = now
                )
            )
        },
        onSaveHook = { hook ->
            val cleanText = hook.hookText.trim()
            if (cleanText.isEmpty()) return@KontenKuActions 0L
            val now = System.currentTimeMillis()
            kontenKuDao.insertHook(
                hook.copy(
                    patternType = HookPattern.fromKey(hook.patternType).key,
                    hookText = cleanText,
                    sourceUrl = hook.sourceUrl.trim(),
                    notes = hook.notes.trim(),
                    createdAt = if (hook.id <= 0L) now else hook.createdAt
                )
            )
        },
        onDeleteHook = { id ->
            kontenKuDao.deleteHookById(id)
        },
        onSyncToDailyOs = deps.onSyncKontenToDailyOs,
        onStartHandoff = deps.onStartKontenHandoff
    )
}
