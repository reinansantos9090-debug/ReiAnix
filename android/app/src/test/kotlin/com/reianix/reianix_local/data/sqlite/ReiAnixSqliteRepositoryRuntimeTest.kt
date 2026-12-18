package com.reianix.reianix_local.data.sqlite

import android.content.Context
import android.app.Application
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.net.Uri
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import com.reianix.reianix_local.data.sqlite.ReiAnixLibraryQueryService
import com.reianix.reianix_local.data.sqlite.ReiAnixLibraryQueryResult
import com.reianix.reianix_local.data.collections.ReiAnixPersonalCollectionsRepository
import com.reianix.reianix_local.data.anilist.readPersistedArtworkDiscoveryAttemptTimes
import com.reianix.reianix_local.data.anilist.writePersistedArtworkDiscoveryAttemptAt
import org.robolectric.annotation.Config
import kotlinx.coroutines.runBlocking
import java.io.File

/**
 * Runtime tests against the Android SQLite engine through Robolectric.
 *
 * These are local JVM tests, not instrumented/device/emulator tests. A plain
 * Android Application is used intentionally: ReiAnixApplication launches the real
 * process bootstrap, which would race the synthetic database fixture in the same
 * app-private data directory. The fixture DDL comes from the canonical v29 contract.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiAnixSqliteRepositoryRuntimeTest {
    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    private val databaseFile: File
        get() = File(File(context.filesDir, "data"), ReiAnixSqliteDatabase.DATABASE_FILE_NAME)

    @Before
    fun resetFixture() {
        cleanupFixture()
    }

    @After
    fun cleanupFixture() {
        databaseFile.delete()
        File(databaseFile.path + "-wal").delete()
        File(databaseFile.path + "-shm").delete()
        databaseFile.parentFile?.delete()
    }

    @Test
    fun personalCollectionsPersistOrderedMembershipAndCustomPosterInCanonicalSqlite() = runBlocking {
        createCanonicalFixture()
        val firstSession = ReiAnixPersonalCollectionsRepository(context)
        val collection = firstSession.create("Obras-primas")
        assertEquals(1, firstSession.load().size)
        firstSession.toggleAnime(collection.id, 1L)
        firstSession.toggleAnime(collection.id, 2L)
        firstSession.setCover(collection.id, 2L)
        firstSession.moveAnime(collection.id, 2L, -1)
        firstSession.rename(collection.id, "Meus 10 favoritos")

        // A new service instance must read the exact order and cover from SQLite.
        val reopened = ReiAnixPersonalCollectionsRepository(context)
        val persisted = reopened.load().single()
        assertEquals("Meus 10 favoritos", persisted.name)
        assertEquals(listOf(2L, 1L), persisted.animeIds)
        assertEquals(2L, persisted.effectiveCoverId)

        // Dropping a dragged anime persists its entire new ordering in one write.
        reopened.reorderAnimes(collection.id, listOf(1L, 2L))
        assertEquals(listOf(1L, 2L), ReiAnixPersonalCollectionsRepository(context).load().single().animeIds)
        assertEquals(2L, reopened.load().single().effectiveCoverId)

        // Reject duplicates or stale drag snapshots without deleting any member.
        try {
            reopened.reorderAnimes(collection.id, listOf(1L, 1L))
            fail("Reordering cannot duplicate or lose an anime.")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("coleção"))
        }
        assertEquals(listOf(1L, 2L), reopened.load().single().animeIds)

        try {
            reopened.setCover(collection.id, 900L)
            fail("A capa deve ser um anime membro.")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("capa"))
        }

        reopened.toggleAnime(collection.id, 2L)
        assertEquals(listOf(1L), reopened.load().single().animeIds)
        assertEquals(1L, reopened.load().single().effectiveCoverId)
        reopened.delete(collection.id)
        assertTrue(reopened.load().isEmpty())

        // No anime/video rows were removed by a collection mutation.
        assertNotNull(ReiAnixSqliteLibraryRepository(context).getAnime(1L))
        assertEquals(29, ReiAnixSqliteLibraryRepository(context).inspectSchema().schemaVersion)
    }

    @Test
    fun transactionOutcomeCallbackDistinguishesCommittedAndRolledBackWrites() = runBlocking {
        createCanonicalFixture()
        val database = ReiAnixSqliteDatabase(context)
        val outcomes = mutableListOf<ReiAnixSqliteTransactionOutcome>()

        database.transaction(onOutcome = { outcomes += it }) { connection ->
            connection.execSQL(
                "INSERT INTO preferences(key, value, updated_at) VALUES(?, ?, ?)",
                arrayOf("native.test.transaction_outcome", "committed", 1.0),
            )
        }
        assertEquals(listOf(ReiAnixSqliteTransactionOutcome.COMMITTED), outcomes)

        outcomes.clear()
        try {
            database.transaction(onOutcome = { outcomes += it }) { connection ->
                connection.execSQL(
                    "UPDATE preferences SET value = ? WHERE key = ?",
                    arrayOf("rolled-back", "native.test.transaction_outcome"),
                )
                throw IllegalStateException("force rollback for outcome callback test")
            }
            fail("The transaction block must propagate its original failure.")
        } catch (expected: IllegalStateException) {
            assertEquals("force rollback for outcome callback test", expected.message)
        }

        assertEquals(listOf(ReiAnixSqliteTransactionOutcome.ROLLED_BACK), outcomes)
        assertEquals(
            "committed",
            ReiAnixSqliteSettingsRepository(context)
                .getPreference("native.test.transaction_outcome")?.value,
        )
    }

    @Test
    fun artworkDiscoveryAttemptTimestampsPersistInCanonicalPreferencesAcrossDatabaseInstances() = runBlocking {
        createCanonicalFixture()
        val firstDatabase = ReiAnixSqliteDatabase(context)
        writePersistedArtworkDiscoveryAttemptAt(firstDatabase, animeId = 1L, attemptAtSeconds = 200_000.25)
        writePersistedArtworkDiscoveryAttemptAt(firstDatabase, animeId = 812L, attemptAtSeconds = 300_000.75)

        // A distinct database wrapper models a later service/process instance.
        val reopenedDatabase = ReiAnixSqliteDatabase(context)
        val attempts = readPersistedArtworkDiscoveryAttemptTimes(reopenedDatabase)
        assertEquals(200_000.25, attempts[1L]!!, 0.0)
        assertEquals(300_000.75, attempts[812L]!!, 0.0)
        assertEquals(2, attempts.size)

        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertEquals(29, schema.schemaVersion)
        assertTrue(schema.missingRequiredTables.isEmpty())
        assertTrue(schema.missingRequiredColumns.isEmpty())
    }

    @Test
    fun missingCanonicalDatabaseIsNotCreatedOrReportedAsAnEmptyLibrary() = runBlocking {
        assertFalse(databaseFile.exists())
        try {
            ReiAnixSqliteLibraryRepository(context).inspectSchema()
            fail("A missing database must fail instead of becoming an empty catalog.")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("existing canonical SQLite database"))
        }
        assertFalse("Opening a missing DB must not create the canonical file.", databaseFile.exists())
    }


    @Test
    fun initializationCreatesFreshCanonicalDatabaseOnlyAfterExplicitAuthorization() = runBlocking {
        val database = ReiAnixSqliteDatabase(context)
        assertFalse("The fixture starts without a canonical database.", databaseFile.exists())

        try {
            database.initializeOrMigrate(allowCreate = false)
            fail("A missing database must not be created without explicit fresh-install authorization.")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("creation was not authorized"))
        }
        assertFalse("Refused initialization must leave the database absent.", databaseFile.exists())

        val created = database.initializeOrMigrate(allowCreate = true)
        assertTrue(databaseFile.isFile)
        assertEquals(29, created.schemaVersion)
        assertEquals(0, created.sqliteUserVersion)
        assertTrue("Fresh schema must satisfy the runtime contract.", created.supportsCompatibleRuntimeContract)
        assertTrue(created.missingRequiredTables.isEmpty())
        assertTrue(created.missingRequiredColumns.isEmpty())
        assertTrue(created.missingRequiredIndexes.isEmpty())
        val canonicalTables = loadCanonicalSchemaFixture().getJSONArray("tables")
        val requiredTables = (0 until canonicalTables.length())
            .map { canonicalTables.getString(it) }
            .toSet()
        assertEquals("The canonical fixture must define the 14 v29 tables.", 14, requiredTables.size)
        assertTrue(
            "Fresh initialization is missing canonical tables: ${requiredTables - created.tables}",
            created.tables.containsAll(requiredTables),
        )

        val repeated = database.initializeOrMigrate(allowCreate = false)
        assertTrue("Reinitialization must remain compatible.", repeated.supportsCompatibleRuntimeContract)
        assertEquals(29, repeated.schemaVersion)
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT COUNT(*) FROM schema_migrations WHERE version = 29", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Repeated initialization must not duplicate the v29 marker.", 1, cursor.getInt(0))
            }
        }
    }

    @Test
    fun initializationIsIdempotentAndPreservesExistingCanonicalCatalogData() = runBlocking {
        createCanonicalFixture()
        val originalCanonicalPath = databaseFile.canonicalPath
        val database = ReiAnixSqliteDatabase(context)

        val first = database.initializeOrMigrate(allowCreate = false)
        assertTrue("Existing canonical data must remain compatible: ${first.incompatibilities}", first.supportsCompatibleRuntimeContract)
        val second = database.initializeOrMigrate(allowCreate = false)
        assertTrue("Repeated migration must remain compatible: ${second.incompatibilities}", second.supportsCompatibleRuntimeContract)
        assertEquals(originalCanonicalPath, databaseFile.canonicalPath)

        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT title, personal_note, favorite FROM anime WHERE id = 1", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Original Title", cursor.getString(0))
                assertEquals("keep this note", cursor.getString(1))
                assertEquals(1, cursor.getInt(2))
            }
            db.rawQuery("SELECT path, progress FROM episodes WHERE id = 7", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("/media/show/episode-01.mkv", cursor.getString(0))
                assertEquals(11.0, cursor.getDouble(1), 0.0)
            }
            db.rawQuery("SELECT name FROM folders WHERE path = '/media/show'", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Show Folder", cursor.getString(0))
            }
            db.rawQuery("SELECT value FROM preferences WHERE key = 'theme'", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("light", cursor.getString(0))
            }
            db.rawQuery("SELECT COUNT(*) FROM schema_migrations WHERE version = 29", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
        }
    }

    @Test
    fun initializationRejectsMissingCoreTablesWithoutRecreatingThemOrReplacingTheCatalog() = runBlocking {
        createCanonicalFixture()
        val originalCanonicalPath = databaseFile.canonicalPath
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("DROP TABLE folders")
        }

        try {
            ReiAnixSqliteDatabase(context).initializeOrMigrate(allowCreate = true)
            fail("An existing database missing a core table must require recovery, not auto-recreate it.")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("missing existing core tables"))
            assertTrue(expected.message.orEmpty().contains("folders"))
        }

        assertTrue(databaseFile.isFile)
        assertEquals(originalCanonicalPath, databaseFile.canonicalPath)
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'folders'", null).use { cursor ->
                assertFalse("The missing core table must stay missing until explicit recovery.", cursor.moveToFirst())
            }
            db.rawQuery("SELECT title FROM anime WHERE id = 1", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Original Title", cursor.getString(0))
            }
            db.rawQuery("SELECT progress FROM episodes WHERE id = 7", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(11.0, cursor.getDouble(0), 0.0)
            }
        }
    }

    @Test
    fun initializationRejectsCorruptExistingDatabaseWithoutReplacingItsBytes() = runBlocking {
        databaseFile.parentFile?.mkdirs()
        databaseFile.writeText("not a sqlite database", Charsets.UTF_8)
        val originalBytes = databaseFile.readBytes()

        try {
            ReiAnixSqliteDatabase(context).initializeOrMigrate(allowCreate = true)
            fail("Initialization must reject a corrupt existing database rather than replace it.")
        } catch (expected: Exception) {
            assertTrue(
                "Expected an SQLite open/corruption failure, got ${expected::class.java.name}",
                expected is ReiAnixSqliteOpenException || expected is SQLiteException,
            )
        }

        assertTrue(databaseFile.exists())
        assertEquals(originalBytes.toList(), databaseFile.readBytes().toList())
    }

    @Test
    fun initializationRejectsEmptyExistingDatabaseWithoutReplacingIt() = runBlocking {
        databaseFile.parentFile?.mkdirs()
        databaseFile.writeBytes(byteArrayOf())

        try {
            ReiAnixSqliteDatabase(context).initializeOrMigrate(allowCreate = true)
            fail("An empty existing file must require recovery instead of fresh creation.")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("empty or is not a regular file"))
        }

        assertTrue(databaseFile.exists())
        assertEquals(0L, databaseFile.length())
    }

    @Test
    fun initializationDoesNotOverwriteAnUnexpectedSqliteUserVersion() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("PRAGMA user_version = 29")
        }

        try {
            ReiAnixSqliteDatabase(context).initializeOrMigrate(allowCreate = false)
            fail("Initialization must reject an unexpected PRAGMA user_version without silently changing it.")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("SQLite user_version is 29"))
            assertTrue(expected.message.orEmpty().contains("expected 0"))
        }

        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("PRAGMA user_version", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(29, cursor.getInt(0))
            }
            db.rawQuery("SELECT title FROM anime WHERE id = 1", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Original Title", cursor.getString(0))
            }
        }
    }


    @Test
    fun bootstrapKeepsNativeServicesGatedWhenCanonicalCoreTablesAreMissing() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("DROP TABLE folders")
        }

        val bootstrap = com.reianix.reianix_local.ReiAnixAppDependencies(context).bootstrap
        bootstrap.awaitStarted()
        val state = bootstrap.state.value

        assertTrue("A canonical database missing a core table must require recovery.", state.recoveryRequired)
        assertEquals(
            com.reianix.reianix_local.ReiAnixBootstrapPersistenceStatus.RECOVERY_REQUIRED,
            state.persistenceStatus,
        )
        assertEquals(
            com.reianix.reianix_local.ReiAnixBootstrapStage.RECOVERY_REQUIRED,
            state.stage,
        )
        assertFalse(
            "Native services must not be published as ready while core tables are missing.",
            state.completedStages.contains(com.reianix.reianix_local.ReiAnixBootstrapStage.NATIVE_SERVICES_READY),
        )
        assertFalse(
            state.completedStages.contains(com.reianix.reianix_local.ReiAnixBootstrapStage.STARTING_NATIVE_COMMAND_DISPATCHER),
        )
    }

    @Test
    fun readsPreexistingCatalogAndReportsVersionWithoutChangingSchema() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)

        val schemaBefore = repository.inspectSchema()
        println("Prompt 4 SQLite fixture incompatibilities: ${schemaBefore.incompatibilities}")
        assertEquals(29, schemaBefore.schemaVersion)
        assertTrue(schemaBefore.missingRequiredTables.isEmpty())
        assertTrue(schemaBefore.missingRequiredColumns.isEmpty())
        assertTrue(schemaBefore.missingRequiredIndexes.isEmpty())
        // Android SQLite may expose platform metadata tables, and compatible
        // extension tables must survive inspection. Validate the complete
        // canonical table set rather than assuming the physical DB has no extras.
        val fixtureTables = loadCanonicalSchemaFixture().getJSONArray("tables")
        val canonicalTables = (0 until fixtureTables.length())
            .map { fixtureTables.getString(it) }
            .toSet()
        assertEquals("The canonical LibraryStore schema has 14 tables", 14, canonicalTables.size)
        assertTrue(
            "Runtime SQLite is missing canonical tables: ${canonicalTables - schemaBefore.tables}",
            schemaBefore.tables.containsAll(canonicalTables),
        )
        assertTrue("SQLite contract incompatibilities: ${schemaBefore.incompatibilities}", schemaBefore.supportsCurrentContract)
        assertEquals(listOf("ok"), repository.quickCheck())

        val anime = repository.getAnime(1L)
        assertNotNull(anime)
        assertEquals("Original Title", anime!!.title)
        assertEquals("catalog-key", anime.lookupTitle)
        assertEquals(1, repository.listAnime().size)

        val episode = repository.getEpisode(7L)
        assertNotNull(episode)
        assertEquals("/media/show/episode-01.mkv", episode!!.path)
        assertEquals(11.0, episode.progress!!, 0.0)
        assertEquals(1, repository.listEpisodes(1L).size)
        assertEquals(1, repository.listFolders().size)
        assertEquals(1, repository.artworkForAnime(1L).size)

        // Reopen through a separate repository/SQLite connection and verify the
        // schema marker and persisted data remain intact.
        val reopened = ReiAnixSqliteLibraryRepository(context)
        assertEquals("Original Title", reopened.getAnime(1L)!!.title)
        assertEquals(29, reopened.inspectSchema().schemaVersion)
        assertTrue(reopened.inspectSchema().missingRequiredTables.isEmpty())
        assertTrue(reopened.inspectSchema().missingRequiredColumns.isEmpty())
        assertTrue(reopened.inspectSchema().missingRequiredIndexes.isEmpty())
    }

    @Test
    fun runtimeSchemaMetadataMatchesEveryColumnAndIndexInCanonicalFixture() = runBlocking {
        createCanonicalFixture()
        val fixture = loadCanonicalSchemaFixture()
        val snapshot = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertEquals(fixture.getInt("sqlite_user_version"), snapshot.sqliteUserVersion)

        val canonicalTables = fixture.getJSONArray("tables")
        for (tableIndex in 0 until canonicalTables.length()) {
            val table = canonicalTables.getString(tableIndex)
            val canonicalColumns = fixture.getJSONObject("columns").getJSONArray(table)
            val actualColumns = snapshot.columnSnapshots[table].orEmpty()
            assertEquals("Column count differs for $table", canonicalColumns.length(), actualColumns.size)
            for (columnIndex in 0 until canonicalColumns.length()) {
                val expected = canonicalColumns.getJSONObject(columnIndex)
                val columnName = expected.getString("name")
                val actual = actualColumns[columnName]
                    ?: throw AssertionError("$table.$columnName missing from PRAGMA table_info")
                assertEquals(table + "." + columnName + " type", expected.getString("type").uppercase(), actual.declaredType)
                assertEquals(table + "." + columnName + " nullability", expected.getBoolean("not_null"), actual.notNull)
                assertEquals(table + "." + columnName + " primary key", expected.getInt("primary_key_position"), actual.primaryKeyPosition)
                val expectedDefault = if (expected.isNull("default")) null else expected.getString("default").replace(Regex("\\s+"), " ").trim()
                assertEquals(table + "." + columnName + " default", expectedDefault, actual.defaultValue)
            }
        }

        val canonicalIndexes = fixture.getJSONArray("indexes")
        for (index in 0 until canonicalIndexes.length()) {
            val expected = canonicalIndexes.getJSONObject(index)
            val indexName = expected.getString("name")
            val actual = snapshot.indexSnapshots[indexName]
                ?: throw AssertionError("Index $indexName missing from SQLite metadata")
            assertEquals(expected.getString("table"), actual.table)
            assertEquals(expected.getBoolean("unique"), actual.unique)
            assertEquals(expected.getBoolean("partial"), actual.partial)
            val expectedColumns = expected.getJSONArray("columns")
            val expectedNames = (0 until expectedColumns.length()).map { expectedColumns.getJSONObject(it).getString("name") }
            assertEquals(expectedNames, actual.columns.map { it.name.orEmpty() })
            val expectedColumnIds = (0 until expectedColumns.length()).map { expectedColumns.getJSONObject(it).getInt("column_id") }
            assertEquals(expectedColumnIds, actual.columns.map { it.columnId })
            val expectedExpressions = (0 until expectedColumns.length()).map { expectedColumns.getJSONObject(it).getBoolean("expression") }
            assertEquals(expectedExpressions, actual.columns.map { it.expression })
            val expectedDescending = (0 until expectedColumns.length())
                .filter { expectedColumns.getJSONObject(it).getBoolean("descending") }
                .map { expectedColumns.getJSONObject(it).getString("name") }
                .toSet()
            assertEquals(expectedDescending, actual.columns.mapIndexedNotNull { columnIndex, column ->
                if (column.descending) expectedNames.getOrNull(columnIndex) else null
            }.toSet())
            for (columnIndex in 0 until expectedColumns.length()) {
                val expectedColumn = expectedColumns.getJSONObject(columnIndex)
                assertEquals(
                    "Index collation ${expected.getString("name")}.${expectedColumn.getString("name")}",
                    expectedColumn.optString("collation").uppercase(),
                    actual.columns[columnIndex].collation,
                )
            }
            val expectedPredicate = if (expected.isNull("predicate")) null else expected.getString("predicate")
            if (expectedPredicate != null) {
                assertEquals(expectedPredicate.replace(Regex("\\s+"), " ").trim().uppercase(), actual.predicate)
            }
        }

        val tableContract = fixture.getJSONObject("table_contract")
        for (tableIndex in 0 until canonicalTables.length()) {
            val tableName = canonicalTables.getString(tableIndex)
            val expected = tableContract.getJSONObject(tableName)
            val actual = snapshot.tableContract[tableName]
                ?: throw AssertionError("Table contract metadata missing for $tableName")
            assertEquals(expected.getBoolean("strict"), actual.strict)
            assertEquals(expected.getBoolean("without_rowid"), actual.withoutRowId)
            val checks = expected.getJSONArray("checks")
            assertEquals(
                (0 until checks.length()).map { checks.getString(it) },
                actual.checks,
            )
        }
        val expectedTriggers = fixture.getJSONArray("triggers")
        assertEquals(expectedTriggers.length(), snapshot.triggers.size)
        for (triggerIndex in 0 until expectedTriggers.length()) {
            val expected = expectedTriggers.getJSONObject(triggerIndex)
            val actual = snapshot.triggers[expected.getString("name")]
                ?: throw AssertionError("Trigger ${expected.getString("name")} missing")
            assertEquals(expected.getString("table"), actual.table)
            assertEquals(expected.getString("sql"), actual.sql)
        }

        val canonicalForeignKeys = fixture.getJSONObject("foreign_keys")
        for (tableIndex in 0 until canonicalTables.length()) {
            val tableName = canonicalTables.getString(tableIndex)
            val expectedKeys = canonicalForeignKeys.getJSONArray(tableName)
            val expectedKeysInOrder = buildList {
                for (keyIndex in 0 until expectedKeys.length()) {
                    val key = expectedKeys.getJSONObject(keyIndex)
                    add(
                        ReiAnixSqliteForeignKeySnapshot(
                            id = key.getInt("id"),
                            sequence = key.getInt("sequence"),
                            table = key.getString("table"),
                            from = key.getString("from"),
                            to = key.getString("to"),
                            onUpdate = key.getString("on_update").uppercase(),
                            onDelete = key.getString("on_delete").uppercase(),
                            match = key.getString("match").uppercase(),
                        ),
                    )
                }
            }.sortedWith(compareBy<ReiAnixSqliteForeignKeySnapshot> { it.id }.thenBy { it.sequence })
            assertEquals("Foreign keys differ for $tableName", expectedKeysInOrder, snapshot.foreignKeys[tableName].orEmpty())
        }
        assertTrue(snapshot.supportsCurrentContract)
    }

    @Test
    fun compatibleLegacyColumnsAndIndexesRemainReadableWithoutRebuildingUserTables() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("ALTER TABLE episodes ADD COLUMN legacy_annotation TEXT")
            db.execSQL("CREATE INDEX idx_legacy_episode_annotation ON episodes(legacy_annotation)")
            db.execSQL("UPDATE episodes SET legacy_annotation='preserve-me' WHERE id=7")
        }

        val repository = ReiAnixSqliteLibraryRepository(context)
        val schema = repository.inspectSchema()
        println(
            "LEGACY_COMPATIBILITY_DIAGNOSTIC " +
                "supported=${schema.supportsCompatibleRuntimeContract} " +
                "strict=${schema.supportsCurrentContract} " +
                "issues=${schema.incompatibilities} " +
                "missingTables=${schema.missingRequiredTables} " +
                "missingColumns=${schema.missingRequiredColumns} " +
                "missingIndexes=${schema.missingRequiredIndexes} " +
                "integrityErrors=${schema.integrityErrors} " +
                "foreignKeyViolations=${schema.foreignKeyViolations}",
        )
        assertFalse("Strict diagnostics must continue reporting legacy schema drift.", schema.supportsCurrentContract)
        assertTrue(
            "Ordinary legacy columns/indexes must not route an otherwise healthy catalog to Recovery Mode: ${schema.incompatibilities}",
            schema.supportsCompatibleRuntimeContract,
        )
        assertEquals("Original Title", repository.getAnime(1L)?.title)
        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT legacy_annotation FROM episodes WHERE id=7", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("preserve-me", cursor.getString(0))
            }
        }
    }

    @Test
    fun migrationRepairsStaleCanonicalIndexDefinitionWithoutRebuildingCatalogTables() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("DROP INDEX IF EXISTS idx_episodes_anime_playback")
            db.execSQL("CREATE INDEX idx_episodes_anime_playback ON episodes(anime_id)")
        }

        val database = ReiAnixSqliteDatabase(context)
        val migrated = database.initializeOrMigrate(allowCreate = false)
        assertTrue("Migration should restore the canonical index: ${migrated.incompatibilities}", migrated.supportsCurrentContract)
        assertEquals(
            listOf("anime_id", "missing", "watched", "last_played_at"),
            migrated.indexSnapshots["idx_episodes_anime_playback"]?.columns?.mapNotNull { it.name },
        )
        assertEquals("Original Title", ReiAnixSqliteLibraryRepository(database).getAnime(1L)?.title)
    }

    @Test
    fun applicationRepositoryRejectsAnIncompatibleSchemaBeforeServingRows() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("ALTER TABLE episodes RENAME COLUMN file_name TO old_file_name")
        }
        try {
            ReiAnixSqliteLibraryRepository(context).getAnime(1L)
            fail("A repository read must reject an incompatible schema, not only expose a diagnostic snapshot.")
        } catch (expected: ReiAnixSqliteSchemaMismatchException) {
            assertTrue(expected.incompatibilities.any {
                it.contains("episodes.file_name") || it.contains("unexpected columns in episodes")
            })
        }
    }

    @Test
    fun additiveTablesOutsideTheCanonicalNamespaceDoNotInvalidateTheLibraryContract() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("CREATE TABLE extension_cache (key TEXT PRIMARY KEY, value TEXT)")
        }
        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertTrue(schema.tables.contains("extension_cache"))
        assertTrue(schema.supportsCurrentContract)
    }

    @Test
    fun foreignKeyDataViolationsAreReportedWithoutRepairingRows() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.setForeignKeyConstraintsEnabled(false)
            db.execSQL(
                "INSERT INTO episodes(id, anime_id, path, file_name, season) " +
                    "VALUES (99, 999, '/orphan/episode.mkv', 'episode.mkv', 1)",
            )
        }
        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertFalse(schema.supportsCurrentContract)
        assertTrue(schema.foreignKeyViolations.isNotEmpty())
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT COUNT(*) FROM episodes WHERE id = 99", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
        }
    }

    @Test
    fun unexpectedTriggerIsRejectedBecauseItCanChangeCatalogWrites() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL(
                "CREATE TRIGGER injected_contract_trigger AFTER INSERT ON anime " +
                    "BEGIN UPDATE anime SET favorite = 1 WHERE id = NEW.id; END",
            )
        }
        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertFalse(schema.supportsCurrentContract)
        assertTrue(schema.incompatibilities.any { it.contains("trigger names differ") })
    }

    @Test
    fun checkConstraintNotPresentInCanonicalContractIsDetected() = runBlocking {
        createCanonicalFixture { schema ->
            replaceCreateTableStatement(schema, "folders") { sql ->
                sql.replace("saf_identity TEXT", "saf_identity TEXT CHECK (length(saf_identity) >= 0)")
            }
        }
        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertFalse(schema.supportsCurrentContract)
        assertTrue(schema.incompatibilities.any { it.contains("folders CHECK constraints") })
    }

    @Test
    fun generatedColumnIsDetectedByTableXinfoAndRejectedAtTheRuntimeBoundary() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL(
                "ALTER TABLE episodes ADD COLUMN generated_label TEXT " +
                    "GENERATED ALWAYS AS (path || '.generated') VIRTUAL",
            )
        }
        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertFalse(schema.supportsCurrentContract)
        assertTrue(schema.incompatibilities.any { it.contains("unexpected columns in episodes") })
    }

    @Test
    fun playbackUpdatePersistsAcrossConnectionsAndRollbackRestoresPreviousProgress() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)

        val updated = repository.updatePlaybackProgress(
            ReiAnixPlaybackProgressUpdate(
                episodeId = 7L,
                progress = 321.5,
                duration = 1500.0,
                watched = true,
                playedAtEpochSeconds = 1_700_000_000.0,
            ),
        )
        assertEquals(321.5, updated.progress!!, 0.0)
        assertEquals(1500.0, updated.duration!!, 0.0)
        assertEquals(true, updated.watched)

        val reopened = ReiAnixSqliteLibraryRepository(context)
        assertEquals(321.5, reopened.getEpisode(7L)!!.progress!!, 0.0)

        val database = ReiAnixSqliteDatabase(context)
        try {
            database.transaction { connection ->
                connection.execSQL(
                    "UPDATE episodes SET progress = ? WHERE id = ?",
                    arrayOf(999.0, 7L),
                )
                throw IllegalStateException("force rollback")
            }
            fail("The transaction exception must propagate.")
        } catch (expected: IllegalStateException) {
            assertEquals("force rollback", expected.message)
        }
        assertEquals(
            "The failed transaction must roll back the SQLite write.",
            321.5,
            repository.getEpisode(7L)!!.progress!!,
            0.0,
        )
    }

    @Test
    fun settingsWritesAreVisibleAfterReopenAndDeleteOnlyTheNamedKey() = runBlocking {
        createCanonicalFixture()
        val settings = ReiAnixSqliteSettingsRepository(context)
        settings.setPreference(" player.volume ", "0.65", 1_700_000_001.0)
        settings.setPreference("theme", "dark", 1_700_000_002.0)

        val reopened = ReiAnixSqliteSettingsRepository(context)
        assertEquals("0.65", reopened.getPreference("player.volume")!!.value)
        assertEquals(1_700_000_001.0, reopened.getPreference("player.volume")!!.updatedAt, 0.0)
        assertEquals("dark", reopened.getPreference("theme")!!.value)
        assertTrue(reopened.removePreference("player.volume"))
        assertNull(reopened.getPreference("player.volume"))
        assertEquals("dark", reopened.getPreference("theme")!!.value)
    }

    @Test
    fun settingsBatchWritesAreAtomicAndUnchangedValuesKeepTheirTimestamp() = runBlocking {
        createCanonicalFixture()
        val settings = ReiAnixSqliteSettingsRepository(context)
        settings.setPreference("player.auto_hide_seconds", "5", 1_700_000_001.0)

        settings.setPreference("player.auto_hide_seconds", "05", 1_700_000_002.0)
        assertEquals("5", settings.getPreference("player.auto_hide_seconds")!!.value)
        assertEquals(
            1_700_000_001.0,
            settings.getPreference("player.auto_hide_seconds")!!.updatedAt,
            0.0,
        )

        val written = settings.setPreferencesAtomically(
            mapOf("appearance.theme" to "light", "player.resume" to "false"),
            1_700_000_003.0,
        )
        assertEquals("light", written["appearance.theme"]!!.value)
        assertEquals("false", written["player.resume"]!!.value)
        val reopened = ReiAnixSqliteSettingsRepository(context)
        assertEquals("light", reopened.getPreference("appearance.theme")!!.value)
        assertEquals("false", reopened.getPreference("player.resume")!!.value)
    }

    @Test
    fun invalidBatchDoesNotWriteAnyPreference() = runBlocking {
        createCanonicalFixture()
        val settings = ReiAnixSqliteSettingsRepository(context)
        try {
            settings.setPreferencesAtomically(
                mapOf("appearance.theme" to "light", "player.auto_hide_seconds" to "7"),
                1_700_000_004.0,
            )
            fail("Invalid preference batch must be rejected.")
        } catch (expected: IllegalArgumentException) {
            // All values are validated before the SQLite transaction starts.
        }
        assertNull(settings.getPreference("appearance.theme"))
        assertNull(settings.getPreference("player.auto_hide_seconds"))
    }

    @Test
    fun sqliteFailureRollsBackEveryPreferenceInTheBatch() = runBlocking {
        createCanonicalFixture()
        val database = ReiAnixSqliteDatabase(context)
        database.transaction { connection ->
            connection.execSQL(
                """
                CREATE TRIGGER fail_player_resume_insert
                BEFORE INSERT ON preferences
                WHEN NEW.key = 'player.resume'
                BEGIN
                    SELECT RAISE(ABORT, 'forced settings test failure');
                END
                """.trimIndent(),
            )
        }

        // Reuse the SQLiteOpenHelper connection that owns the TEMP trigger.
        val settings = ReiAnixSqliteSettingsRepository(database)
        try {
            settings.setPreferencesAtomically(
                mapOf("appearance.theme" to "light", "player.resume" to "false"),
                1_700_000_005.0,
            )
            fail("Injected SQLite failure must abort the batch.")
        } catch (expected: android.database.sqlite.SQLiteException) {
            // The transaction must roll back the earlier insert as well.
        }
        assertNull(settings.getPreference("appearance.theme"))
        assertNull(settings.getPreference("player.resume"))
    }

    @Test
    fun metadataUpdatesRespectManualOwnershipAndPreserveUserOwnedFields() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)

        val updated = repository.updateAnimeMetadata(
            ReiAnixAnimeMetadataPatch(
                animeId = 1L,
                title = "Remote Title",
                coverUrl = "https://example.invalid/new-cover.jpg",
                english = "New English Title",
                genresJson = "[]",
            ),
        )

        assertEquals("Original Title", updated.title)
        assertEquals("https://example.invalid/old-cover.jpg", updated.coverUrl)
        assertEquals("New English Title", updated.english)
        // Empty JSON is treated as "not supplied", not as a destructive clear.
        assertEquals(null, updated.genresJson)
        assertEquals(true, updated.favorite)
        assertEquals("[\"local-tag\"]", updated.userTagsJson)
        assertEquals(true, updated.isPinned)
        assertEquals("keep this note", updated.personalNote)
        assertEquals("catalog-key", updated.lookupTitle)
        assertEquals("anilist", updated.metadataSource)
    }

    @Test
    fun aniListAssociationPersistsOriginalAndLocalizedSynopsisSeparately() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)
        val updated = repository.updateAniListMetadataAndAssociation(
            patch = ReiAnixAnimeMetadataPatch(
                animeId = 1L,
                description = "A sinopse em português.",
                descriptionOriginal = "The original synopsis.",
            ),
            anilistId = 42L,
            manual = true,
            score = 1.0,
            margin = 1.0,
        )

        assertEquals("A sinopse em português.", updated.description)
        assertEquals("The original synopsis.", updated.descriptionOriginal)
        assertEquals(42L, updated.anilistId)
    }

    @Test
    fun genericMetadataPatchPersistsOriginalSynopsisWithoutClearingLocalFields() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)
        val before = repository.getAnime(1L)!!
        val updated = repository.updateAnimeMetadata(
            ReiAnixAnimeMetadataPatch(
                animeId = 1L,
                descriptionOriginal = "The original synopsis.",
            ),
        )

        assertEquals("The original synopsis.", updated.descriptionOriginal)
        assertEquals(before.favorite, updated.favorite)
        assertEquals(before.lookupTitle, updated.lookupTitle)
    }

    @Test
    fun automaticAniListOutcomeIsPersistedWithoutOverwritingManualAssociation() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)

        val attempted = repository.recordAniListAutoMatchOutcome(1L, "not_found")
        assertEquals("not_found", attempted.anilistMatchStatus)
        assertNull(attempted.anilistId)

        repository.updateAniListMetadataAndAssociation(
            patch = ReiAnixAnimeMetadataPatch(
                animeId = 1L,
                title = "Manually selected title",
            ),
            anilistId = 42L,
            manual = true,
            score = 1.0,
            margin = 1.0,
        )
        val afterManualSelection = repository.recordAniListAutoMatchOutcome(1L, "ambiguous")
        assertEquals(42L, afterManualSelection.anilistId)
        assertEquals("manual", afterManualSelection.anilistMatchStatus)
        // The fixture explicitly protects the local title in metadata_manual_fields.
        // Manually associating an AniList ID must not overwrite that protected title.
        assertEquals("Original Title", afterManualSelection.title)
    }

    @Test
    fun manualAniListAssociationPreservesProtectedAndManualMetadataBookkeeping() = runBlocking {
        createCanonicalFixture()
        val database = ReiAnixSqliteDatabase(context)
        database.transaction { connection ->
            connection.execSQL(
                "UPDATE anime SET metadata_source = 'manual', metadata_status = 'manual', metadata_confidence = 'high', metadata_updated_at = 1234 WHERE id = 1",
            )
        }

        val repository = ReiAnixSqliteLibraryRepository(context)
        val updated = repository.updateAniListMetadataAndAssociation(
            patch = ReiAnixAnimeMetadataPatch(
                animeId = 1L,
                title = "Remote Title",
                coverUrl = "https://example.invalid/new-cover.jpg",
                english = "New English Title",
                metadataFetchedAt = 2000.0,
            ),
            anilistId = 42L,
            manual = true,
            score = 1.0,
            margin = 1.0,
        )

        assertEquals(42L, updated.anilistId)
        assertEquals(true, updated.anilistMatchManual)
        assertEquals("manual", updated.anilistMatchStatus)
        assertEquals(1.0, updated.anilistMatchScore!!, 0.0)
        assertEquals(1.0, updated.anilistMatchMargin!!, 0.0)
        assertEquals("Original Title", updated.title)
        assertEquals("https://example.invalid/old-cover.jpg", updated.coverUrl)
        assertEquals("New English Title", updated.english)
        assertEquals("manual", updated.metadataSource)
        assertEquals("manual", updated.metadataStatus)
        assertEquals("high", updated.metadataConfidence)
        assertEquals(1234.0, updated.metadataUpdatedAt!!, 0.0)
    }

    @Test
    fun automaticAniListAssociationDoesNotReplaceAnExistingDifferentAssociation() = runBlocking {
        createCanonicalFixture()
        val database = ReiAnixSqliteDatabase(context)
        database.transaction { connection ->
            connection.execSQL(
                "UPDATE anime SET anilist_id = 99, anilist_match_manual = 0, anilist_match_status = 'matched' WHERE id = 1",
            )
        }

        val repository = ReiAnixSqliteLibraryRepository(context)
        val updated = repository.updateAniListMetadataAndAssociation(
            patch = ReiAnixAnimeMetadataPatch(animeId = 1L, title = "Must Not Replace"),
            anilistId = 42L,
            manual = false,
            score = 0.96,
            margin = 0.20,
        )

        assertEquals(99L, updated.anilistId)
        assertEquals("Original Title", updated.title)
    }

    @Test
    fun traceMoeCanReplaceAnIncorrectAutomaticAssociationAndRefreshItsCover() = runBlocking {
        createCanonicalFixture()
        val database = ReiAnixSqliteDatabase(context)
        database.transaction { connection ->
            connection.execSQL(
                "UPDATE anime SET anilist_id = 99, anilist_match_manual = 0, anilist_match_status = 'matched', " +
                    "metadata_manual_fields = '[\"title\"]' WHERE id = 1",
            )
        }

        val repository = ReiAnixSqliteLibraryRepository(context)
        val updated = repository.updateAniListMetadataAndAssociation(
            patch = ReiAnixAnimeMetadataPatch(
                animeId = 1L,
                coverUrl = "https://example.invalid/trace-moe-correct-cover.jpg",
            ),
            anilistId = 42L,
            manual = false,
            score = 0.88,
            margin = 0.01,
            traceMoeConfirmed = true,
        )

        assertEquals(42L, updated.anilistId)
        assertEquals("https://example.invalid/trace-moe-correct-cover.jpg", updated.coverUrl)
        assertEquals(false, updated.anilistMatchManual)
        assertEquals("matched", updated.anilistMatchStatus)
    }

    @Test
    fun explicitRepairIgnoresMusicAndWrongAliasEvenWhenAlreadyAssociated() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)
        val local = requireNotNull(repository.getAnime(1L)).copy(
            lookupTitle = "Example Anime Season 2", title = "Unrelated Music",
            aliasesJson = "[\"Unrelated Music\"]", anilistId = 99L,
            anilistMatchManual = false, mediaKind = "series",
        )
        fun candidate(id: Int, title: String, format: String) =
            com.reianix.reianix_local.data.anilist.AniListAnime(
                id = id, titleRomaji = title, titleEnglish = null, titleNative = null,
                synonyms = emptyList(), description = null, format = format, episodes = 12,
                status = null, averageScore = null, durationMinutes = null, season = null,
                seasonYear = null, genres = emptyList(), coverLargeUrl = "https://example.invalid/cover.jpg",
                coverExtraLargeUrl = null, bannerUrl = null, studios = emptyList(),
            )
        val ranked = com.reianix.reianix_local.data.anilist.rankExplicitAniListRepair(
            local, local.lookupTitle, listOf(
                candidate(99, local.lookupTitle, "MUSIC"),
                candidate(98, "Unrelated Music", "TV"),
                candidate(42, local.lookupTitle, "TV"),
                candidate(43, "Example Anime Season 1", "TV"),
            ),
        )
        assertEquals(42, ranked.first().anime.id)
        assertTrue(ranked.none { it.anime.id == 99 })
        // An unrelated stored alias is evaluated, but cannot outrank a correct
        // literal original title.
        assertTrue(ranked.first().score - (ranked.getOrNull(1)?.score ?: 0.0) >= 0.025)
    }

    @Test
    fun explicitRepairAcceptsAlternativeTitleWithoutStrongFolderNameMatch() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)
        val local = requireNotNull(repository.getAnime(1L)).copy(
            lookupTitle = "Minha pasta 42", title = "Another Name",
            romaji = "Kimi no Anime", english = "Another Name", nativeTitle = "君のアニメ",
            aliasesJson = "[\"Official Alternative\"]", anilistId = null, mediaKind = "series",
        )
        val terms = com.reianix.reianix_local.data.anilist.explicitAniListRepairSearchTerms(
            com.reianix.reianix_local.data.anilist.explicitAniListRepairTitles(local),
        )
        assertTrue(terms.contains("Kimi no Anime"))
        assertTrue(terms.contains("Official Alternative"))
        val candidate = com.reianix.reianix_local.data.anilist.AniListAnime(
            id = 42, titleRomaji = "Kimi no Anime", titleEnglish = null, titleNative = null,
            synonyms = listOf("Official Alternative"), description = null, format = "TV",
            episodes = 12, status = null, averageScore = null, durationMinutes = null,
            season = null, seasonYear = null, genres = emptyList(),
            coverLargeUrl = "https://example.invalid/cover.jpg", coverExtraLargeUrl = null,
            bannerUrl = null, studios = emptyList(),
        )
        val ranked = com.reianix.reianix_local.data.anilist.rankExplicitAniListRepair(
            local, local.lookupTitle, listOf(candidate, candidate.copy(id = 99, format = "MUSIC")),
        )
        assertEquals(42, ranked.single().anime.id)
        assertTrue(ranked.single().score >= 0.72)
        // A local file classified as a movie must still be allowed to match TV.
        val wrongFormat = local.copy(mediaKind = "movie", format = "MUSIC")
        val evidence = com.reianix.reianix_local.data.anilist.ExplicitAniListLocalEvidence(
            titles = listOf("Kimi no Anime"), episodeCount = 5, durationMinutes = 24.0,
        )
        val repaired = com.reianix.reianix_local.data.anilist.rankExplicitAniListRepair(
            wrongFormat, wrongFormat.lookupTitle,
            listOf(candidate.copy(durationMinutes = 24), candidate.copy(id = 99, format = "MUSIC")),
            evidence,
        )
        assertEquals(42, repaired.single().anime.id)
        assertTrue(repaired.single().score >= 0.50)
        val sourceEvidence = com.reianix.reianix_local.data.anilist.explicitAniListLocalEvidence(repository.listEpisodes(1L))
        assertEquals(1, sourceEvidence.episodeCount)
        assertEquals(20.0, requireNotNull(sourceEvidence.durationMinutes), 0.01)
    }

    @Test
    fun explicitRepairRecoversOriginalFileIdentityAndRejectsGenericFolder() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)
        val local = requireNotNull(repository.getAnime(1L)).copy(
            lookupTitle = "catalog-key",
            title = "Anime Document: München e no Michi",
            romaji = "Anime Document: München e no Michi",
            aliasesJson = "[\"Anime Document\"]", anilistId = 99L, format = "TV",
        )
        val actual = repository.listEpisodes(1L).single().copy(
            fileName = "Saigo ni Hitotsu dake Onegai shitemo Yoroshii deshou ka - Episódio 01.mp4",
            path = "/storage/emulated/0/Anime/episode.mp4",
            duration = 1420.0,
        )
        val evidence = com.reianix.reianix_local.data.anilist.explicitAniListLocalEvidence(listOf(actual))
        assertTrue(evidence.titles.none { it.equals("Anime", true) })
        val terms = com.reianix.reianix_local.data.anilist.explicitAniListRepairTitles(local, evidence)
        assertTrue(terms.none { it.contains("München") })
        fun candidate(id: Int, title: String, format: String = "TV") =
            com.reianix.reianix_local.data.anilist.AniListAnime(
                id = id, titleRomaji = title, titleEnglish = null, titleNative = null,
                synonyms = emptyList(), description = null, format = format, episodes = 12,
                status = null, averageScore = null, durationMinutes = 24, season = null,
                seasonYear = null, genres = emptyList(), coverLargeUrl = "https://example.invalid/cover.jpg",
                coverExtraLargeUrl = null, bannerUrl = null, studios = emptyList(),
            )
        val correct = candidate(42, "Saigo ni Hitotsu dake Onegai shitemo Yoroshii deshou ka")
        val ranked = com.reianix.reianix_local.data.anilist.rankExplicitAniListRepair(
            local, local.lookupTitle, listOf(candidate(99, local.title), correct, correct.copy(id = 98, format = "MUSIC")),
            evidence,
        )
        assertEquals(42, ranked.first().anime.id)
        assertTrue(ranked.none { it.anime.id == 99 || it.anime.id == 98 })
    }

    @Test
    fun explicitRepairMatchesRomanizationSpacingAndDecodedSafFolders() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)
        val original = requireNotNull(repository.getAnime(1L))
        val ep = repository.listEpisodes(1L).first()
        val pairs = listOf(
            "Saigo ni Hitotsu dake Onegai shitemo Yoroshii deshou ka" to
                "Saigo ni Hitotsu dake Onegai shite mo Yoroshii deshou ka",
            "Futsutsuka na Akujo dewa Gozaimasu ga Suuguu Chouso Torikae Den" to
                "Futsutsuka na Akujo de wa Gozaimasu ga: Suuguu Chouso Torikae Den",
            "Re:Zero kara Hajimeru Isekai Seikatsu" to "Re：Zero kara Hajimeru Isekai Seikatsu",
            "Jūjutsu Kaisen" to "Jujutsu Kaisen",
        )
        fun candidate(id: Int, name: String, format: String = "TV") =
            com.reianix.reianix_local.data.anilist.AniListAnime(
                id = id, titleRomaji = name, titleEnglish = null, titleNative = null,
                synonyms = emptyList(), description = null, format = format, episodes = 12,
                status = null, averageScore = null, durationMinutes = 24, season = null,
                seasonYear = null, genres = emptyList(), coverLargeUrl = "https://example.invalid/cover.jpg",
                coverExtraLargeUrl = null, bannerUrl = null, studios = emptyList(),
            )
        for ((localName, official) in pairs) {
            val oldName = "Anime Document: München e no Michi"
            val local = original.copy(lookupTitle = oldName, title = oldName, romaji = oldName,
                anilistId = 99L, anilistMatchManual = false, mediaKind = "series", format = "TV")
            val doc = android.net.Uri.encode("primary:Anime/$localName/Episódio 01.mp4")
            val evidence = com.reianix.reianix_local.data.anilist.explicitAniListLocalEvidence(listOf(
                ep.copy(fileName = "Episódio 01.mp4", path = "content://com.android.externalstorage.documents/document/$doc",
                    relativePath = "Anime/$localName/", sourceFolder = "Anime", duration = 1420.0),
            ))
            assertTrue(evidence.titles.contains(localName))
            val titles = com.reianix.reianix_local.data.anilist.explicitAniListRepairTitles(local, evidence)
            assertTrue(titles.none { it.contains("München") })
            val queries = com.reianix.reianix_local.data.anilist.explicitAniListRepairSearchTerms(titles)
            assertTrue(queries.size <= 8)
            assertTrue(queries.none { it.equals("Anime", true) })
            assertEquals(
                com.reianix.reianix_local.data.anilist.explicitAniListCompactTitle(localName),
                com.reianix.reianix_local.data.anilist.explicitAniListCompactTitle(official),
            )
            val correct = candidate(42, official)
            val ranked = com.reianix.reianix_local.data.anilist.rankExplicitAniListRepair(
                local, local.lookupTitle, listOf(candidate(99, oldName), correct, correct.copy(id = 98, format = "MUSIC")), evidence,
            )
            assertEquals(42, ranked.first().anime.id)
            assertTrue(ranked.first().score >= 0.60)
            assertTrue(ranked.none { it.anime.id == 99 || it.anime.id == 98 })
        }
        val fragments = com.reianix.reianix_local.data.anilist.explicitAniListRepairSearchTerms(listOf(pairs.first().first))
        assertTrue(fragments.any { it.contains("shite mo", true) })
        assertTrue(fragments.any { it.equals("saigo ni hitotsu dake", true) })

        // Generic edition constraints: these cases represent the reported regression,
        // not special cases hardcoded in the implementation.
        val anime = original.copy(
            lookupTitle = "Kusuriya no Hitorigoto 3", title = "The Apothecary Diaries",
            romaji = "Kusuriya no Hitorigoto", english = "The Apothecary Diaries",
            nativeTitle = null, anilistId = 99L, anilistMatchManual = false,
            metadataSource = "anilist", metadataStatus = "available", format = "TV",
        )
        val first = candidate(99, "Kusuriya no Hitorigoto").copy(repairRelations = emptyList())
        val second = candidate(101, "Kusuriya no Hitorigoto II")
        val third = candidate(102, "Kusuriya no Hitorigoto 3rd Season")
        val movie = candidate(103, "Kusuriya no Hitorigoto 3", "MOVIE")
        val otherPart = candidate(104, "Kusuriya no Hitorigoto Season 3 Part 2")
        val repaired = com.reianix.reianix_local.data.anilist.rankExplicitAniListRepair(
            anime, anime.lookupTitle, listOf(first, second, third, movie, otherPart),
        )
        assertEquals(listOf(102), repaired.map { it.anime.id })
        assertTrue(repaired.first().score >= 0.60)
        assertTrue(com.reianix.reianix_local.data.anilist.rankExplicitAniListRepair(
            anime, anime.lookupTitle, listOf(first, second, movie, otherPart),
        ).isEmpty())
        val localRow = repository.loadLibraryCatalogRows(setOf(1L)).single()
        assertTrue(com.reianix.reianix_local.data.anilist.needsLegacySeasonRepair(localRow.copy(
            anime = anime, episodes = listOf(ep.copy(fileName = "Kusuriya no Hitorigoto S03E01.mp4",
                path = "/Anime/Kusuriya no Hitorigoto 3/Kusuriya no Hitorigoto S03E01.mp4",
                relativePath = "Kusuriya no Hitorigoto 3", sourceFolder = "Anime")),
        )))
        val title2 = "Seihantai na Kimi to Boku"
        val sequel = candidate(202, "$title2 2nd Season")
        val polar = anime.copy(lookupTitle = "$title2 2", title = "You and I Are Polar Opposites",
            romaji = title2, english = "You and I Are Polar Opposites")
        assertEquals(listOf(202), com.reianix.reianix_local.data.anilist.rankExplicitAniListRepair(
            polar, polar.lookupTitle, listOf(candidate(201, title2), sequel),
        ).map { it.anime.id })

        val marked = com.reianix.reianix_local.data.anilist.repairEdition("Example Season 3 Part 2")
        assertEquals(3, marked.season)
        assertEquals(2, marked.part)
        assertFalse(marked.conflict)
        val ordinals = com.reianix.reianix_local.data.anilist.repairEdition("Example 3rd Season 2nd Part")
        assertEquals(3, ordinals.season)
        assertEquals(2, ordinals.part)
        assertFalse(ordinals.conflict)
        assertEquals(2, com.reianix.reianix_local.data.anilist.repairEdition("Example S02E01", false).season)
        assertEquals(null, com.reianix.reianix_local.data.anilist.repairEdition("Kaiju No. 8").season)
        assertEquals(null, com.reianix.reianix_local.data.anilist.repairEdition("Episode 12", false).season)
        val inferred = candidate(105, "Kusuriya no Hitorigoto: New Chapter").copy(
            repairRelations = listOf(com.reianix.reianix_local.data.anilist.AniListRepairRelation(
                101, "PREQUEL", "TV", listOf("Kusuriya no Hitorigoto II"),
            )),
        )
        val edition = com.reianix.reianix_local.data.anilist.RepairEdition(season = 3)
        assertTrue(com.reianix.reianix_local.data.anilist.repairEditionCompatible(edition, inferred, listOf(second, inferred)))
        assertFalse(com.reianix.reianix_local.data.anilist.repairEditionCompatible(edition, inferred.copy(repairRelations = null), listOf(inferred)))
        assertFalse(com.reianix.reianix_local.data.anilist.repairEditionCompatible(edition,
            inferred.copy(repairRelations = inferred.repairRelations?.map { it.copy(format = "MOVIE") }), listOf(inferred)))
    }

    @Test
    fun explicitRepairCommitsPreparedArtworkTogetherWithMetadata() = runBlocking {
        createCanonicalFixture()
        val database = ReiAnixSqliteDatabase(context)
        database.transaction { db ->
            db.execSQL("UPDATE anime SET anilist_id=99, anilist_match_manual=0, metadata_manual_fields='[]', description='Wrong synopsis', banner_url='https://example.invalid/old-banner.jpg' WHERE id=1")
        }
        val repository = ReiAnixSqliteLibraryRepository(context)
        val file = File.createTempFile("repair-cover", ".jpg", context.cacheDir)
        try {
            file.writeBytes(byteArrayOf(1, 2, 3))
            val url = "https://example.invalid/new-cover.jpg"
            val image = com.reianix.reianix_local.data.artwork.ReiAnixPreparedRepairImage(
                "poster", url, file.absolutePath, "repair-test-poster", file.length(), 1, 1, "digest", "image/jpeg",
            )
            val prepared = com.reianix.reianix_local.data.artwork.ReiAnixPreparedRepairArtwork(image, null)
            val patch = ReiAnixAnimeMetadataPatch(animeId = 1L, title = "Correct Anime", coverUrl = url)
            val updated = repository.updateAniListMetadataAndAssociation(
                patch, 42L, false, 0.90, 0.0, explicitRepair = true,
                expectedAssociationId = 99L, preparedArtwork = prepared,
            )
            assertEquals("Correct Anime", updated.title)
            assertEquals(42L, updated.anilistId)
            assertEquals(file.absolutePath, updated.coverCache)
            assertEquals(null, updated.bannerUrl)
            assertEquals(null, updated.description)
            val poster = repository.artworkForAnime(1L).single { it.artworkType == "poster" }
            assertEquals(url, poster.externalUrl)
            assertEquals(file.absolutePath, poster.localPath)
            assertEquals("ready", poster.status)

            // Ready Kitsu covers are stored as cache rows. Detect them by URL,
            // even when metadata is already labelled AniList.
            val kitsuUrl = "https://media.kitsu.app/anime/poster_images/123/large.jpg"
            assertTrue(com.reianix.reianix_local.data.anilist.isKitsuArtworkUrl(kitsuUrl))
            assertTrue(com.reianix.reianix_local.data.anilist.isKitsuArtworkUrl("https://media.kitsu.io/anime/poster_images/123/large.jpg"))
            assertFalse(com.reianix.reianix_local.data.anilist.isKitsuArtworkUrl("https://kitsu.app.example.invalid/poster.jpg"))
            database.transaction { db ->
                db.execSQL("UPDATE anime SET metadata_source='anilist', description='Existing synopsis', banner_url='https://media.kitsu.app/banner.jpg', cover_url=? WHERE id=1", arrayOf(kitsuUrl))
                db.execSQL("UPDATE artwork SET source='cache', external_url=?, source_ref=? WHERE entity_id='1' AND artwork_type='poster'", arrayOf(kitsuUrl, kitsuUrl))
            }
            val kitsuRow = repository.loadLibraryCatalogRows(setOf(1L)).single()
            assertTrue(com.reianix.reianix_local.data.anilist.isKitsuUpgradeTarget(kitsuRow))
            val lowScore = repository.updateAniListMetadataAndAssociation(
                patch, 43L, false, 0.59, 0.0, explicitRepair = true,
                expectedAssociationId = 42L, preparedArtwork = prepared, automaticKitsuUpgrade = true,
            )
            assertEquals(42L, lowScore.anilistId)
            val auto = repository.updateAniListMetadataAndAssociation(
                patch, 43L, false, 0.60, 0.0, explicitRepair = true,
                expectedAssociationId = 42L, preparedArtwork = prepared, automaticKitsuUpgrade = true,
            )
            assertEquals(43L, auto.anilistId)
            assertEquals("Existing synopsis", auto.description)
            assertEquals("https://media.kitsu.app/banner.jpg", auto.bannerUrl)
            assertEquals(file.absolutePath, auto.coverCache)
            assertEquals(url, repository.artworkForAnime(1L).single { it.artworkType == "poster" }.externalUrl)
            database.transaction { db ->
                db.execSQL("UPDATE anime SET anilist_match_manual=1, metadata_source='kitsu' WHERE id=1")
            }
            assertFalse(com.reianix.reianix_local.data.anilist.isKitsuUpgradeTarget(repository.loadLibraryCatalogRows(setOf(1L)).single()))
            val protected = repository.updateAniListMetadataAndAssociation(
                patch, 44L, false, 0.99, 0.0, explicitRepair = true,
                expectedAssociationId = 43L, preparedArtwork = prepared, automaticKitsuUpgrade = true,
            )
            assertEquals(43L, protected.anilistId)
        } finally {
            file.delete()
        }
    }

    @Test
    fun explicitRepairReplacesWrongAutomaticAssociationButRejectsStaleOrManualAssociation() = runBlocking {
        createCanonicalFixture()
        val database = ReiAnixSqliteDatabase(context)
        database.transaction { connection ->
            // The shared fixture owns both title and cover_url manually. Here the
            // cover is deliberately automatic, while the title remains protected.
            connection.execSQL(
                "UPDATE anime SET anilist_id = 99, anilist_match_manual = 0, anilist_match_status = 'matched', " +
                    "metadata_manual_fields = '[\"title\"]' WHERE id = 1",
            )
        }
        val repository = ReiAnixSqliteLibraryRepository(context)
        val patch = ReiAnixAnimeMetadataPatch(animeId = 1L, coverUrl = "https://example.invalid/official.jpg")
        val stale = repository.updateAniListMetadataAndAssociation(patch, 42L, false, 0.99, 0.5,
            explicitRepair = true, expectedAssociationId = 98L)
        assertEquals(99L, stale.anilistId)
        assertEquals("https://example.invalid/old-cover.jpg", stale.coverUrl)
        val belowThreshold = repository.updateAniListMetadataAndAssociation(patch, 42L, false, 0.59, 0.0,
            explicitRepair = true, expectedAssociationId = 99L)
        assertEquals(99L, belowThreshold.anilistId)
        assertEquals("https://example.invalid/old-cover.jpg", belowThreshold.coverUrl)
        val corrected = repository.updateAniListMetadataAndAssociation(patch, 42L, false, 0.60, 0.0,
            explicitRepair = true, expectedAssociationId = 99L)
        assertEquals(42L, corrected.anilistId)
        assertEquals("https://example.invalid/official.jpg", corrected.coverUrl)
        assertEquals("Original Title", corrected.title)
        database.transaction { connection ->
            connection.execSQL("UPDATE anime SET anilist_match_manual = 1, anilist_match_status = 'manual' WHERE id = 1")
        }
        val protected = repository.updateAniListMetadataAndAssociation(
            patch.copy(coverUrl = "https://example.invalid/wrong.jpg"), 77L, false, 0.99, 0.5,
            explicitRepair = true, expectedAssociationId = 42L)
        assertEquals(42L, protected.anilistId)
        assertEquals("https://example.invalid/official.jpg", protected.coverUrl)
        // Explicit repair can replace a proven MUSIC association without
        // granting permission to alter manually owned fields.
        database.transaction { connection ->
            connection.execSQL("UPDATE anime SET format='MUSIC', metadata_source='manual', metadata_status='manual' WHERE id=1")
        }
        val musicCorrected = repository.updateAniListMetadataAndAssociation(
            patch.copy(format = "TV", coverUrl = "https://example.invalid/correct-series.jpg"),
            77L, false, 0.97, 0.0, explicitRepair = true, expectedAssociationId = 42L,
            correctManualMusic = true,
        )
        assertEquals(77L, musicCorrected.anilistId)
        assertEquals("TV", musicCorrected.format)
        assertEquals("https://example.invalid/correct-series.jpg", musicCorrected.coverUrl)
        assertEquals("Original Title", musicCorrected.title)
    }

    @Test
    fun traceMoeCannotReplaceManualAssociationOrManualMetadata() = runBlocking {
        createCanonicalFixture()
        val database = ReiAnixSqliteDatabase(context)
        database.transaction { connection ->
            connection.execSQL(
                "UPDATE anime SET anilist_id = 99, anilist_match_manual = 1, anilist_match_status = 'manual' WHERE id = 1",
            )
        }

        val repository = ReiAnixSqliteLibraryRepository(context)
        val afterManualAssociation = repository.updateAniListMetadataAndAssociation(
            patch = ReiAnixAnimeMetadataPatch(
                animeId = 1L,
                coverUrl = "https://example.invalid/should-not-replace.jpg",
            ),
            anilistId = 42L,
            manual = false,
            score = 0.99,
            margin = 0.50,
            traceMoeConfirmed = true,
        )
        assertEquals(99L, afterManualAssociation.anilistId)
        assertEquals("https://example.invalid/old-cover.jpg", afterManualAssociation.coverUrl)

        database.transaction { connection ->
            connection.execSQL(
                "UPDATE anime SET anilist_id = 99, anilist_match_manual = 0, anilist_match_status = 'matched', " +
                    "metadata_source = 'manual', metadata_status = 'manual' WHERE id = 1",
            )
        }
        val afterManualMetadata = repository.updateAniListMetadataAndAssociation(
            patch = ReiAnixAnimeMetadataPatch(
                animeId = 1L,
                coverUrl = "https://example.invalid/also-must-not-replace.jpg",
            ),
            anilistId = 42L,
            manual = false,
            score = 0.99,
            margin = 0.50,
            traceMoeConfirmed = true,
        )
        assertEquals(99L, afterManualMetadata.anilistId)
        assertEquals("https://example.invalid/old-cover.jpg", afterManualMetadata.coverUrl)
    }

    @Test
    fun corruptDatabaseDoesNotGetReplacedWithAnEmptyCatalog() = runBlocking {
        databaseFile.parentFile?.mkdirs()
        databaseFile.writeText("not a sqlite database", Charsets.UTF_8)
        try {
            ReiAnixSqliteLibraryRepository(context).inspectSchema()
            fail("A corrupt existing database must fail rather than be replaced.")
        } catch (expected: Exception) {
            // SQLite may detect corruption while opening the file or on the
            // first catalog query; both the explicit wrapper and SQLite's
            // native exception are valid, provided the file remains untouched.
            assertTrue(
                "Expected SQLite corruption/open failure, got ${expected::class.java.name}",
                expected is ReiAnixSqliteOpenException || expected is SQLiteException,
            )
        }
        assertEquals("not a sqlite database", databaseFile.readText(Charsets.UTF_8))
    }

    @Test
    fun futureSchemaVersionIsNotAssumedCompatible() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(
            databaseFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE,
        ).use { db ->
            db.execSQL("UPDATE schema_migrations SET version = 30 WHERE version = 29")
        }

        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertEquals(30, schema.schemaVersion)
        assertFalse(schema.supportsCurrentContract)
    }

    @Test
    fun missingCanonicalTableIsReportedAsIncompatible() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(
            databaseFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE,
        ).use { db -> db.execSQL("DROP TABLE scan_runs") }

        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertTrue(schema.missingRequiredTables.contains("scan_runs"))
        assertTrue(schema.missingRequiredIndexes.contains("idx_scan_runs_scan_id"))
        assertFalse(schema.supportsCurrentContract)
    }

    @Test
    fun blankRemoteTitleDoesNotEraseAnExistingCatalogTitle() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(
            databaseFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE,
        ).use { db ->
            db.execSQL("UPDATE anime SET metadata_manual_fields = '[]' WHERE id = 1")
        }

        val updated = ReiAnixSqliteLibraryRepository(context).updateAnimeMetadata(
            ReiAnixAnimeMetadataPatch(animeId = 1L, title = "   "),
        )
        assertEquals("Original Title", updated.title)
        assertEquals(1000.0, updated.addedAt, 0.0)
    }

    @Test
    fun emptyDatabaseFileIsRejectedWithoutReplacement() = runBlocking {
        databaseFile.parentFile?.mkdirs()
        databaseFile.writeBytes(byteArrayOf())
        try {
            ReiAnixSqliteLibraryRepository(context).inspectSchema()
            fail("An empty existing file must not be treated as an empty library.")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("existing canonical SQLite database"))
        }
        assertTrue(databaseFile.exists())
        assertEquals(0L, databaseFile.length())
    }

    @Test
    fun schemaMigrationVersionAndSqliteUserVersionMustAgreeWithCanonicalSemantics() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("PRAGMA user_version = 29")
        }
        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertEquals(29, schema.schemaVersion)
        assertEquals(29, schema.sqliteUserVersion)
        assertFalse(schema.supportsCurrentContract)
        assertTrue(schema.incompatibilities.any { it.contains("PRAGMA user_version expected 0") })
    }

    @Test
    fun declaredColumnTypeMismatchIsRejected() = runBlocking {
        createCanonicalFixture { schema ->
            replaceCreateTableStatement(schema, "episodes") { sql ->
                sql.replace("number REAL", "number TEXT")
            }
        }
        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertFalse(schema.supportsCurrentContract)
        assertTrue(schema.incompatibilities.any { it.contains("episodes.number declared type") })
    }

    @Test
    fun missingRequiredColumnIsRejected() = runBlocking {
        createCanonicalFixture { schema ->
            replaceCreateTableStatement(schema, "episodes") { sql ->
                sql.replace("relative_path TEXT, ", "")
            }
        }
        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertTrue(schema.missingRequiredColumns["episodes"].orEmpty().contains("relative_path"))
        assertFalse(schema.supportsCurrentContract)
    }

    @Test
    fun nullabilityMismatchIsRejected() = runBlocking {
        createCanonicalFixture { schema ->
            replaceCreateTableStatement(schema, "artwork") { sql ->
                sql.replace("discovered_at REAL NOT NULL", "discovered_at REAL")
            }
        }
        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertFalse(schema.supportsCurrentContract)
        assertTrue(schema.incompatibilities.any { it.contains("artwork.discovered_at NOT NULL expected true") })
    }

    @Test
    fun defaultValueMismatchIsRejected() = runBlocking {
        createCanonicalFixture { schema ->
            replaceCreateTableStatement(schema, "folders") { sql ->
                sql.replace("DEFAULT 'path'", "DEFAULT 'other'")
            }
        }
        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertFalse(schema.supportsCurrentContract)
        assertTrue(schema.incompatibilities.any { it.contains("folders.kind default expected") })
    }

    @Test
    fun compositePrimaryKeyOrderMismatchIsRejected() = runBlocking {
        createCanonicalFixture { schema ->
            replaceCreateTableStatement(schema, "anime_genres") { sql ->
                sql.replace(
                    "PRIMARY KEY(anime_id, genre_id, source)",
                    "PRIMARY KEY(anime_id, source, genre_id)",
                )
            }
        }
        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertFalse(schema.supportsCurrentContract)
        assertTrue(schema.incompatibilities.any { it.contains("anime_genres.genre_id primary-key position expected 2") })
        assertTrue(schema.incompatibilities.any { it.contains("anime_genres.source primary-key position expected 3") })
    }

    @Test
    fun missingUniqueConstraintIsRejectedEvenWhenColumnsStillExist() = runBlocking {
        createCanonicalFixture { schema ->
            replaceCreateTableStatement(schema, "anime") { sql ->
                sql.replace("lookup_title TEXT UNIQUE NOT NULL", "lookup_title TEXT NOT NULL")
            }
        }
        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertFalse(schema.supportsCurrentContract)
        assertTrue(schema.incompatibilities.any {
            it.contains("missing unique constraint on anime[lookup_title]")
        })
    }

    @Test
    fun foreignKeyOnDeleteContractIsValidated() = runBlocking {
        createCanonicalFixture { schema ->
            replaceCreateTableStatement(schema, "episodes") { sql ->
                sql.replace("REFERENCES anime(id) ON DELETE CASCADE", "REFERENCES anime(id)")
            }
        }
        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertFalse(schema.supportsCurrentContract)
        assertTrue(schema.incompatibilities.any { it.contains("episodes foreign keys differ") })
    }

    @Test
    fun missingRequiredIndexIsRejectedIndependentlyOfItsTable() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("DROP INDEX idx_artwork_entity")
        }
        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertTrue(schema.missingRequiredIndexes.contains("idx_artwork_entity"))
        assertTrue(schema.incompatibilities.any { it.contains("missing index: idx_artwork_entity") })
        assertFalse(schema.supportsCurrentContract)
    }

    @Test
    fun unexpectedExplicitIndexOnCanonicalTableIsRejected() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("CREATE INDEX injected_contract_index ON anime(title)")
        }

        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertFalse(schema.supportsCurrentContract)
        assertTrue(schema.incompatibilities.any {
            it.contains("unexpected indexes on canonical tables: injected_contract_index")
        })
    }

    @Test
    fun sameIndexNameWithDifferentUniquenessIsRejected() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("DROP INDEX idx_episode_observation_unique")
            db.execSQL(
                "CREATE INDEX idx_episode_observation_unique " +
                    "ON episode_observations(episode_id, source_kind, scope_kind, scope_ref, uri)",
            )
        }
        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertFalse(schema.supportsCurrentContract)
        assertTrue(schema.incompatibilities.any { it.contains("index idx_episode_observation_unique unique expected true") })
    }

    @Test
    fun sameIndexNameWithWrongCompoundColumnOrderIsRejected() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("DROP INDEX idx_episodes_anime_season_number_abs")
            db.execSQL(
                "CREATE INDEX idx_episodes_anime_season_number_abs " +
                    "ON episodes(season, anime_id, number, absolute_number, id)",
            )
        }
        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertFalse(schema.supportsCurrentContract)
        assertTrue(schema.incompatibilities.any { it.contains("index idx_episodes_anime_season_number_abs columns expected") })
    }

    @Test
    fun partialIndexPredicateIsValidatedNotOnlyItsName() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("DROP INDEX idx_episodes_media_identity")
            db.execSQL("CREATE UNIQUE INDEX idx_episodes_media_identity ON episodes(media_identity)")
        }
        val schema = ReiAnixSqliteLibraryRepository(context).inspectSchema()
        assertFalse(schema.supportsCurrentContract)
        assertTrue(schema.incompatibilities.any { it.contains("index idx_episodes_media_identity partial expected true") })
    }

    private fun replaceCreateTableStatement(
        schema: JSONObject,
        table: String,
        transform: (String) -> String,
    ) {
        val statements = schema.getJSONArray("statements")
        var replaced = false
        for (index in 0 until statements.length()) {
            val sql = statements.getString(index)
            if (sql.startsWith("CREATE TABLE $table ") || sql.startsWith("CREATE TABLE $table(")) {
                statements.put(index, transform(sql))
                replaced = true
                break
            }
        }
        assertTrue("Expected canonical CREATE TABLE statement for $table", replaced)
    }

    private fun loadCanonicalSchemaFixture(): JSONObject {
        val stream = javaClass.classLoader?.getResourceAsStream("native-sqlite-schema-v29.json")
            ?: throw IllegalStateException(
                "Canonical SQLite schema fixture is missing. Run " +
                    "scripts/generate_native_sqlite_test_fixture.py before JVM tests.",
            )
        return stream.bufferedReader(Charsets.UTF_8).use { reader -> JSONObject(reader.readText()) }
    }

    @Test
    fun indexingInsertsOnceAndReexecutionPreservesExistingEpisodeIdentity() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("UPDATE episodes SET source_folder = ? WHERE id = ?", arrayOf("/media/show", 7L))
        }
        val repository = ReiAnixSqliteLibraryRepository(context)
        val snapshot = NativeLibraryScanSnapshot(
            operationId = "index-insert-idempotent",
            source = "saf",
            scopeRoot = "/media/show",
            expectedLocations = setOf("/media/show"),
            processedLocations = setOf("/media/show"),
            status = "COMPLETED",
            complete = true,
            authorizationValid = true,
            items = listOf(
                NativeDiscoveredMedia(
                    location = "/media/show/episode-02.mkv",
                    fileName = "episode-02.mkv",
                    scopeLocation = "/media/show/episode-02.mkv",
                    animeTitle = "Original Title",
                    season = 1,
                    episodeNumber = 2.0,
                    identificationSource = "sxxexx",
                    identificationConfidence = "high",
                    sourceFolder = "/media/show",
                    mediaIdentity = "shared:primary:show/episode-02.mkv",
                ),
            ),
        )

        val first = repository.indexDiscoveredMedia(snapshot)
        assertEquals(1, first.inserted)
        val inserted = repository.listEpisodes(1L).single { it.path.endsWith("episode-02.mkv") }
        assertTrue(inserted.id > 7L)

        val second = repository.indexDiscoveredMedia(snapshot.copy(operationId = "index-retry"))
        assertEquals(0, second.inserted)
        assertEquals(1, second.unchanged)
        assertEquals(inserted.id, repository.listEpisodes(1L).single { it.path.endsWith("episode-02.mkv") }.id)
        assertEquals(11.0, repository.getEpisode(7L)!!.progress!!, 0.0)
    }

    @Test
    fun partialOrCancelledScanNeverMarksOldRowsMissing() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("UPDATE episodes SET source_folder = ? WHERE id = ?", arrayOf("/media/show", 7L))
        }
        val report = ReiAnixSqliteLibraryRepository(context).indexDiscoveredMedia(
            NativeLibraryScanSnapshot(
                operationId = "partial-scan",
                source = "saf",
                scopeRoot = "/media/show",
                expectedLocations = setOf("/media/show"),
                processedLocations = emptySet(),
                failedLocations = setOf("/media/show/season-2"),
                status = "PARTIAL",
                complete = false,
                cancelled = true,
                authorizationValid = true,
                items = emptyList(),
            ),
        )
        assertFalse(report.reconciliationAuthorized)
        assertEquals(0, report.reconciledMissing)
        assertEquals(false, ReiAnixSqliteLibraryRepository(context).getEpisode(7L)!!.missing)
    }

    @Test
    fun emptyCompleteScanMarksOnlyRowsInsideTheVerifiedScopeMissing() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("UPDATE episodes SET source_folder = ? WHERE id = ?", arrayOf("/media/show", 7L))
            db.execSQL(
                "INSERT INTO episodes(id, anime_id, path, file_name, season, number, source_folder) VALUES (?, ?, ?, ?, ?, ?, ?)",
                arrayOf(8L, 1L, "/media/other/episode-02.mkv", "episode-02.mkv", 1, 2.0, "/media/other"),
            )
        }
        val repository = ReiAnixSqliteLibraryRepository(context)
        val report = repository.indexDiscoveredMedia(
            NativeLibraryScanSnapshot(
                operationId = "empty-complete",
                source = "saf",
                scopeRoot = "/media/show",
                expectedLocations = setOf("/media/show"),
                processedLocations = setOf("/media/show"),
                status = "EMPTY_COMPLETE",
                complete = true,
                authorizationValid = true,
                items = emptyList(),
            ),
        )
        assertTrue(report.reconciliationAuthorized)
        assertEquals(1, report.reconciledMissing)
        assertEquals(true, repository.getEpisode(7L)!!.missing)
        assertEquals(false, repository.getEpisode(8L)!!.missing)
        assertEquals(11.0, repository.getEpisode(7L)!!.progress!!, 0.0)
    }

    @Test
    fun completeScanOfOneGrantPreservesAnEpisodeInAnotherGrant() = runBlocking {
        createCanonicalFixture()
        val firstRoot = "/media/show"
        val secondRoot = "/media/another-grant"
        val firstUri = "$firstRoot/episode-01.mkv"
        val secondUri = "$secondRoot/episode-01.mkv"
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("UPDATE episodes SET path=?, source_folder=? WHERE id=?", arrayOf(firstUri, firstRoot, 7L))
            listOf(firstRoot to firstUri, secondRoot to secondUri).forEach { (root, uri) ->
                db.execSQL(
                    """INSERT INTO episode_observations(
                        episode_id, source_kind, scope_kind, scope_ref, uri, first_seen, last_seen, state
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)""".trimIndent(),
                    arrayOf(7L, "saf", "root", root, uri, 1000.0, 1000.0, "available"),
                )
            }
        }
        val repository = ReiAnixSqliteLibraryRepository(context)
        val snapshot = NativeLibraryScanSnapshot(
            operationId = "empty-shared-first",
            source = "saf",
            scopeRoot = firstRoot,
            expectedLocations = setOf(firstRoot),
            processedLocations = setOf(firstRoot),
            status = "EMPTY_COMPLETE",
            complete = true,
            authorizationValid = true,
            items = emptyList(),
        )
        val firstReport = repository.indexDiscoveredMedia(snapshot)
        assertTrue(firstReport.reconciliationAuthorized)
        assertEquals(0, firstReport.reconciledMissing)
        val stillAvailable = repository.getEpisode(7L)!!
        assertEquals(false, stillAvailable.missing)
        assertEquals(secondUri, stillAvailable.path)
        assertEquals(11.0, stillAvailable.progress!!, 0.0)

        val secondReport = repository.indexDiscoveredMedia(
            snapshot.copy(
                operationId = "empty-shared-second",
                scopeRoot = secondRoot,
                scopeReference = secondRoot,
                expectedLocations = setOf(secondRoot),
                processedLocations = setOf(secondRoot),
            ),
        )
        assertEquals(1, secondReport.reconciledMissing)
        assertEquals(true, repository.getEpisode(7L)!!.missing)
    }

    @Test
    fun distinctSecondReleaseIsImportedWithoutReplacingOriginalEpisode() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("UPDATE episodes SET source_folder = ?, media_identity = ? WHERE id = ?",
                arrayOf("/media/show", "shared:primary:show/episode-01.mkv", 7L))
        }
        val report = ReiAnixSqliteLibraryRepository(context).indexDiscoveredMedia(
            NativeLibraryScanSnapshot(
                operationId = "two-releases",
                source = "saf",
                scopeRoot = "/media/show",
                expectedLocations = setOf("/media/show"),
                processedLocations = setOf("/media/show"),
                status = "COMPLETED",
                complete = true,
                authorizationValid = true,
                items = listOf(
                    NativeDiscoveredMedia(
                        location = "/media/show/episode-01.mkv",
                        fileName = "episode-01.mkv",
                        scopeLocation = "/media/show/episode-01.mkv",
                        animeTitle = "Original Title",
                        season = 1,
                        episodeNumber = 1.0,
                        identificationConfidence = "high",
                        sourceFolder = "/media/show",
                        mediaIdentity = "shared:primary:show/episode-01.mkv",
                    ),
                    NativeDiscoveredMedia(
                        location = "/media/show/renamed-release.mkv",
                        fileName = "renamed-release.mkv",
                        scopeLocation = "/media/show/renamed-release.mkv",
                        animeTitle = "Original Title",
                        season = 1,
                        episodeNumber = 1.0,
                        identificationConfidence = "high",
                        sourceFolder = "/media/show",
                        mediaIdentity = "shared:primary:show/renamed-release.mkv",
                    ),
                ),
            ),
        )
        assertTrue(report.reconciliationAuthorized)
        assertEquals(0, report.ambiguous)
        assertEquals(1, report.inserted)
        val repository=ReiAnixSqliteLibraryRepository(context)
        assertEquals("/media/show/episode-01.mkv",repository.getEpisode(7L)!!.path)
        assertEquals(false,repository.getEpisode(7L)!!.missing)
        assertEquals(11.0,repository.getEpisode(7L)!!.progress!!,0.0)
        SQLiteDatabase.openDatabase(databaseFile.absolutePath,null,SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery(
                "SELECT COUNT(*) FROM episodes WHERE anime_id=1 AND season=1 AND number=1",
                null,
            ).use { cursor -> assertTrue(cursor.moveToFirst());assertEquals(2,cursor.getInt(0)) }
        }
    }

    @Test
    fun confidentlyParsedNewTitleCreatesLocalAnimeWithoutRemoteAssociation() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)
        val report = repository.indexDiscoveredMedia(
            NativeLibraryScanSnapshot(
                operationId = "new-local-anime",
                source = "saf",
                scopeRoot = "/media/new-show",
                expectedLocations = setOf("/media/new-show"),
                processedLocations = setOf("/media/new-show"),
                status = "COMPLETED",
                complete = true,
                authorizationValid = true,
                items = (1..2).map { number ->
                    NativeDiscoveredMedia(
                        location = "/media/new-show/Brand.New.Show.S01E0$number.mkv",
                        fileName = "Brand.New.Show.S01E0$number.mkv",
                        scopeLocation = "/media/new-show/Brand.New.Show.S01E0$number.mkv",
                        animeTitle = "Brand New Show",
                        season = 1,
                        episodeNumber = number.toDouble(),
                        identificationSource = "sxxexx",
                        identificationConfidence = "high",
                        sourceFolder = "/media/new-show",
                        mediaIdentity = "shared:primary:new-show/Brand.New.Show.S01E0$number.mkv",
                    )
                },
            ),
        )
        assertEquals(2, report.inserted)
        val localAnime = repository.listAnime(limit = 10).single { it.title == "Brand New Show" }
        assertNull(localAnime.anilistId)
        assertEquals("local_index", localAnime.metadataSource)
        val episodes = repository.listEpisodes(localAnime.id)
        assertEquals(listOf(1.0, 2.0), episodes.map { it.number })
        assertTrue(episodes.any { it.path == "/media/new-show/Brand.New.Show.S01E02.mkv" })
    }

    @Test
    fun movedMediaKeepsObservationHistoryAndPlaybackProgress() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL(
                "UPDATE episodes SET source_folder = ?, media_identity = ? WHERE id = ?",
                arrayOf("/media/show", "shared:primary:show/episode-01.mkv", 7L),
            )
            db.execSQL(
                """
                INSERT INTO episode_observations(
                    episode_id, source_kind, scope_kind, scope_ref, uri, first_seen, last_seen, state
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf(7L, "saf", "root", "saf://tree", "/media/show/episode-01.mkv", 1000.0, 1000.0, "available"),
            )
        }
        val repository = ReiAnixSqliteLibraryRepository(context)
        val report = repository.indexDiscoveredMedia(
            NativeLibraryScanSnapshot(
                operationId = "moved-media",
                source = "saf",
                scopeRoot = "/media/show",
                expectedLocations = setOf("/media/show"),
                processedLocations = setOf("/media/show"),
                status = "COMPLETED",
                complete = true,
                authorizationValid = true,
                scopeReference = "saf://tree",
                scanGeneration = 4L,
                items = listOf(
                    NativeDiscoveredMedia(
                        location = "/media/show/episode-01-renamed.mkv",
                        fileName = "episode-01-renamed.mkv",
                        scopeLocation = "/media/show/episode-01-renamed.mkv",
                        animeTitle = "Original Title",
                        season = 1,
                        episodeNumber = 1.0,
                        identificationConfidence = "high",
                        sourceFolder = "/media/show",
                        mediaIdentity = "shared:primary:show/episode-01.mkv",
                    ),
                ),
            ),
        )
        assertTrue(report.reconciliationAuthorized)
        assertEquals("/media/show/episode-01-renamed.mkv", repository.getEpisode(7L)!!.path)
        assertEquals(11.0, repository.getEpisode(7L)!!.progress!!, 0.0)

        val observations = SQLiteDatabase.openDatabase(
            databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY,
        ).use { db ->
            db.rawQuery(
                "SELECT uri, state FROM episode_observations WHERE episode_id = ? AND scope_ref = ? ORDER BY uri",
                arrayOf("7", "saf://tree"),
            ).use { cursor ->
                buildMap {
                    while (cursor.moveToNext()) put(cursor.getString(0), cursor.getString(1))
                }
            }
        }
        assertEquals("superseded", observations["/media/show/episode-01.mkv"])
        assertEquals("available", observations["/media/show/episode-01-renamed.mkv"])
    }

    @Test
    fun nativeQueryServiceDistinguishesDataEmptyAndMissingRecords() = runBlocking {
        createCanonicalFixture()
        val service = ReiAnixLibraryQueryService(context)

        val page = service.animePage(limit = 1, offset = 0)
        assertTrue(page is ReiAnixLibraryQueryResult.Success)
        val pageValue = (page as ReiAnixLibraryQueryResult.Success).value
        assertEquals(listOf(1L), pageValue.items.map { it.id })
        assertFalse(pageValue.hasMore)

        val beyondEnd = service.animePage(limit = 1, offset = 5)
        assertTrue(beyondEnd is ReiAnixLibraryQueryResult.Empty)

        val missingAnime = service.animeById(999L)
        assertTrue(missingAnime is ReiAnixLibraryQueryResult.NotFound)

        val episodes = service.episodesForAnime(1L)
        assertTrue(episodes is ReiAnixLibraryQueryResult.Success)
        assertEquals(listOf(7L), (episodes as ReiAnixLibraryQueryResult.Success).value.map { it.id })

        val missingParentEpisodes = service.episodesForAnime(999L)
        assertTrue(missingParentEpisodes is ReiAnixLibraryQueryResult.NotFound)

        val episode = service.episodeById(7L)
        assertTrue(episode is ReiAnixLibraryQueryResult.Success)
        assertEquals(1L, (episode as ReiAnixLibraryQueryResult.Success).value.animeId)

        val folders = service.folders()
        assertTrue(folders is ReiAnixLibraryQueryResult.Success)
        assertEquals("/media/show", (folders as ReiAnixLibraryQueryResult.Success).value.single().path)

        val artwork = service.artworkForAnime(1L)
        assertTrue(artwork is ReiAnixLibraryQueryResult.Success)
        assertEquals("1", (artwork as ReiAnixLibraryQueryResult.Success).value.single().entityId)
    }

    @Test
    fun nativeQueryServiceRejectsInvalidPageBoundsAsFailure() = runBlocking {
        createCanonicalFixture()
        val service = ReiAnixLibraryQueryService(context)

        assertTrue(service.animePage(limit = 0) is ReiAnixLibraryQueryResult.Failure)
        assertTrue(service.animePage(limit = ReiAnixLibraryQueryService.MAX_PAGE_SIZE + 1) is ReiAnixLibraryQueryResult.Failure)
        assertTrue(service.animePage(limit = 1, offset = -1) is ReiAnixLibraryQueryResult.Failure)
    }

    @Test
    fun nativeQueryServiceNeverTurnsMissingDatabaseIntoEmptyLibrary() = runBlocking {
        assertFalse(databaseFile.exists())
        val result = ReiAnixLibraryQueryService(context).animePage()
        assertTrue(result is ReiAnixLibraryQueryResult.Failure)
        assertFalse(databaseFile.exists())
    }

    @Test
    fun consumptionServicePersistsProgressRejectsOlderCheckpointAndSurvivesReopen() = runBlocking {
        createCanonicalFixture()
        val service = ReiAnixConsumptionService(ReiAnixSqliteLibraryRepository(context))

        val saved = service.saveProgress(
            episodeId = 7L,
            positionMs = 45_000L,
            durationMs = 120_000L,
            playedAtEpochSeconds = 2_000.0,
        )
        assertEquals(45_000L, saved.positionMs)
        assertEquals(120_000L, saved.durationMs)
        assertFalse(saved.watched)

        val reopenedService = ReiAnixConsumptionService(ReiAnixSqliteLibraryRepository(context))
        val stale = reopenedService.saveProgress(
            episodeId = 7L,
            positionMs = 10_000L,
            durationMs = 120_000L,
            playedAtEpochSeconds = 1_500.0,
        )
        assertEquals(45_000L, stale.positionMs)
        assertEquals(45_000L, reopenedService.getProgress(7L)!!.positionMs)

        val completed = reopenedService.saveProgress(
            episodeId = 7L,
            positionMs = 108_000L,
            durationMs = 120_000L,
            playedAtEpochSeconds = 3_000.0,
        )
        assertTrue(completed.watched)
        assertEquals(108_000L, completed.positionMs)

        val explicitlyCompleted = reopenedService.saveProgress(
            episodeId = 7L,
            positionMs = 110_000L,
            durationMs = 120_000L,
            playedAtEpochSeconds = 4_000.0,
            completed = true,
        )
        assertTrue(explicitlyCompleted.watched)
        assertEquals(120_000L, explicitlyCompleted.positionMs)

        val reopenedAgain = ReiAnixConsumptionService(ReiAnixSqliteLibraryRepository(context))
        assertTrue(reopenedAgain.getProgress(7L)!!.watched)
        assertFalse(reopenedAgain.markWatched(7L, false).watched)
    }

    @Test
    fun confirmedEpisodeDeletionRequiresTheExactPersistedPath() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)
        val original = requireNotNull(repository.getEpisode(7L))
        assertFalse(repository.removeConfirmedDeletedEpisode(7L, original.path + ".other"))
        assertEquals(original, repository.getEpisode(7L))
        assertTrue(repository.removeConfirmedDeletedEpisode(7L, original.path))
        assertNull(repository.getEpisode(7L))
        assertTrue(repository.getAnime(original.animeId) != null)
        assertTrue(repository.removeConfirmedDeletedEpisode(7L, original.path))
    }

    @Test
    fun watchedEpisodeKeepsItsFlagAndPartialRewatchPositionAfterReopen() = runBlocking {
        createCanonicalFixture()
        val service = ReiAnixConsumptionService(ReiAnixSqliteLibraryRepository(context))
        val watched = service.setWatched(7L, true, playedAtEpochSeconds = 2_000.0)
        assertTrue(watched.watched)
        val partial = service.saveProgress(
            episodeId = 7L,
            positionMs = 42_500L,
            durationMs = 120_000L,
            playedAtEpochSeconds = 3_000.0,
        )
        assertTrue(partial.watched)
        val reopened = ReiAnixConsumptionService(ReiAnixSqliteLibraryRepository(context))
        val saved = requireNotNull(reopened.getProgress(7L))
        assertTrue(saved.watched)
        assertTrue(saved.isCompleted)
        assertFalse(saved.isInProgress)
        assertEquals(42_500L, saved.positionMs)
        val resume = com.reianix.reianix_local.resolveNativePlaybackStartPosition(
            saved.positionMs?.div(1_000.0), saved.durationMs?.div(1_000.0), saved.watched, true,
        )
        assertEquals(42_500L, resume.positionMsOverride)

        val finished = reopened.saveProgress(
            episodeId = 7L,
            positionMs = 120_000L,
            durationMs = 120_000L,
            playedAtEpochSeconds = 4_000.0,
            completed = true,
        )
        assertTrue(finished.watched)
        assertEquals(0L, com.reianix.reianix_local.resolveNativePlaybackStartPosition(
            finished.positionMs?.div(1_000.0), finished.durationMs?.div(1_000.0), finished.watched, true,
        ).positionMsOverride)
    }

    @Test
    fun consumptionServicePreservesUnknownDurationAndBoundsKnownDuration() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(
            databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE,
        ).use { db ->
            db.execSQL("UPDATE episodes SET duration = NULL WHERE id = ?", arrayOf(7L))
        }
        val service = ReiAnixConsumptionService(ReiAnixSqliteLibraryRepository(context))
        val unknownDuration = service.saveProgress(
            episodeId = 7L,
            positionMs = 30_000L,
            durationMs = null,
            playedAtEpochSeconds = 2_000.0,
        )
        assertEquals(30_000L, unknownDuration.positionMs)
        assertNull(unknownDuration.durationMs)
        assertFalse(unknownDuration.watched)

        val bounded = service.saveProgress(
            episodeId = 7L,
            positionMs = 90_000L,
            durationMs = 60_000L,
            playedAtEpochSeconds = 3_000.0,
        )
        assertEquals(60_000L, bounded.positionMs)
        assertEquals(60_000L, bounded.durationMs)
        assertTrue(bounded.watched)
    }

    @Test
    fun nativeSearchReportsDatabaseFailureSeparatelyFromNoMatches() = runBlocking {
        assertFalse(databaseFile.exists())
        val result = ReiAnixLibraryQueryService(context).searchAnime("missing title")
        assertTrue(result is ReiAnixLibraryQueryResult.Failure)
        assertFalse("A failed read must not create a new catalog database.", databaseFile.exists())
    }

    @Test
    fun nativeSqliteSearchMatchesAliasesUnicodeEpisodesFiltersAndStablePages() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL(
                """UPDATE anime SET english=?, romaji=?, native=?, aliases=?, genres=?, year=?
                   WHERE id=?""".trimIndent(),
                arrayOf("São Paulo", "Shingeki no Kyojin", "進撃の巨人",
                    """["Attack on Titan","進撃の巨人"]""", """["Action"]""", 2026, 1),
            )
            db.execSQL(
                """INSERT INTO genres(id, canonical_name, normalized_name, source, is_system, is_custom, created_at, updated_at)
                   VALUES ('action-id', 'Action', 'action', 'local', 0, 1, 1000, 1000)""".trimIndent(),
            )
            db.execSQL(
                """INSERT INTO anime_genres(anime_id, genre_id, source, created_at, updated_at)
                   VALUES (1, 'action-id', 'local', 1000, 1000)""".trimIndent(),
            )
            db.execSQL(
                """INSERT INTO anime(id, lookup_title, title, added_at, favorite)
                   VALUES (2, 'another-title', 'Another Title', 2000, 0)""".trimIndent(),
            )
        }

        val repository = ReiAnixSqliteLibraryRepository(context)
        assertEquals(listOf(1L), repository.searchAnimeIds("sao paulo", null, false, false, false, null, 36, 0).animeIds)
        assertEquals(listOf(1L), repository.searchAnimeIds("attack on titan", null, false, false, false, null, 36, 0).animeIds)
        assertEquals(listOf(1L), repository.searchAnimeIds("進撃の巨人", null, false, false, false, null, 36, 0).animeIds)
        assertEquals(listOf(1L), repository.searchAnimeIds("episode 1", null, false, false, false, null, 36, 0).animeIds)
        assertEquals(listOf(1L), repository.searchAnimeIds("2026", null, false, false, false, null, 36, 0).animeIds)
        assertEquals(listOf(1L), repository.searchAnimeIds("", "action-id", false, false, false, null, 36, 0).animeIds)
        assertEquals(listOf(1L), repository.searchAnimeIds("", "action-id", true, true, false, null, 36, 0).animeIds)
        assertEquals(listOf(1L), repository.searchAnimeIds("", null, true, false, false, null, 36, 0).animeIds)
        assertEquals(listOf(1L), repository.searchAnimeIds("", null, false, true, false, null, 36, 0).animeIds)
        assertTrue(repository.searchAnimeIds("", null, false, false, true, null, 36, 0).animeIds.isEmpty())

        val firstPage = repository.searchAnimeIds("", null, false, false, false, null, 1, 0)
        val secondPage = repository.searchAnimeIds("", null, false, false, false, null, 1, 1)
        val allResults = repository.searchAnimeIds(
            "", null, false, false, false, null, 1, 0, allResults = true,
        )
        assertEquals(listOf(2L, 1L), allResults.animeIds)
        assertEquals(2, allResults.totalCount)
        assertEquals(2, allResults.limit)
        assertFalse(allResults.hasMore)
        assertEquals(listOf(2L), firstPage.animeIds)
        assertTrue(firstPage.hasMore)
        assertEquals(listOf(1L), secondPage.animeIds)
        assertFalse(secondPage.hasMore)
        assertTrue(firstPage.animeIds.intersect(secondPage.animeIds.toSet()).isEmpty())

        val titlePageOne = repository.searchAnimeIds("title", null, false, false, false, null, 1, 0)
        val titlePageTwo = repository.searchAnimeIds("title", null, false, false, false, null, 1, 1)
        val allTextResults = repository.searchAnimeIds(
            "title", null, false, false, false, null, 1, 0, allResults = true,
        )
        assertEquals(listOf(1L, 2L), allTextResults.animeIds)
        assertFalse(allTextResults.hasMore)
        assertEquals(listOf(1L), titlePageOne.animeIds)
        assertEquals(listOf(2L), titlePageTwo.animeIds)
        assertFalse(titlePageOne.animeIds.intersect(titlePageTwo.animeIds.toSet()).isNotEmpty())
        assertTrue(repository.searchAnimeIds("not a real title", null, false, false, false, null, 36, 0).animeIds.isEmpty())

        assertEquals(
            listOf(2L, 1L),
            repository.searchAnimeIds("", null, false, false, false, "Nome A-Z", 36, 0).animeIds,
        )
        assertEquals(
            listOf(1L, 2L),
            repository.searchAnimeIds("", null, false, false, false, "Nome Z-A", 36, 0).animeIds,
        )
        assertEquals(
            listOf(2L, 1L),
            repository.searchAnimeIds("", null, false, false, false, "Assistidos recentemente", 36, 0).animeIds,
        )
        assertEquals(
            listOf(1L, 2L),
            repository.searchAnimeIds("", null, false, false, false, "Episódio", 36, 0).animeIds,
        )

        // Mixed provider IDs, partial registry backfill and legacy-only genres
        // must not change the unfiltered catalog or lose a page of results.
        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("UPDATE anime SET genres=? WHERE id=1", arrayOf("""["Action","Drama"]"""))
            db.execSQL("UPDATE anime SET genres=? WHERE id=2", arrayOf("""["Ação","Music"]"""))
            db.execSQL("""
                INSERT INTO episodes (id, anime_id, path, file_name, season, number, duration, progress, watched, last_played_at)
                VALUES (8, 2, '/media/second/episode-01.mkv', 'episode-01.mkv', 1, 1, 1200, 0, 0, NULL)
            """.trimIndent())
        }
        val canonicalFirst = repository.searchAnimeIds("", "genre:action", false, false, false, null, 1, 0)
        val canonicalSecond = repository.searchAnimeIds("", "genre:action", false, false, false, null, 1, 1)
        val canonicalAll = repository.searchAnimeIds("", "genre:action", false, false, false, null, 1, 0, allResults = true)
        assertEquals(listOf(2L), canonicalFirst.animeIds)
        assertEquals(listOf(1L), canonicalSecond.animeIds)
        assertEquals(2, canonicalFirst.totalCount)
        assertTrue(canonicalFirst.hasMore)
        assertFalse(canonicalSecond.hasMore)
        assertEquals(listOf(2L, 1L), canonicalAll.animeIds)
        assertEquals(listOf(1L), repository.searchAnimeIds("", "genre:drama", false, false, false, null, 36, 0).animeIds)
        assertEquals(listOf(2L), repository.searchAnimeIds("", "genre:music", false, false, false, null, 36, 0).animeIds)
        assertEquals(listOf(2L), repository.searchAnimeIds("música", null, false, false, false, null, 36, 0).animeIds)
        assertEquals(listOf(2L, 1L), repository.searchAnimeIds("", null, false, false, false, null, 1, 0, allResults = true).animeIds)
        val catalog = com.reianix.reianix_local.data.library.ReiAnixNativeLibraryCatalogProjector.project(repository.loadLibraryCatalogRows())
        assertEquals(setOf(1L, 2L), catalog.animes.map { it.id }.toSet())
        val unfilteredLibrary = repository.searchAnimeIds("", null, false, false, false, null, 1, 0, libraryOnly = true, allResults = true)
        val filteredLibrary = repository.searchAnimeIds("", "genre:action", false, false, false, null, 1, 0, libraryOnly = true, allResults = true)
        assertEquals(listOf(2L, 1L), unfilteredLibrary.animeIds)
        assertEquals(unfilteredLibrary.animeIds, filteredLibrary.animeIds)
        val genres = catalog.animes.first { it.id == 1L }.genres
        assertEquals(listOf("Action", "Drama"), genres.map { it.name })
        assertEquals(listOf("action-id", null), genres.map { it.id })
    }

    @Test
    fun personalLibraryFiltersUseLocalStatusAndNotesBeforePagination() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("UPDATE anime SET personal_note=?, user_tags=?, status=? WHERE id=1",
                arrayOf("Minha nota", "[\"Ação\"]", "FINISHED"))
            db.execSQL("INSERT INTO anime(id, lookup_title, title, added_at, favorite, personal_note, user_tags) VALUES (2, 'second', 'Second', 2000, 0, '', '[]')")
            db.execSQL("INSERT INTO anime(id, lookup_title, title, added_at, favorite, personal_note, user_tags) VALUES (3, 'third', 'Third', 3000, 0, '   ', '[]')")
        }
        val settings = ReiAnixSqliteSettingsRepository(context)
        settings.setPreference("reianix.personal.status.1", "WATCHING")
        settings.setPreference("reianix.personal.status.2", "PLANNING")
        val repository = ReiAnixSqliteLibraryRepository(context)
        suspend fun ids(state: String = "ALL", label: String = "ALL", offset: Int = 0) =
            repository.searchAnimeIds("", null, false, false, false, "Nome A-Z", 1, offset,
                watchState = state, labelFilter = label)
        assertEquals(listOf(1L), ids("WATCHING", "WITH_NOTE").animeIds)
        assertEquals(listOf(1L), ids("WATCHING", "WITH_TAGS").animeIds)
        assertTrue(ids("WATCHING", "WITHOUT_TAGS").animeIds.isEmpty())
        assertEquals(listOf(2L), ids("PLANNING", "WITHOUT_NOTE").animeIds)
        assertEquals(listOf(3L), ids("NONE", "WITHOUT_TAGS").animeIds)
        assertTrue(ids("COMPLETED").animeIds.isEmpty())
        val first = ids(label = "WITHOUT_NOTE")
        val second = ids(label = "WITHOUT_NOTE", offset = 1)
        assertEquals(2, first.totalCount)
        assertEquals(listOf(2L), first.animeIds)
        assertTrue(first.hasMore)
        assertEquals(listOf(3L), second.animeIds)
        assertFalse(second.hasMore)
    }

    @Test
    fun searchCombinedResultWindowMatchesTwoPagesAndPreservesAllItems() = runBlocking {
        createCanonicalFixture()
        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.beginTransaction()
            try {
                for (animeId in 10L until 235L) {
                    db.execSQL(
                        "INSERT INTO anime(id, lookup_title, title, added_at, favorite) VALUES (?, ?, ?, ?, 0)",
                        arrayOf(animeId, "bulk-" + animeId, "Bulk " + animeId, animeId.toDouble()),
                    )
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

        val queries = ReiAnixLibraryQueryService(context)
        suspend fun search(limit: Int, offset: Int) =
            queries.searchAnime(
                searchText = "bulk",
                sortLabel = "Nome A-Z",
                limit = limit,
                offset = offset,
            )

        val first = search(ReiAnixLibraryQueryService.MAX_PAGE_SIZE, 0)
        val second = search(
            ReiAnixLibraryQueryService.MAX_PAGE_SIZE,
            ReiAnixLibraryQueryService.MAX_PAGE_SIZE,
        )
        val combined = search(ReiAnixLibraryQueryService.MAX_SEARCH_RESULTS, 0)

        assertTrue(first is ReiAnixLibraryQueryResult.Success)
        assertTrue(second is ReiAnixLibraryQueryResult.Success)
        assertTrue(combined is ReiAnixLibraryQueryResult.Success)
        val firstPage = (first as ReiAnixLibraryQueryResult.Success).value
        val secondPage = (second as ReiAnixLibraryQueryResult.Success).value
        val combinedPage = (combined as ReiAnixLibraryQueryResult.Success).value
        assertEquals(225, combinedPage.totalCount)
        assertEquals(225, combinedPage.animeIds.size)
        assertEquals(firstPage.animeIds + secondPage.animeIds, combinedPage.animeIds)
        assertTrue(firstPage.hasMore)
        assertFalse(secondPage.hasMore)
        assertFalse(combinedPage.hasMore)

        val allResults = ReiAnixSqliteLibraryRepository(context).searchAnimeIds(
            "bulk", null, false, false, false, "Nome A-Z", 1, 0, allResults = true,
        )
        assertEquals(combinedPage.animeIds, allResults.animeIds)
    }

    @Test
    fun personalListMembershipIsIdempotentAndIndependentFromPlaybackProgress() = runBlocking {
        createCanonicalFixture()
        val service = ReiAnixPersonalListService(context)
        val repository = ReiAnixSqliteLibraryRepository(context)

        val initial = service.list()
        assertTrue(initial is ReiAnixPersonalListService.Result.Success)
        val initialItems =
            (initial as ReiAnixPersonalListService.Result.Success<List<ReiAnixPersonalListService.Item>>).value
        assertEquals(listOf(1L), initialItems.map { it.animeId })
        assertNull("The canonical schema has no favorite-added timestamp.", initialItems.single().favoritedAtEpochSeconds)

        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL(
                "UPDATE episodes SET progress = ?, watched = ?, last_played_at = ? WHERE id = ?",
                arrayOf(11.0, 1, 1_700_000_000.0, 7L),
            )
        }

        assertTrue(service.remove(1L) is ReiAnixPersonalListService.Result.Success)
        assertTrue(service.remove(1L) is ReiAnixPersonalListService.Result.Success)
        assertTrue((service.list() as ReiAnixPersonalListService.Result.Success<List<ReiAnixPersonalListService.Item>>).value.isEmpty())

        val episodeAfterRemoval = repository.getEpisode(7L)
        assertNotNull(episodeAfterRemoval)
        assertEquals(11.0, episodeAfterRemoval?.progress ?: -1.0, 0.0)
        assertEquals(true, episodeAfterRemoval?.watched)
        assertEquals(1_700_000_000.0, episodeAfterRemoval?.lastPlayedAt ?: -1.0, 0.0)

        assertTrue(service.add(1L) is ReiAnixPersonalListService.Result.Success)
        assertTrue(service.add(1L) is ReiAnixPersonalListService.Result.Success)
        assertEquals(
            listOf(1L),
            (service.list() as ReiAnixPersonalListService.Result.Success<List<ReiAnixPersonalListService.Item>>).value.map { it.animeId },
        )
        assertEquals(true, (service.contains(1L) as ReiAnixPersonalListService.Result.Success<Boolean>).value)

        val firstToggle = service.toggle(1L)
        assertTrue(firstToggle is ReiAnixPersonalListService.Result.Success)
        assertEquals(false, (firstToggle as ReiAnixPersonalListService.Result.Success<Boolean>).value)
        assertEquals(false, (service.contains(1L) as ReiAnixPersonalListService.Result.Success<Boolean>).value)

        val secondToggle = service.toggle(1L)
        assertTrue(secondToggle is ReiAnixPersonalListService.Result.Success)
        assertEquals(true, (secondToggle as ReiAnixPersonalListService.Result.Success<Boolean>).value)
        assertEquals(true, (service.contains(1L) as ReiAnixPersonalListService.Result.Success<Boolean>).value)

        val episodeAfterAllMembershipChanges = repository.getEpisode(7L)
        assertEquals(11.0, episodeAfterAllMembershipChanges?.progress ?: -1.0, 0.0)
        assertEquals(true, episodeAfterAllMembershipChanges?.watched)
        assertEquals(1_700_000_000.0, episodeAfterAllMembershipChanges?.lastPlayedAt ?: -1.0, 0.0)
    }

    @Test
    fun nativeLibraryMutationsPreserveCanonicalStateAndPathIdentity() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)

        val byPath = repository.findEpisodeByPathOrFileUri("/media/show/episode-01.mkv")
        val byFileUri = repository.findEpisodeByPathOrFileUri(
            Uri.fromFile(File("/media/show/episode-01.mkv")).toString(),
        )
        assertEquals(7L, byPath?.id)
        assertEquals(byPath?.id, byFileUri?.id)
        assertEquals("catalog-key", repository.getAnimeByLookupTitle("catalog-key")?.lookupTitle)

        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL(
                "UPDATE episodes SET media_identity = ?, source_folder = ?, relative_path = ?, volume_id = ? WHERE id = ?",
                arrayOf("persisted-media-identity", "/media/show", "Season 1/Episode 01.mkv", "volume-1", 7L),
            )
        }
        assertEquals(
            1L,
            repository.resolveLocalAnimeOwner(mediaIdentity = "persisted-media-identity"),
        )
        assertEquals(
            1L,
            repository.resolveLocalAnimeOwner(
                sourceFolder = "/media/show",
                relativePath = "Season 1/Episode 01.mkv",
                volumeId = "volume-1",
            ),
        )
        assertEquals(1L, repository.resolveLocalAnimeOwner(lookupTitle = "catalog-key"))

        assertEquals(false, repository.toggleAnimePinned(1L))
        assertEquals(true, repository.toggleAnimePinned(1L))
        assertEquals("updated personal note", repository.setAnimePersonalNote(1L, "  updated personal note  "))
        assertEquals(
            listOf("Action hero", "drama"),
            repository.setAnimeUserTags(1L, listOf("  Action   hero ", "action hero", " drama ")),
        )

        val manual = repository.setManualMetadataByLookupTitle(
            lookupTitle = "catalog-key",
            patch = ReiAnixAnimeMetadataPatch(
                animeId = 1L,
                title = "Manual title",
                english = "Manual English title",
                year = 2026,
            ),
        )
        assertEquals("Manual title", manual.title)
        assertEquals("Manual English title", manual.english)
        assertTrue(manual.metadataManualFieldsJson.orEmpty().contains("english"))
        assertEquals("updated personal note", manual.personalNote)
        assertEquals(true, manual.favorite)
        val persistedTags = org.json.JSONArray(manual.userTagsJson)
        assertEquals(
            listOf("Action hero", "drama"),
            (0 until persistedTags.length()).map(persistedTags::getString),
        )

        val remote = repository.updateAnimeMetadata(
            ReiAnixAnimeMetadataPatch(
                animeId = 1L,
                title = "Remote title must not replace manual title",
                coverUrl = "",
            ),
        )
        assertEquals("Manual title", remote.title)
        assertEquals("https://example.invalid/old-cover.jpg", remote.coverUrl)
        assertTrue(repository.clearManualMetadataByLookupTitle("catalog-key", setOf("english")))
        val afterManualFieldClear = repository.getAnime(1L)
        assertEquals("Manual title", afterManualFieldClear?.title)
        assertTrue(afterManualFieldClear?.metadataManualFieldsJson.orEmpty().contains("title"))
        assertTrue(afterManualFieldClear?.metadataManualFieldsJson.orEmpty().contains("cover_url"))
        assertFalse(afterManualFieldClear?.metadataManualFieldsJson.orEmpty().contains("english"))

        val weekendMoment = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 6, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val weekendTimestamp = weekendMoment.timeInMillis / 1000.0
        val weekendDay = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT)
            .format(weekendMoment.time)
        val watched = repository.setEpisodeWatchedState(
            episodeId = 7L,
            watched = true,
            playedAtEpochSeconds = weekendTimestamp,
        )
        assertEquals(true, watched.watched)
        assertEquals(1200.0, watched.progress ?: -1.0, 0.0)
        val recordedPreferences = ReiAnixSqliteSettingsRepository(context).allPreferences()
        assertEquals("1", recordedPreferences[
            "collector.event.v2." + weekendDay + ".weekend_episode.7"
        ])
        val unwatched = repository.setEpisodeWatchedState(
            episodeId = 7L,
            watched = false,
            playedAtEpochSeconds = weekendTimestamp + 1.0,
        )
        assertEquals(false, unwatched.watched)
        assertEquals(0.0, unwatched.progress ?: -1.0, 0.0)
        assertEquals(weekendTimestamp + 1.0, unwatched.lastPlayedAt ?: -1.0, 0.0)

        val stale = repository.setEpisodeWatchedState(
            episodeId = 7L,
            watched = true,
            playedAtEpochSeconds = weekendTimestamp,
        )
        assertEquals(false, stale.watched)
        assertEquals(0.0, stale.progress ?: -1.0, 0.0)
        assertEquals(weekendTimestamp + 1.0, stale.lastPlayedAt ?: -1.0, 0.0)

        val reopened = ReiAnixSqliteLibraryRepository(context)
        assertEquals("Manual title", reopened.getAnime(1L)?.title)
        assertEquals("updated personal note", reopened.getAnime(1L)?.personalNote)
        assertEquals(0.0, reopened.getEpisode(7L)?.progress ?: -1.0, 0.0)
    }

    @Test
    fun nativeAniListAssociationsAndPendingMatchesStayInTheCanonicalStore() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)

        assertTrue(
            repository.setAniListMatchByLookupTitle(
                lookupTitle = "catalog-key",
                anilistId = 1234L,
                status = "matched",
                score = 0.96,
                margin = 0.18,
                manual = true,
            ),
        )
        val match = repository.getAniListMatchByLookupTitle("catalog-key")
        assertEquals(1L, match?.animeId)
        assertEquals(1234L, match?.anilistId)
        assertEquals(true, match?.manual)
        assertEquals(0.96, match?.score ?: -1.0, 0.0)

        repository.setPendingAniListMatch(
            lookupTitle = "catalog-key",
            displayTitle = "Catalog Title",
            candidatesJson = """[{"id":5678,"title":"Candidate"}]""",
        )
        val pending = repository.listPendingAniListMatches()
        assertEquals(1, pending.size)
        assertEquals("catalog-key", pending.single().lookupTitle)
        assertEquals("Catalog Title", pending.single().displayTitle)
        assertEquals(5678, org.json.JSONArray(pending.single().candidatesJson).getJSONObject(0).getInt("id"))

        repository.resolvePendingAniListMatch("catalog-key", 5678L)

        // The public query reads anime, so it must immediately expose the resolved ID,
        // not merely observe an entry in associations.
        val resolved = repository.getAniListMatchByLookupTitle("catalog-key")
        assertEquals(5678L, resolved?.anilistId)
        assertEquals("manual", resolved?.status)
        assertEquals(1.0, resolved?.score ?: -1.0, 0.0)
        assertEquals(1.0, resolved?.margin ?: -1.0, 0.0)
        assertEquals(true, resolved?.manual)

        val resolvedAnime = repository.getAnime(1L)
        assertEquals(5678L, resolvedAnime?.anilistId)
        assertEquals("Original Title", resolvedAnime?.title)
        assertEquals("keep this note", resolvedAnime?.personalNote)
        assertEquals(true, resolvedAnime?.favorite)
        assertTrue(resolvedAnime?.metadataManualFieldsJson.orEmpty().contains("title"))
        assertTrue(resolvedAnime?.metadataManualFieldsJson.orEmpty().contains("cover_url"))

        assertTrue(repository.listPendingAniListMatches().isEmpty())
        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery(
                "SELECT anilist_id FROM associations WHERE lookup_title = ?",
                arrayOf("catalog-key"),
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(5678L, cursor.getLong(0))
            }
        }

        assertTrue(repository.clearAniListMatchByLookupTitle("catalog-key"))
        val cleared = repository.getAniListMatchByLookupTitle("catalog-key")
        assertNull(cleared?.anilistId)
        assertEquals("unmatched", cleared?.status)
        assertTrue(repository.listPendingAniListMatches().isEmpty())
        val animeAfterClear = repository.getAnime(1L)
        assertEquals("Original Title", animeAfterClear?.title)
        assertEquals("keep this note", animeAfterClear?.personalNote)
        assertEquals(true, animeAfterClear?.favorite)
        assertTrue(repository.setMetadataStatusByLookupTitle("catalog-key", "available", "high"))
        assertEquals(1, repository.clearAniListMetadataCache())
        assertEquals(null, repository.getAnime(1L)?.metadataUpdatedAt)
    }

    @Test
    fun pendingResolutionWithoutPendingOrExistingAssociationIsRejectedWithoutWrites() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)
        val originalMatch = repository.getAniListMatchByLookupTitle("catalog-key")
        val originalAnime = repository.getAnime(1L)
        assertNotNull(originalMatch)
        assertNull(originalMatch?.anilistId)
        assertNotNull(originalAnime)
        assertTrue(repository.listPendingAniListMatches().isEmpty())

        var rejectedAsStale = false
        try {
            repository.resolvePendingAniListMatch("catalog-key", 5678L)
        } catch (expected: IllegalStateException) {
            rejectedAsStale = expected.message.orEmpty().contains("Este candidato não está mais pendente.")
        }
        assertTrue("A stale resolution without a previous mapping must be rejected.", rejectedAsStale)
        assertEquals(originalMatch, repository.getAniListMatchByLookupTitle("catalog-key"))
        assertEquals(originalAnime, repository.getAnime(1L))
        assertTrue(repository.listPendingAniListMatches().isEmpty())

        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT COUNT(*) FROM anime", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
            db.rawQuery("SELECT COUNT(*) FROM associations", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
            db.rawQuery("SELECT COUNT(*) FROM pending_matches", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
        }
    }

    @Test
    fun pendingResolutionWithoutPendingButWithConsistentPreviousAssociationCanReplaceIt() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)
        assertTrue(
            repository.setAniListMatchByLookupTitle(
                lookupTitle = "catalog-key",
                anilistId = 1234L,
                status = "manual",
                score = 0.96,
                margin = 0.18,
                manual = true,
            ),
        )
        assertTrue(repository.listPendingAniListMatches().isEmpty())

        repository.resolvePendingAniListMatch("catalog-key", 5678L)

        val resolved = repository.getAniListMatchByLookupTitle("catalog-key")
        assertEquals(5678L, resolved?.anilistId)
        assertEquals("manual", resolved?.status)
        assertEquals(1.0, resolved?.score ?: -1.0, 0.0)
        assertEquals(1.0, resolved?.margin ?: -1.0, 0.0)
        assertEquals(true, resolved?.manual)
        assertTrue(repository.listPendingAniListMatches().isEmpty())
        val anime = repository.getAnime(1L)
        assertEquals(5678L, anime?.anilistId)
        assertEquals("Original Title", anime?.title)
        assertEquals("keep this note", anime?.personalNote)
        assertEquals(true, anime?.favorite)
        assertTrue(anime?.metadataManualFieldsJson.orEmpty().contains("title"))

        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery(
                "SELECT anilist_id FROM associations WHERE lookup_title = ?",
                arrayOf("catalog-key"),
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(5678L, cursor.getLong(0))
                assertFalse(cursor.moveToNext())
            }
            db.rawQuery(
                "SELECT COUNT(*) FROM pending_matches WHERE lookup_title = ?",
                arrayOf("catalog-key"),
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
        }
    }
    @Test
    fun pendingResolutionWithMissingLocalAnimePreservesPendingRowAndCreatesNoAssociation() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)
        repository.setPendingAniListMatch(
            lookupTitle = "missing-local-key",
            displayTitle = "Missing Local Anime",
            candidatesJson = """[{"id":9876,"title":"Candidate"}]""",
        )

        try {
            repository.resolvePendingAniListMatch("missing-local-key", 9876L)
            fail("A pending match must not resolve when its local anime row does not exist.")
        } catch (expected: NoSuchElementException) {
            assertTrue(expected.message.orEmpty().contains("Obra local não encontrada"))
        }

        assertNull(repository.getAnimeByLookupTitle("missing-local-key"))
        assertNull(repository.getAniListMatchByLookupTitle("missing-local-key"))
        assertEquals(
            listOf("missing-local-key"),
            repository.listPendingAniListMatches().map { it.lookupTitle },
        )
        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery(
                "SELECT COUNT(*) FROM associations WHERE lookup_title = ?",
                arrayOf("missing-local-key"),
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
            db.rawQuery(
                "SELECT COUNT(*) FROM anime WHERE lookup_title = ?",
                arrayOf("missing-local-key"),
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
        }
    }

    @Test
    fun pendingResolutionRollsBackAnimeAssociationAndPendingDeletionWhenAssociationWriteFails() = runBlocking {
        createCanonicalFixture()
        val repository = ReiAnixSqliteLibraryRepository(context)
        repository.setAniListMatchByLookupTitle(
            lookupTitle = "catalog-key",
            anilistId = 1234L,
            status = "manual",
            score = 0.96,
            margin = 0.18,
            manual = true,
        )
        repository.setPendingAniListMatch(
            lookupTitle = "catalog-key",
            displayTitle = "Catalog Title",
            candidatesJson = """[{"id":5678,"title":"Candidate"}]""",
        )

        // The repository's canonical contract has already been validated. This
        // controlled database constraint failure occurs after anime is updated and
        // forces the surrounding transaction to roll back every mutation.
        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL(
                "CREATE TRIGGER reject_pending_resolution_association " +
                    "BEFORE INSERT ON associations " +
                    "BEGIN SELECT RAISE(ABORT, 'forced association write failure'); END",
            )
        }

        var failedAsExpected = false
        try {
            repository.resolvePendingAniListMatch("catalog-key", 5678L)
        } catch (expected: SQLiteException) {
            failedAsExpected = expected.message.orEmpty().contains("forced association write failure")
        }
        assertTrue("The injected association write must fail the transaction.", failedAsExpected)

        SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery(
                """SELECT anilist_id, anilist_match_status, anilist_match_score,
                          anilist_match_margin, anilist_match_manual
                   FROM anime WHERE lookup_title = ?""".trimIndent(),
                arrayOf("catalog-key"),
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1234L, cursor.getLong(0))
                assertEquals("manual", cursor.getString(1))
                assertEquals(0.96, cursor.getDouble(2), 0.0)
                assertEquals(0.18, cursor.getDouble(3), 0.0)
                assertEquals(1, cursor.getInt(4))
            }
            db.rawQuery(
                "SELECT anilist_id FROM associations WHERE lookup_title = ?",
                arrayOf("catalog-key"),
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1234L, cursor.getLong(0))
            }
            db.rawQuery(
                "SELECT COUNT(*) FROM pending_matches WHERE lookup_title = ?",
                arrayOf("catalog-key"),
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
            db.rawQuery(
                "SELECT title, personal_note, favorite, metadata_manual_fields FROM anime WHERE lookup_title = ?",
                arrayOf("catalog-key"),
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Original Title", cursor.getString(0))
                assertEquals("keep this note", cursor.getString(1))
                assertEquals(1, cursor.getInt(2))
                assertTrue(cursor.getString(3).contains("title"))
                assertTrue(cursor.getString(3).contains("cover_url"))
            }
        }
    }

    @Test
    fun personalListRejectsMissingAndInvalidAnimeIdsWithoutChangingCatalog() = runBlocking {
        createCanonicalFixture()
        val service = ReiAnixPersonalListService(context)

        assertTrue(service.add(0L) is ReiAnixPersonalListService.Result.Failure)
        assertTrue(service.add(999L) is ReiAnixPersonalListService.Result.NotFound)
        assertEquals(
            listOf(1L),
            (service.list() as ReiAnixPersonalListService.Result.Success<List<ReiAnixPersonalListService.Item>>).value.map { it.animeId },
        )
    }

    @Test
    fun personalListReportsUnavailableDatabaseInsteadOfTreatingItAsEmpty() = runBlocking {
        val result = ReiAnixPersonalListService(context).list()
        assertTrue(result is ReiAnixPersonalListService.Result.Failure)
        assertFalse(databaseFile.exists())
    }

    private fun createCanonicalFixture(transformFixture: (JSONObject) -> Unit = {}) {
        databaseFile.parentFile?.mkdirs()
        val schema = loadCanonicalSchemaFixture()
        transformFixture(schema)
        assertEquals(ReiAnixSqliteDatabase.EXPECTED_SCHEMA_VERSION, schema.getInt("schema_version"))

        SQLiteDatabase.openOrCreateDatabase(databaseFile, null).use { db ->
            db.setForeignKeyConstraintsEnabled(true)
            val statements = schema.getJSONArray("statements")
            for (index in 0 until statements.length()) {
                db.execSQL(statements.getString(index))
            }
            db.execSQL(
                "INSERT INTO schema_migrations(version, applied_at) VALUES (?, ?)",
                arrayOf(schema.getInt("schema_version"), 1_000.0),
            )
            db.execSQL(
                """
                INSERT INTO anime (
                    id, lookup_title, title, added_at, metadata_manual_fields,
                    favorite, user_tags, is_pinned, personal_note, cover_url,
                    english, metadata_source
                ) VALUES (
                    1, 'catalog-key', 'Original Title', 1000,
                    '["title","cover_url"]', 1, '["local-tag"]', 1,
                    'keep this note', 'https://example.invalid/old-cover.jpg',
                    'Old English Title', 'anilist'
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO episodes (
                    id, anime_id, path, file_name, season, number, duration,
                    progress, watched, last_played_at
                ) VALUES (
                    7, 1, '/media/show/episode-01.mkv', 'episode-01.mkv',
                    1, 1, 1200, 11, 0, NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO folders(path, name, added_at)
                VALUES ('/media/show', 'Show Folder', 1000)
                """.trimIndent(),
            )
            // discovered_at is NOT NULL in the canonical LibraryStore schema.
            db.execSQL(
                """
                INSERT INTO artwork(
                    id, entity_type, entity_id, artwork_type, source, priority,
                    discovered_at, updated_at
                ) VALUES (3, 'anime', '1', 'cover', 'anilist', 5, 1000, 1000)
                """.trimIndent(),
            )
            db.execSQL(
                "INSERT INTO preferences(key, value, updated_at) VALUES ('theme', 'light', 900)",
            )
        }
    }
}
