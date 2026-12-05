package com.reianix.reianix_local.data.collector

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class CollectorReward(val level: Int, val slot: String) {
    AVATAR(5,"avatar"), BANNER(10,"banner"), FRAME(15,"frame"), THEME(20,"theme"),
    LEGEND_AVATAR(30,"avatar"), ANIMATED_BANNER(40,"banner"), LEGEND_THEME(50,"theme"),
    MYTHIC_FRAME(75,"frame"), SUPREME(100,"package")
}
data class CollectorRewardSelection(val avatar: String = "", val banner: String = "", val frame: String = "", val theme: String = "", val matchColors: Boolean = true) {
    fun selected(reward: CollectorReward): Boolean = when (reward.slot) {
        "avatar" -> avatar == reward.name
        "banner" -> banner == reward.name
        "frame" -> frame == reward.name
        "theme" -> theme == reward.name
        else -> listOf(avatar,banner,frame,theme).any { it == reward.name }
    }
    internal fun toggle(reward: CollectorReward): CollectorRewardSelection {
        val id = if (selected(reward)) "" else reward.name
        return when(reward.slot) {
            "avatar" -> copy(avatar=id)
            "banner" -> copy(banner=id)
            "frame" -> copy(frame=id)
            "theme" -> copy(theme=id)
            else -> if (id.isNotEmpty()) CollectorRewardSelection(id,id,id,id,matchColors)
                else copy(avatar=avatar.takeUnless { it==reward.name }.orEmpty(),
                    banner=banner.takeUnless { it==reward.name }.orEmpty(),
                    frame=frame.takeUnless { it==reward.name }.orEmpty(),
                    theme=theme.takeUnless { it==reward.name }.orEmpty())
        }
    }
}

/** Cosmetics overlay the existing profile rather than deleting a user's imported images,
 * banner, frame or accent preferences. The original settings return on unequip. */
internal class ReiAnixCollectorRewardStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("collector_reward_selection_v1",Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private fun slot(key:String):String = prefs.getString(key,"").orEmpty().takeIf { value ->
        CollectorReward.entries.any { it.name==value && (it.slot==key || it==CollectorReward.SUPREME) }
    }.orEmpty()
    private val mutable = MutableStateFlow(CollectorRewardSelection(slot("avatar"),slot("banner"),slot("frame"),slot("theme"),prefs.getBoolean("match_colors",true)))
    val state = mutable.asStateFlow()
    suspend fun toggle(reward: CollectorReward, level: Int) = withContext(Dispatchers.IO) {
        mutex.withLock {
            require(level >= reward.level || mutable.value.selected(reward))
            val next = mutable.value.toggle(reward)
            check(prefs.edit().putString("avatar",next.avatar).putString("banner",next.banner)
                .putString("frame",next.frame).putString("theme",next.theme).commit())
            mutable.value=next
        }
    }
    suspend fun setMatchColors(enabled:Boolean) = withContext(Dispatchers.IO) {
        mutex.withLock {
            check(prefs.edit().putBoolean("match_colors",enabled).commit())
            mutable.value=mutable.value.copy(matchColors=enabled)
        }
    }
    companion object {
        @Volatile private var instance: ReiAnixCollectorRewardStore?=null
        fun from(context: Context): ReiAnixCollectorRewardStore = instance ?: synchronized(this) {
            instance ?: ReiAnixCollectorRewardStore(context).also { instance=it }
        }
    }
}
