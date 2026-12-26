package com.reianix.reianix_local.data.reiia

import android.database.sqlite.SQLiteDatabase
import com.reianix.reianix_local.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Experimentos arriscados (ordem do Reinan 2026-12-25):
 * fuzzy forte na biblioteca + FTS5 + classificador mais
 * solto, permanente, desligado = normal. Quem decide
 * ganho e o teste real no Galaxy A15 dele, ligado x
 * desligado; bateria automatica e so trava anti-quebra.
 */
object ReiExperimentosToggle {
    private val _ligado = MutableStateFlow(true)
    val ligado: StateFlow<Boolean> = _ligado.asStateFlow()
    fun definir(valor: Boolean) { _ligado.value = valor }
    fun ativo(buildType: String = BuildConfig.BUILD_TYPE): Boolean =
        true // permanente parte do Rei (2026-12-25)
}

/** FTS5 trigram em memoria sobre titulos da biblioteca.
 * Sem migracao de schema; falha = conjunto vazio (varredura
 * fuzzy continua). */
object ReiFts5Busca {
    fun idsQueCasam(
        titulosPorId: Map<Long, List<String>>,
        needle: String,
    ): Set<Long> = runCatching {
        val tokens = needle.split(" ")
            .filter { it.length >= 3 }
        if (tokens.isEmpty() || titulosPorId.isEmpty()) {
            return emptySet()
        }
        val db = SQLiteDatabase.create(null)
        try {
            db.execSQL(
                "CREATE VIRTUAL TABLE fts USING " +
                    "fts5(titulo, tokenize='trigram')",
            )
            db.beginTransaction()
            try {
                val stmt = db.compileStatement(
                    "INSERT INTO fts(rowid,titulo) VALUES(?,?)",
                )
                for ((id, titulos) in titulosPorId) {
                    stmt.bindLong(1, id)
                    stmt.bindString(2, titulos.joinToString(" "))
                    stmt.executeInsert()
                    stmt.clearBindings()
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            val match = tokens.joinToString(" OR ") {
                "\"" + it.replace("\"", "") + "\""
            }
            val out = mutableSetOf<Long>()
            db.rawQuery(
                "SELECT rowid FROM fts WHERE fts MATCH ?",
                arrayOf(match),
            ).use { c ->
                while (c.moveToNext()) out += c.getLong(0)
            }
            out
        } finally {
            db.close()
        }
    }.getOrDefault(emptySet())
}
