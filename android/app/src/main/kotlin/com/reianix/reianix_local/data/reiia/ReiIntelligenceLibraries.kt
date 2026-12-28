package com.reianix.reianix_local.data.reiia

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.knuddels.jtokkit.Encodings
import com.knuddels.jtokkit.api.EncodingType
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Bibliotecas pedidas para o Rei, ligadas de verdade:
 * SQLite FTS5 (busca), JTokkit (orcamento de contexto),
 * DataStore (persistencia) e Kotlinx Serialization
 * (snapshot estruturado). Coroutines ja existia no app.
 * Nenhuma muda interface; falha de FTS5 no aparelho cai
 * para o ranking local existente.
 */
@Serializable
data class ReiContextSnapshot(
    val memories: List<String> = emptyList(),
    val tokenCount: Int = 0,
)

private val Context.reiIntelligenceDataStore:
    DataStore<Preferences> by preferencesDataStore(
        name = "rei_intelligence",
    )

object ReiIntelligenceLibraries {

    private val snapshotKey =
        stringPreferencesKey("context_snapshot_json")
    private val json = Json { ignoreUnknownKeys = true }
    private val encoding by lazy {
        Encodings.newDefaultEncodingRegistry()
            .getEncoding(EncodingType.CL100K_BASE)
    }

    fun tokenCount(text: String): Int =
        if (text.isEmpty()) 0
        else encoding.countTokens(text)

    /** Mantem textos ate o orcamento de tokens. */
    fun trimToTokenBudget(
        texts: List<String>,
        budget: Int,
    ): List<String> {
        if (budget <= 0) return emptyList()
        val kept = mutableListOf<String>()
        var used = 0
        for (text in texts) {
            val cost = tokenCount(text)
            if (used + cost > budget) continue
            kept += text
            used += cost
        }
        return kept
    }

    fun snapshot(memories: List<String>): ReiContextSnapshot {
        val kept = trimToTokenBudget(memories, 2_000)
        return ReiContextSnapshot(
            memories = kept,
            tokenCount = kept.sumOf { tokenCount(it) },
        )
    }

    fun encode(snapshot: ReiContextSnapshot): String =
        json.encodeToString(snapshot)

    fun decode(text: String): ReiContextSnapshot =
        json.decodeFromString<ReiContextSnapshot>(text)

    suspend fun saveSnapshot(
        context: Context,
        snapshot: ReiContextSnapshot,
    ) {
        context.applicationContext
            .reiIntelligenceDataStore.edit { prefs ->
                prefs[snapshotKey] = encode(snapshot)
            }
    }

    suspend fun loadSnapshot(
        context: Context,
    ): ReiContextSnapshot? {
        val prefs = context.applicationContext
            .reiIntelligenceDataStore.data.first()
        val text = prefs[snapshotKey] ?: return null
        return runCatching { decode(text) }.getOrNull()
    }

    /**
     * Busca FTS5 em banco em memoria sobre [docs].
     * Devolve indices ordenados por bm25, ou vazio se o
     * SQLite do aparelho nao tiver o modulo FTS5.
     */
    fun fts5Search(
        context: Context,
        query: String,
        docs: List<String>,
        limit: Int = 5,
    ): List<Int> {
        val terms = ReiMemorySearch.tokens(query).distinct()
        if (terms.isEmpty() || docs.isEmpty()) return emptyList()
        return runCatching {
            val config = SupportSQLiteOpenHelper
                .Configuration.builder(context.applicationContext)
                .name(null)
                .callback(object :
                    SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(
                        db: SupportSQLiteDatabase,
                    ) = Unit

                    override fun onUpgrade(
                        db: SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int,
                    ) = Unit
                })
                .build()
            val helper = FrameworkSQLiteOpenHelperFactory()
                .create(config)
            try {
                val db = helper.writableDatabase
                db.execSQL(
                    "CREATE VIRTUAL TABLE docs " +
                        "USING fts5(text)",
                )
                docs.forEachIndexed { index, doc ->
                    db.execSQL(
                        "INSERT INTO docs(rowid, text) " +
                            "VALUES (?, ?)",
                        arrayOf<Any>(index + 1, doc),
                    )
                }
                val match = terms.joinToString(" OR ") {
                    "\"$it\""
                }
                val found = mutableListOf<Int>()
                db.query(
                    "SELECT rowid FROM docs " +
                        "WHERE docs MATCH ? " +
                        "ORDER BY bm25(docs) LIMIT ?",
                    arrayOf<Any>(match, limit),
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        found += cursor.getInt(0) - 1
                    }
                }
                found
            } finally {
                helper.close()
            }
        }.getOrDefault(emptyList())
    }
}
