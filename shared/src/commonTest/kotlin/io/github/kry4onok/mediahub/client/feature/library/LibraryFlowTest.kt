package io.github.kry4onok.mediahub.client.feature.library

import io.github.kry4onok.mediahub.client.core.network.ApiClient
import io.github.kry4onok.mediahub.client.core.network.LibraryEntryDto
import io.github.kry4onok.mediahub.client.core.network.MediaDto
import io.github.kry4onok.mediahub.client.core.network.ServerAddress
import io.github.kry4onok.mediahub.client.core.session.SessionController
import io.github.kry4onok.mediahub.client.core.session.SessionStore
import io.github.kry4onok.mediahub.client.feature.catalog.CatalogRepository
import io.github.kry4onok.mediahub.client.feature.catalog.CatalogViewModel
import io.github.kry4onok.mediahub.client.feature.catalog.MediaDetailViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryFlowTest {
    private val media = MediaDto("m1", "LOCAL", "one", "ANIME", "Тихий океан", 12, createdAt = "2026-12-17T00:00:00Z")
    private val entry =
        LibraryEntryDto("e1", "m1", "PLANNED", 0, version = 1, createdAt = "2026-12-17T00:00:00Z", updatedAt = "2026-12-17T00:00:00Z")
    private val user = """{"id":"u1","email":"reader@example.com","displayName":"Читатель","createdAt":"2026-12-17T00:00:00Z"}"""
    private val auth get() = """{"accessToken":"secret","expiresAt":"2030-01-01T00:00:00Z","user":$user}"""

    private fun MockRequestHandleScope.json(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ) = respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private inner class Fixture {
        var handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { request ->
            when {
                request.url.encodedPath.endsWith("login") -> json(auth)
                request.url.encodedPath.startsWith("/api/v1/catalog/items/") -> json(Json.encodeToString(media))
                else -> json("[]")
            }
        }
        val session =
            SessionController(
                ServerAddress.parse("http://localhost:8080"),
                object : SessionStore {
                    private var token: String? = null

                    override suspend fun read(origin: String) = token

                    override suspend fun write(
                        origin: String,
                        token: String,
                    ) {
                        this.token = token
                    }

                    override suspend fun clear(origin: String) {
                        token = null
                    }
                },
            ) { address, token ->
                ApiClient(
                    address,
                    HttpClient(
                        MockEngine(
                            MockEngineConfig().apply {
                                dispatcher = Dispatchers.Unconfined
                                addHandler { handler(it) }
                            },
                        ),
                    ),
                ) { token }
            }
        val catalog by lazy { CatalogRepository(session) }
        val library by lazy { LibraryRepository(session) }

        suspend fun login() = session.authRepository().login("reader@example.com", "password123")
    }

    @Test fun editingExternalQueryInvalidatesResultsAndOldImportAction() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            var imports = 0
            fixture.handler = { request ->
                if (request.method == HttpMethod.Post) {
                    imports++
                    json(Json.encodeToString(media))
                } else {
                    json("""[{"provider":"ANILIST","externalId":"1","type":"ANIME","title":"Cowboy Bebop","totalUnits":26}]""")
                }
            }
            val vm =
                io.github.kry4onok.mediahub.client.feature.catalog
                    .ExternalCatalogViewModel(fixture.catalog, backgroundScope)
            vm.query("Cowboy")
            vm.search()
            runCurrent()
            val old =
                vm.state.value.items
                    .single()
            vm.query("Frieren")
            assertTrue(
                vm.state.value.items
                    .isEmpty(),
            )
            assertFalse(vm.state.value.searched)
            vm.importMedia(old)
            runCurrent()
            assertEquals(0, imports)
        }

    @Test fun invalidExternalQueryClearsValidationWhenEdited() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            val vm =
                io.github.kry4onok.mediahub.client.feature.catalog
                    .ExternalCatalogViewModel(fixture.catalog, backgroundScope)
            vm.query("x")
            vm.search()
            assertNotNull(vm.state.value.queryError)
            assertNull(vm.state.value.error)
            vm.query("Cowboy")
            assertNull(vm.state.value.error)
            assertNull(vm.state.value.queryError)
            assertFalse(vm.state.value.searched)
        }

    @Test fun plannedShortcutResetsConflictingFiltersAndLoadsPlannedEntries() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            fixture.handler = { request ->
                if (request.url.encodedPath == "/api/v1/library/items") {
                    assertEquals("PLANNED", request.url.parameters["status"])
                    json(Json.encodeToString(listOf(entry)))
                } else {
                    json(Json.encodeToString(media))
                }
            }
            val vm = LibraryViewModel(fixture.library, fixture.catalog, backgroundScope)
            vm.favoritesOnly(true)
            vm.type("MOVIE")
            vm.minimumRating(9)
            vm.planned()
            runCurrent()
            assertFalse(vm.state.value.favoritesOnly)
            assertNull(vm.state.value.type)
            assertNull(vm.state.value.minimumRating)
            assertEquals("PLANNED", vm.state.value.status)
            assertEquals(
                "e1",
                vm.state.value.rows
                    .single()
                    .entry.id,
            )
        }

    @Test fun externalSearchAndImportUseServerMetadataAndPreventDoubleImport() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            var imports = 0
            fixture.handler = { request ->
                if (request.method == HttpMethod.Post) {
                    imports++
                    json(Json.encodeToString(media))
                } else {
                    assertEquals("Cowboy", request.url.parameters["query"])
                    assertEquals("ANIME", request.url.parameters["type"])
                    json(
                        """[{"provider":"ANILIST","externalId":"1","type":"ANIME","title":"Cowboy Bebop","totalUnits":26,"externalRating":8.6}]""",
                    )
                }
            }
            val vm =
                io.github.kry4onok.mediahub.client.feature.catalog
                    .ExternalCatalogViewModel(fixture.catalog, backgroundScope)
            vm.query("Cowboy")
            vm.search()
            runCurrent()
            val item =
                vm.state.value.items
                    .single()
            assertEquals(26, item.totalUnits)
            vm.importMedia(item)
            vm.importMedia(item)
            runCurrent()
            assertEquals(1, imports)
            assertEquals("m1", vm.state.value.importedId)
        }

    @Test fun favoritesReloadFromServerWithoutRequiringProgressAndOldSessionCannotWrite() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            var selected = false
            var writes = 0
            fixture.handler = { request ->
                when {
                    request.method == HttpMethod.Put -> {
                        selected = true
                        writes++
                        json("{}")
                    }
                    request.method == HttpMethod.Delete -> {
                        selected = false
                        json("", HttpStatusCode.NoContent)
                    }
                    request.url.encodedPath.endsWith("/favorites") -> json(if (selected) """[{"mediaId":"m1","favorite":true}]""" else "[]")
                    request.url.encodedPath.endsWith("/favorites/m1") -> json("""{"mediaId":"m1","favorite":$selected}""")
                    request.url.encodedPath.startsWith("/api/v1/catalog/items/") -> json(Json.encodeToString(media))
                    else -> json("[]")
                }
            }
            fixture.library.setFavorite("m1", true)
            val fresh = LibraryRepository(fixture.session)
            val vm = LibraryViewModel(fresh, fixture.catalog, backgroundScope)
            vm.favoritesOnly(true)
            runCurrent()
            assertEquals(
                "m1",
                vm.state.value.favorites
                    .single()
                    .mediaId,
            )
            assertTrue(
                vm.state.value.rows
                    .isEmpty(),
            )
            assertTrue(fresh.favorite("m1").favorite)
            fixture.session.signOut()
            runCatching { fresh.setFavorite("m1", false) }
            assertEquals(1, writes)
            assertTrue(selected)
        }

    @Test fun favoriteLostResponseRequiresReadBeforeAnotherWrite() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            var writes = 0
            var selected = false
            fixture.handler = { request ->
                if (request.method == HttpMethod.Put) {
                    writes++
                    selected = true
                    json("{}", HttpStatusCode.GatewayTimeout)
                } else {
                    json("""{"mediaId":"m1","favorite":$selected}""")
                }
            }
            val vm = FavoriteViewModel("m1", fixture.library, backgroundScope)
            vm.load()
            runCurrent()
            vm.toggle()
            vm.toggle()
            runCurrent()
            assertEquals(1, writes)
            assertTrue(vm.state.value.uncertain)
            vm.toggle()
            runCurrent()
            assertEquals(1, writes)
            vm.load()
            runCurrent()
            assertTrue(vm.state.value.selected)
            assertFalse(vm.state.value.uncertain)
        }

    @Test fun quickProgressDoubleTapAndConflictNeverReplayMutation() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            var writes = 0
            var conflict = false
            fixture.handler = { request ->
                if (request.method == HttpMethod.Patch) {
                    writes++
                    if (conflict) {
                        json("""{"code":"conflict","message":"changed"}""", HttpStatusCode.Conflict)
                    } else {
                        json(Json.encodeToString(entry.copy(progress = 1, version = 2, status = "IN_PROGRESS")))
                    }
                } else {
                    json(Json.encodeToString(entry.copy(progress = 2, version = 3, status = "IN_PROGRESS")))
                }
            }
            val vm = QuickProgressViewModel(fixture.library, backgroundScope)
            vm.advance(entry, media)
            vm.advance(entry, media)
            runCurrent()
            assertEquals(1, writes)
            conflict = true
            vm.advance(entry.copy(progress = 1, version = 2), media)
            runCurrent()
            assertTrue(vm.state.value.uncertain)
            vm.advance(entry, media)
            runCurrent()
            assertEquals(2, writes)
            vm.reconcile()
            runCurrent()
            assertFalse(vm.state.value.uncertain)
            assertEquals(2, writes)
            assertEquals(
                2,
                vm.state.value.confirmed
                    ?.progress,
            )
        }

    @Test fun lostQuickProgressResponseReadsCommittedValueWithoutReplayingPatch() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            var writes = 0
            fixture.handler = { request ->
                if (request.method == HttpMethod.Patch) {
                    writes++
                    json("{}", HttpStatusCode.GatewayTimeout)
                } else {
                    json(Json.encodeToString(entry.copy(progress = 1, version = 2, status = "IN_PROGRESS")))
                }
            }
            val vm = QuickProgressViewModel(fixture.library, backgroundScope)
            vm.advance(entry, media)
            runCurrent()
            assertTrue(vm.state.value.uncertain)
            vm.advance(entry, media)
            runCurrent()
            vm.reconcile()
            runCurrent()
            assertEquals(1, writes)
            assertEquals(
                1,
                vm.state.value.confirmed
                    ?.progress,
            )
            assertFalse(vm.state.value.uncertain)
        }

    @Test fun quickProgressDoesNotExceedTotalOrInventMovieEpisodes() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            var body = ""
            fixture.handler = { request ->
                body = (request.body as TextContent).text
                json(Json.encodeToString(entry.copy(progress = 1, version = 2, status = "COMPLETED")))
            }
            val vm = QuickProgressViewModel(fixture.library, backgroundScope)
            vm.advance(entry.copy(progress = 12), media)
            runCurrent()
            assertEquals("", body)
            vm.advance(entry, media.copy(type = "MOVIE", totalUnits = 1))
            runCurrent()
            assertEquals(
                "COMPLETED",
                Json
                    .parseToJsonElement(body)
                    .jsonObject
                    .getValue("status")
                    .jsonPrimitive.content,
            )
            assertEquals(
                "1",
                Json
                    .parseToJsonElement(body)
                    .jsonObject
                    .getValue("progress")
                    .jsonPrimitive.content,
            )
        }

    @Test fun latestSearchWinsAndCancelledSearchIsSilent() =
        runTest {
            val fixture = Fixture()
            val gate = CompletableDeferred<Unit>()
            var oldStarted = false
            fixture.handler = { request ->
                if (request.url.parameters["query"] == "old") {
                    oldStarted = true
                    gate.await()
                }
                json(Json.encodeToString(listOf(media.copy(title = request.url.parameters["query"].orEmpty()))))
            }
            val vm = CatalogViewModel(fixture.catalog, backgroundScope)
            vm.search("old")
            advanceTimeBy(301)
            runCurrent()
            assertTrue(oldStarted)
            vm.search("new")
            advanceTimeBy(301)
            runCurrent()
            gate.complete(Unit)
            runCurrent()
            assertEquals(
                "new",
                vm.state.value.items
                    .single()
                    .title,
            )
            assertNull(vm.state.value.error)
            assertFalse(vm.state.value.loading)
        }

    @Test fun emptySearchEndsPaginationAndSecondPageAppendsWithoutDuplicates() =
        runTest {
            val fixture = Fixture()
            fixture.handler = { request ->
                val offset = request.url.parameters["offset"]?.toInt() ?: 0
                val page =
                    if (offset == 0) {
                        List(20) { media.copy(id = "m$it") }
                    } else {
                        listOf(media.copy(id = "m20"))
                    }
                json(Json.encodeToString(page))
            }
            val vm = CatalogViewModel(fixture.catalog, backgroundScope)
            vm.reload()
            runCurrent()
            assertTrue(vm.state.value.hasMore)
            vm.loadMore()
            runCurrent()
            assertEquals(21, vm.state.value.items.size)
            assertFalse(vm.state.value.hasMore)
            fixture.handler = { json("[]") }
            vm.search("missing")
            advanceTimeBy(301)
            runCurrent()
            assertTrue(
                vm.state.value.items
                    .isEmpty(),
            )
            assertFalse(vm.state.value.hasMore)
        }

    @Test fun metadataLoadsAtMostFourAtOnceAndPersonalRatingDoesNotBecomeCommunityRating() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            val gate = CompletableDeferred<Unit>()
            var active = 0
            var peak = 0
            fixture.handler = { request ->
                if (request.url.encodedPath ==
                    "/api/v1/library/items"
                ) {
                    json(Json.encodeToString(List(6) { entry.copy(id = "e$it", mediaId = "m$it", rating = 9) }))
                } else {
                    active++
                    peak = maxOf(peak, active)
                    gate.await()
                    active--
                    json(Json.encodeToString(media))
                }
            }
            val vm = LibraryViewModel(fixture.library, fixture.catalog, backgroundScope)
            vm.reload()
            runCurrent()
            assertEquals(4, peak)
            gate.complete(Unit)
            runCurrent()
            assertEquals(6, vm.state.value.rows.size)
            assertTrue(
                vm.state.value.rows
                    .all { it.entry.rating == 9 && it.media?.communityRating == null },
            )
        }

    @Test fun lostAddResponseBlocksDuplicateAndExactReadConfirmsSavedEntry() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            var stored = false
            var posts = 0
            var exactReads = 0
            fixture.handler = { request ->
                when {
                    request.method == HttpMethod.Post -> {
                        posts++
                        stored = true
                        error("response lost")
                    }
                    request.url.encodedPath.contains("by-media") -> {
                        exactReads++
                        if (stored) {
                            json(
                                Json.encodeToString(entry),
                            )
                        } else {
                            json("""{"code":"library_entry_not_found","message":"absent"}""", HttpStatusCode.NotFound)
                        }
                    }
                    else -> json(Json.encodeToString(media))
                }
            }
            val vm = MediaDetailViewModel("m1", fixture.catalog, fixture.library, backgroundScope)
            vm.load()
            runCurrent()
            vm.add()
            vm.add()
            runCurrent()
            assertTrue(vm.state.value.uncertain)
            assertNull(vm.state.value.entry)
            assertEquals(1, posts)
            vm.add()
            runCurrent()
            assertEquals(1, posts)
            vm.reconcile()
            runCurrent()
            assertEquals(
                "e1",
                vm.state.value.entry
                    ?.id,
            )
            assertFalse(vm.state.value.uncertain)
            assertEquals(2, exactReads)
            assertTrue(fixture.library.revision.value > 0)
        }

    @Test fun conflictReloadRebasesOnlyEditedFieldsAndRequiresExplicitSave() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            var patches = 0
            var server = entry
            fixture.handler = { request ->
                when {
                    request.url.encodedPath.startsWith("/api/v1/catalog") -> json(Json.encodeToString(media))
                    request.method == HttpMethod.Patch -> {
                        patches++
                        if (patches ==
                            1
                        ) {
                            server = entry.copy(version = 2, status = "IN_PROGRESS", progress = 4)
                            json("""{"code":"concurrent_library_update","message":"changed"}""", HttpStatusCode.Conflict)
                        } else {
                            val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                            assertEquals("2", body.getValue("version").jsonPrimitive.content)
                            assertEquals("8", body.getValue("rating").jsonPrimitive.content)
                            assertEquals("null", body.getValue("progress").toString())
                            server = server.copy(version = 3, rating = 8)
                            json(Json.encodeToString(server))
                        }
                    }
                    else -> json(Json.encodeToString(server))
                }
            }
            val vm = EntryEditorViewModel("e1", fixture.catalog, fixture.library, backgroundScope)
            vm.load()
            runCurrent()
            vm.rating("8")
            vm.save()
            runCurrent()
            assertTrue(vm.state.value.conflict)
            assertEquals("8", vm.state.value.draft.rating)
            vm.reconcile()
            runCurrent()
            assertEquals(1, patches)
            assertEquals("4", vm.state.value.draft.progress)
            assertEquals("8", vm.state.value.draft.rating)
            assertEquals(
                2,
                vm.state.value.base
                    ?.version,
            )
            vm.save()
            runCurrent()
            assertEquals(2, patches)
            assertEquals(
                3,
                vm.state.value.base
                    ?.version,
            )
        }

    @Test fun lostSaveResponseIsReadBeforeRetryAndRetainsDraft() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            var patches = 0
            var server = entry
            fixture.handler = { request ->
                when {
                    request.url.encodedPath.startsWith("/api/v1/catalog") -> json(Json.encodeToString(media))
                    request.method == HttpMethod.Patch -> {
                        patches++
                        server = entry.copy(rating = 7, version = 2)
                        error("response lost")
                    }
                    else -> json(Json.encodeToString(server))
                }
            }
            val vm = EntryEditorViewModel("e1", fixture.catalog, fixture.library, backgroundScope)
            vm.load()
            runCurrent()
            vm.rating("7")
            vm.save()
            runCurrent()
            assertTrue(vm.state.value.uncertain)
            assertEquals("7", vm.state.value.draft.rating)
            vm.save()
            runCurrent()
            assertEquals(1, patches)
            vm.reconcile()
            runCurrent()
            assertFalse(vm.state.value.uncertain)
            assertEquals(
                2,
                vm.state.value.base
                    ?.version,
            )
            assertNotNull(vm.state.value.message)
            assertEquals(1, patches)
        }

    @Test fun cancelDeletionSendsNothingAndOnlyDomain404ConfirmsLostDelete() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            var deletes = 0
            var missing = "route_not_found"
            fixture.handler = { request ->
                when {
                    request.url.encodedPath.startsWith("/api/v1/catalog") -> json(Json.encodeToString(media))
                    request.method == HttpMethod.Delete -> {
                        deletes++
                        error("response lost")
                    }
                    deletes > 0 -> json("""{"code":"$missing","message":"absent"}""", HttpStatusCode.NotFound)
                    else -> json(Json.encodeToString(entry))
                }
            }
            val vm = EntryEditorViewModel("e1", fixture.catalog, fixture.library, backgroundScope)
            vm.load()
            runCurrent()
            vm.requestDelete()
            vm.cancelDelete()
            vm.confirmDelete()
            runCurrent()
            assertEquals(0, deletes)
            vm.requestDelete()
            vm.confirmDelete()
            vm.confirmDelete()
            runCurrent()
            assertEquals(1, deletes)
            vm.reconcile()
            runCurrent()
            assertFalse(vm.state.value.deleted)
            assertTrue(vm.state.value.uncertain)
            missing = "library_entry_not_found"
            vm.reconcile()
            runCurrent()
            assertTrue(vm.state.value.deleted)
        }

    @Test fun localProgressValidationAndFailedSaveKeepDraft() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            var patches = 0
            fixture.handler = { request ->
                when {
                    request.url.encodedPath.startsWith("/api/v1/catalog") -> json(Json.encodeToString(media))
                    request.method == HttpMethod.Patch -> {
                        patches++
                        json("""{"code":"invalid_library_entry","message":"bad"}""", HttpStatusCode.BadRequest)
                    }
                    else -> json(Json.encodeToString(entry))
                }
            }
            val vm = EntryEditorViewModel("e1", fixture.catalog, fixture.library, backgroundScope)
            vm.load()
            runCurrent()
            vm.progress("99")
            vm.save()
            runCurrent()
            assertEquals(0, patches)
            assertNotNull(vm.state.value.progressError)
            vm.progress("3")
            vm.save()
            vm.save()
            runCurrent()
            assertEquals(1, patches)
            assertEquals("3", vm.state.value.draft.progress)
            assertNotNull(vm.state.value.error)
            assertFalse(vm.state.value.pending)
        }

    @Test fun minimumPersonalRatingFilterIsSentToServerAndMetadataFailureKeepsPersonalData() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            fixture.handler = { request ->
                if (request.url.encodedPath == "/api/v1/library/items") {
                    assertEquals("7", request.url.parameters["minimumRating"])
                    json(Json.encodeToString(listOf(entry.copy(progress = 4, rating = 9, status = "IN_PROGRESS"))))
                } else {
                    json("""{"code":"unavailable","message":"down"}""", HttpStatusCode.ServiceUnavailable)
                }
            }
            val vm = LibraryViewModel(fixture.library, fixture.catalog, backgroundScope)
            vm.minimumRating(7)
            runCurrent()
            val row =
                vm.state.value.rows
                    .single()
            assertEquals(9, row.entry.rating)
            assertEquals(4, row.entry.progress)
            assertNull(row.media)
            assertNotNull(row.error)
        }

    @Test fun repeatedMetadataReadsUseMemoryCacheAndExplicitRefreshReadsServerAgain() =
        runTest {
            val fixture = Fixture()
            var reads = 0
            fixture.handler = {
                reads++
                json(Json.encodeToString(media.copy(ratingsCount = reads.toLong())))
            }
            assertEquals(1, fixture.catalog.media("m1").ratingsCount)
            assertEquals(1, fixture.catalog.media("m1").ratingsCount)
            assertEquals(1, reads)
            assertEquals(2, fixture.catalog.media("m1", refresh = true).ratingsCount)
            assertEquals(2, reads)
        }

    @Test fun recompositionDoesNotReloadAnInitializedEditorOrOverwriteItsDraft() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            var reads = 0
            fixture.handler = { request ->
                if (request.url.encodedPath.startsWith("/api/v1/catalog")) {
                    json(Json.encodeToString(media))
                } else {
                    reads++
                    json(Json.encodeToString(entry))
                }
            }
            val vm = EntryEditorViewModel("e1", fixture.catalog, fixture.library, backgroundScope)
            vm.load()
            runCurrent()
            vm.rating("8")
            vm.load()
            runCurrent()
            assertEquals("8", vm.state.value.draft.rating)
            assertEquals(1, reads)
            assertTrue(vm.state.value.hasChanges)
        }

    @Test fun uncertainSaveFreezesEditsUntilReadThenAllowsExplicitRatingRemoval() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            var server = entry
            var patches = 0
            fixture.handler = { request ->
                when {
                    request.url.encodedPath.startsWith("/api/v1/catalog") -> json(Json.encodeToString(media))
                    request.method == HttpMethod.Patch -> {
                        patches++
                        if (patches == 1) {
                            server = entry.copy(rating = 7, version = 2)
                            error("response lost after commit")
                        } else {
                            val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                            assertEquals("true", body.getValue("clearRating").jsonPrimitive.content)
                            server = server.copy(rating = null, version = 3)
                            json(Json.encodeToString(server))
                        }
                    }
                    else -> json(Json.encodeToString(server))
                }
            }
            val vm = EntryEditorViewModel("e1", fixture.catalog, fixture.library, backgroundScope)
            vm.load()
            runCurrent()
            vm.rating("7")
            vm.save()
            runCurrent()
            vm.rating("")
            vm.progress("4")
            vm.status("ON_HOLD")
            assertEquals(EntryDraft(rating = "7"), vm.state.value.draft)
            vm.reconcile()
            runCurrent()
            assertEquals("7", vm.state.value.draft.rating)
            assertEquals(1, patches)
            vm.rating("")
            vm.save()
            runCurrent()
            assertEquals(2, patches)
            assertNull(
                vm.state.value.base
                    ?.rating,
            )
            assertEquals("", vm.state.value.draft.rating)
        }

    @Test fun missingRecordDuringPatchReconciliationKeepsDraftAndDoesNotNavigateAway() =
        runTest {
            for (conflict in listOf(false, true)) {
                val fixture = Fixture()
                fixture.login()
                var patches = 0
                fixture.handler = { request ->
                    when {
                        request.url.encodedPath.startsWith("/api/v1/catalog") -> json(Json.encodeToString(media))
                        request.method == HttpMethod.Patch -> {
                            patches++
                            if (conflict) {
                                json("""{"code":"concurrent_library_update","message":"changed"}""", HttpStatusCode.Conflict)
                            } else {
                                error("response lost")
                            }
                        }
                        patches > 0 -> json("""{"code":"library_entry_not_found","message":"absent"}""", HttpStatusCode.NotFound)
                        else -> json(Json.encodeToString(entry))
                    }
                }
                val vm = EntryEditorViewModel("e1", fixture.catalog, fixture.library, backgroundScope)
                vm.load()
                runCurrent()
                vm.rating("8")
                vm.save()
                runCurrent()
                vm.reconcile()
                runCurrent()
                assertFalse(vm.state.value.deleted)
                assertEquals("8", vm.state.value.draft.rating)
                assertTrue(vm.state.value.hasChanges)
                assertNotNull(vm.state.value.error)
                vm.save()
                runCurrent()
                assertEquals(1, patches)
            }
        }

    @Test fun failedNewFilterDoesNotDisplayRowsOrPaginationFromPreviousFilter() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            fixture.handler = { request ->
                when {
                    request.url.encodedPath.startsWith("/api/v1/catalog") -> json(Json.encodeToString(media))
                    request.url.parameters["status"] == "COMPLETED" ->
                        json("""{"code":"unavailable","message":"down"}""", HttpStatusCode.ServiceUnavailable)
                    else -> json(Json.encodeToString(List(20) { entry.copy(id = "e$it") }))
                }
            }
            val vm = LibraryViewModel(fixture.library, fixture.catalog, backgroundScope)
            vm.reload()
            runCurrent()
            assertEquals(20, vm.state.value.rows.size)
            assertTrue(vm.state.value.hasMore)
            vm.filter("COMPLETED")
            runCurrent()
            assertEquals("COMPLETED", vm.state.value.status)
            assertNotNull(vm.state.value.error)
            assertTrue(
                vm.state.value.rows
                    .isEmpty(),
            )
            assertFalse(vm.state.value.hasMore)
        }

    @Test fun reloadingDetailAfterExternalDeletionClearsObsoleteAddedMessage() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            fixture.handler = { request ->
                when {
                    request.url.encodedPath.startsWith("/api/v1/catalog") -> json(Json.encodeToString(media))
                    request.method == HttpMethod.Post -> json(Json.encodeToString(entry), HttpStatusCode.Created)
                    else -> json("""{"code":"library_entry_not_found","message":"absent"}""", HttpStatusCode.NotFound)
                }
            }
            val vm = MediaDetailViewModel("m1", fixture.catalog, fixture.library, backgroundScope)
            vm.load()
            runCurrent()
            vm.add()
            runCurrent()
            assertNotNull(vm.state.value.message)
            assertNotNull(vm.state.value.entry)
            vm.load()
            runCurrent()
            assertNull(vm.state.value.entry)
            assertNull(vm.state.value.message)
        }

    @Test fun typeFilterFindsProgressBeyondTheFirstPage() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            val offsets = mutableListOf<Int>()
            fixture.handler = { request ->
                if (request.url.encodedPath == "/api/v1/library/items") {
                    val offset = request.url.parameters["offset"]!!.toInt()
                    offsets += offset
                    val page =
                        if (offset == 0) {
                            (0 until 20).map { entry.copy(id = "e$it", mediaId = "movie$it") }
                        } else {
                            listOf(entry.copy(id = "anime-entry", mediaId = "anime"))
                        }
                    json(Json.encodeToString(page))
                } else {
                    val id = request.url.encodedPath.substringAfterLast('/')
                    json(Json.encodeToString(media.copy(id = id, type = if (id.startsWith("movie")) "MOVIE" else "ANIME")))
                }
            }
            val vm = LibraryViewModel(fixture.library, fixture.catalog, backgroundScope)
            vm.reload()
            runCurrent()
            vm.type("ANIME")
            runCurrent()
            assertTrue(20 in offsets, "Type filtering must reach a match on the next page")
            assertEquals(
                listOf("anime-entry"),
                vm.state.value.rows
                    .map { it.entry.id },
            )
            assertFalse(vm.state.value.hasMore)
        }

    @Test fun typeFilterFindsFavoritesBeyondTheFirstPage() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            val offsets = mutableListOf<Int>()
            fixture.handler = { request ->
                if (request.url.encodedPath == "/api/v1/library/favorites") {
                    val offset = request.url.parameters["offset"]!!.toInt()
                    offsets += offset
                    val ids = if (offset == 0) (0 until 20).map { "movie$it" } else listOf("anime")
                    json(ids.joinToString(prefix = "[", postfix = "]") { """{"mediaId":"$it","favorite":true}""" })
                } else {
                    val id = request.url.encodedPath.substringAfterLast('/')
                    json(Json.encodeToString(media.copy(id = id, type = if (id.startsWith("movie")) "MOVIE" else "ANIME")))
                }
            }
            val vm = LibraryViewModel(fixture.library, fixture.catalog, backgroundScope)
            vm.favoritesOnly(true)
            runCurrent()
            vm.type("ANIME")
            runCurrent()
            assertTrue(20 in offsets, "Favorites type filtering must reach the next page")
            assertEquals(
                listOf("anime"),
                vm.state.value.favorites
                    .map { it.mediaId },
            )
            assertFalse(vm.state.value.hasMore)
        }

    @Test fun delayedQuickProgressBlocksTheSameEntryInOtherControllers() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            val release = CompletableDeferred<Unit>()
            var writes = 0
            fixture.handler = { request ->
                when {
                    request.method == HttpMethod.Patch -> {
                        writes++
                        release.await()
                        json(Json.encodeToString(entry.copy(progress = 1, version = 2, status = "IN_PROGRESS")))
                    }
                    request.url.encodedPath.startsWith("/api/v1/catalog/") -> json(Json.encodeToString(media))
                    else -> json(Json.encodeToString(entry))
                }
            }
            val editor = EntryEditorViewModel(entry.id, fixture.catalog, fixture.library, backgroundScope)
            editor.load()
            runCurrent()
            editor.rating("8")
            val quick = QuickProgressViewModel(fixture.library, backgroundScope)
            quick.advance(entry, media)
            runCurrent()
            val other = QuickProgressViewModel(fixture.library, backgroundScope)
            other.advance(entry, media)
            editor.save()
            runCurrent()
            assertEquals(1, writes, "One entry cannot have competing quick/editor writes")
            assertEquals("8", editor.state.value.draft.rating)
            release.complete(Unit)
            runCurrent()
        }

    @Test fun unrelatedNotFoundDoesNotResolveUnknownQuickProgress() =
        runTest {
            val fixture = Fixture()
            fixture.login()
            var code = "route_not_found"
            fixture.handler = { request ->
                if (request.method == HttpMethod.Patch) {
                    json("{}", HttpStatusCode.GatewayTimeout)
                } else {
                    json("""{"code":"$code","message":"absent"}""", HttpStatusCode.NotFound)
                }
            }
            val quick = QuickProgressViewModel(fixture.library, backgroundScope)
            quick.advance(entry, media)
            runCurrent()
            quick.reconcile()
            runCurrent()
            assertTrue(quick.state.value.uncertain)
            code = "library_entry_not_found"
            quick.reconcile()
            runCurrent()
            assertFalse(quick.state.value.uncertain)
        }
}
