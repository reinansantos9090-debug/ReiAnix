package com.reianix.reianix_local.data.collector

import android.content.Context
import com.reianix.reianix_local.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal enum class CollectorRewardItem(val id:String,val slot:String,val level:Int,val label:Int) {
    COAST("costa_estelar_turquesa","banner",5,R.string.art_costa_estelar_turquesa),
    HAPPY("moon","avatar",25,R.string.profile_avatar_happy),
    TWILIGHT("crepusculo_urbano","theme",30,R.string.art_crepusculo_urbano),
    MAGIC_SAKURA("sakura","frame",35,R.string.frame_sakura),
    AFFECTIONATE("bolt","avatar",55,R.string.profile_avatar_affectionate),
    RUINS("ruinas_submersas","banner",60,R.string.art_ruinas_submersas),
    BLUE_NEON("neon","frame",65,R.string.frame_neon),
    NEON_RAIN("chuva_neon","banner",70,R.string.art_chuva_neon),
    VIOLET_MAGIC("magia_violeta","theme",95,R.string.art_magia_violeta),
    BLUE_OCEAN("oceano_azul","banner",80,R.string.art_oceano_azul),
    ANIMATED_GALAXY("ANIMATED_BANNER","banner",85,R.string.collector_reward_galaxy_animated),
    RUBY_SAMURAI("samurai_rubro_cinematico","banner",90,R.string.art_samurai_rubro_cinematico),
    LUNAR_TRAVELER("viajante_lunar","theme",100,R.string.art_viajante_lunar),
    ROYAL("gold","frame",100,R.string.frame_gold),
    VIOLET_CITY("cidade_chuvosa_violeta","theme",75,R.string.art_cidade_chuvosa_violeta),
    CHUVA_NEON_PAPEL("chuva_neon_papel","theme",20,R.string.art_chuva_neon_papel),
    LUA_AZUL("lua_azul","banner",1,R.string.art_lua_azul),
    CASTELO_DOURADO("castelo_dourado","banner",1,R.string.art_castelo_dourado),
    DEUSA_CELESTIAL("deusa_celestial","banner",1,R.string.art_deusa_celestial),
    LIVRARIA_CHUVOSA("livraria_chuvosa","banner",1,R.string.art_livraria_chuvosa),
    CASAL_TERRACO("casal_terraco","banner",1,R.string.art_casal_terraco),
    CASTELO_LUNAR("castelo_lunar","banner",1,R.string.art_castelo_lunar),
    CIDADE_HOLOGRAFICA("cidade_holografica","banner",1,R.string.art_cidade_holografica),
    TEMPLO_SAKURA("templo_sakura","banner",1,R.string.art_templo_sakura),
    SAMURAI_LUA_RUBRA("samurai_lua_rubra","banner",1,R.string.art_samurai_lua_rubra),
    PRINCESA_LAGO("princesa_lago","banner",1,R.string.art_princesa_lago),
    CHUVA_NEON_ROSA("chuva_neon_rosa","theme",1,R.string.art_chuva_neon_rosa),
    PRAIA_ENTARDECER("praia_entardecer","banner",1,R.string.art_praia_entardecer),
    CASTELO_CELESTE("castelo_celeste","banner",1,R.string.art_castelo_celeste),
    CAMPO_DE_FLORES("campo_de_flores","banner",1,R.string.art_campo_de_flores),
    LAGO_ESTRELADO("lago_estrelado","banner",1,R.string.art_lago_estrelado),
    BECO_NEON("beco_neon","theme",50,R.string.art_beco_neon),
    PLANETA_DISTANTE("planeta_distante","theme",1,R.string.art_planeta_distante),
    VALE_ESTRELADO("vale_estrelado","theme",1,R.string.art_vale_estrelado),
    TORII_OUTONO("torii_outono","theme",1,R.string.art_torii_outono),
    CACHOEIRA_VERDE("cachoeira_verde","theme",1,R.string.art_cachoeira_verde),
    FLORESTA_VIOLETA("floresta_violeta","theme",1,R.string.art_floresta_violeta),
    CASTELO_CARMESIM("castelo_carmesim","theme",1,R.string.art_castelo_carmesim),
    CASTELO_LUA_RUBRA("castelo_lua_rubra","theme",1,R.string.art_castelo_lua_rubra),
    CASTELO_VIOLETA("castelo_violeta","theme",1,R.string.art_castelo_violeta),
    STYLISH("fire","avatar",100,R.string.profile_avatar_stylish);

    companion object {
        fun find(slot:String,id:String):CollectorRewardItem? = entries.firstOrNull { it.slot==slot && it.id==id }
        fun requiredLevel(slot:String,id:String):Int = find(slot,id)?.level ?: 1
    }
}

internal data class CollectorReward(val level:Int,val items:List<CollectorRewardItem>) {
    companion object {
        val entries = CollectorRewardItem.entries.filter { it.level>1 }.groupBy { it.level }.toSortedMap().map { (level,items)->CollectorReward(level,items) }
    }
}

internal data class CollectorRewardSelection(
    val avatar:String="", val banner:String="", val frame:String="", val theme:String=""
) {
    fun id(slot:String):String=when(slot) {
        "avatar"->avatar; "banner"->banner; "frame"->frame; "theme"->theme; else->""
    }
    fun selected(item:CollectorRewardItem)=id(item.slot)==item.id
    fun selected(reward:CollectorReward)=reward.items.all { selected(it) }
    fun withSlot(slot:String,id:String)=when(slot) {
        "avatar"->copy(avatar=id); "banner"->copy(banner=id); "frame"->copy(frame=id); "theme"->copy(theme=id)
        else->this
    }
    fun toggle(reward:CollectorReward):CollectorRewardSelection {
        val remove=selected(reward)
        return reward.items.fold(this) { selection,item ->
            selection.withSlot(item.slot,if(remove) "" else item.id)
        }
    }
}

/** A single entitlement/selection owner for the reward page and all profile
 * selectors. Stable asset IDs prevent two catalog entries for the same item.
 * Only the reconciled local journey supplies the unlock level. */
internal class ReiAnixCollectorRewardStore private constructor(context:Context) {
    private val app=context.applicationContext
    private val prefs=app.getSharedPreferences("collector_reward_selection_v2",Context.MODE_PRIVATE)
    private val mutex=Mutex()
    private val unlocked=MutableStateFlow(prefs.getInt("unlocked_level",1).coerceAtLeast(1))
    val level=unlocked.asStateFlow()
    private fun slot(key:String):String {
        val saved = prefs.getString(key,"").orEmpty()
        if (key == "frame" && saved == "galaxy") {
            check(prefs.edit().remove(key).commit())
            return ""
        }
        return saved.takeIf { value ->
            CollectorRewardItem.find(key,value)?.let { it.level<=unlocked.value }==true
        }.orEmpty()
    }
    private val mutable=MutableStateFlow(CollectorRewardSelection(slot("avatar"),slot("banner"),slot("frame"),slot("theme")))
    val state=mutable.asStateFlow()

    suspend fun recordLevel(confirmed:Int):Unit=withContext(Dispatchers.IO) {
        mutex.withLock {
            if(confirmed>unlocked.value) {
                check(prefs.edit().putInt("unlocked_level",confirmed).commit())
                unlocked.value=confirmed
            }
        }
    }
    private fun persist(next:CollectorRewardSelection) {
        if(next==mutable.value) return
        check(prefs.edit().putString("avatar",next.avatar).putString("banner",next.banner)
            .putString("frame",next.frame).putString("theme",next.theme).commit())
        mutable.value=next
    }
    suspend fun equip(item:CollectorRewardItem,confirmed:Int)=withContext(Dispatchers.IO) {
        mutex.withLock {
            require(confirmed>=item.level && unlocked.value>=item.level)
            persist(mutable.value.withSlot(item.slot,item.id))
        }
    }
    suspend fun toggle(reward:CollectorReward,confirmed:Int)=withContext(Dispatchers.IO) {
        mutex.withLock {
            require(confirmed>=reward.level && unlocked.value>=reward.level)
            persist(mutable.value.toggle(reward))
        }
    }
    suspend fun clear(slot:String)=withContext(Dispatchers.IO) {
        mutex.withLock { persist(mutable.value.withSlot(slot,"")) }
    }
    companion object {
        @Volatile private var instance:ReiAnixCollectorRewardStore?=null
        fun from(context:Context):ReiAnixCollectorRewardStore {
            val app=context.applicationContext
            return instance?.takeIf { it.app===app } ?: synchronized(this) {
                instance?.takeIf { it.app===app } ?: ReiAnixCollectorRewardStore(app).also { instance=it }
            }
        }
    }
}
