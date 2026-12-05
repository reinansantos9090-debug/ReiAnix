package com.reianix.reianix_local.ui.collector

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reianix.reianix_local.R
import com.reianix.reianix_local.ReiAnixAppDependencies
import com.reianix.reianix_local.data.collector.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun CollectorXpLabel(xp:Int) {
    val (label,color)=when(xp) {
        in 0..2 -> R.string.collector_rarity_common to MaterialTheme.colorScheme.onSurfaceVariant
        in 3..5 -> R.string.collector_rarity_uncommon to Color(0xFF42B96D)
        in 6..10 -> R.string.collector_rarity_rare to Color(0xFF3986FF)
        in 11..25 -> R.string.collector_rarity_epic to Color(0xFFB886FF)
        in 26..50 -> R.string.collector_rarity_legend to Color(0xFFEAB308)
        else -> R.string.collector_rarity_mythic to Color(0xFFF87171)
    }
    Text(stringResource(label)+" · +"+xp+" XP",color=color,style=MaterialTheme.typography.labelMedium)
}

@Composable
private fun goalName(goal:CollectorGoal):String = when(goal.kind) {
    "minutes"->stringResource(R.string.collector_goal_minutes,goal.target)
    "episodes"->stringResource(R.string.collector_goal_episodes,goal.target)
    "days"->stringResource(R.string.collector_goal_days,goal.target)
    "rating"->stringResource(R.string.collector_goal_rating)
    "note"->stringResource(R.string.collector_goal_note)
    "scene"->stringResource(R.string.collector_goal_scene)
    else->stringResource(R.string.collector_goal_roulette)
}
private fun goalIcon(kind:String):ImageVector=when(kind) {
    "minutes"->Icons.Outlined.Schedule
    "episodes"->Icons.Outlined.PlayCircleOutline
    "days"->Icons.Outlined.CalendarToday
    "rating"->Icons.Outlined.Star
    "note"->Icons.Outlined.Edit
    "scene"->Icons.Outlined.Movie
    else->Icons.Outlined.Shuffle
}
@Composable
private fun ChallengeCard(content:@Composable ColumnScope.()->Unit) {
    Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(12.dp),
        colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer,
            contentColor=MaterialTheme.colorScheme.onSurface)) {
        Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
    }
}
@Composable
private fun EmptyGoals() {
    Text(stringResource(R.string.collector_no_goals),color=MaterialTheme.colorScheme.onSurfaceVariant)
}
@Composable
internal fun CollectorDailyPage(challenges:CollectorChallenges) {
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.collector_daily_hint),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(challenges.daily.isEmpty()) EmptyGoals()
        challenges.daily.forEach { goal ->
            ChallengeCard {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Icon(if(goal.completed) Icons.Outlined.CheckCircle else goalIcon(goal.kind),null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(28.dp))
                    Column(Modifier.weight(1f)) {
                        Text(goalName(goal),fontWeight=FontWeight.SemiBold,fontSize=16.sp)
                        Text("${goal.progress}/${goal.target}",color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("+${goal.xp} XP",color=Color(0xFFEAB308),fontWeight=FontWeight.SemiBold)
                }
                LinearProgressIndicator(progress={goal.progress.toFloat()/goal.target},modifier=Modifier.fillMaxWidth().height(5.dp),drawStopIndicator={})
            }
        }
        if(challenges.daily.isNotEmpty()) ChallengeCard {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Icon(if(challenges.dailyBonus) Icons.Outlined.CheckCircle else Icons.Outlined.CardGiftcard,null,tint=Color(0xFFEAB308))
                Column(Modifier.weight(1f)) { Text(stringResource(R.string.collector_daily_bonus),fontWeight=FontWeight.SemiBold);Text(stringResource(R.string.collector_complete_three),style=MaterialTheme.typography.bodySmall) }
                Text("+2 XP",color=Color(0xFFEAB308))
            }
        }
    }
}
@Composable
internal fun CollectorWeeklyPage(challenges:CollectorChallenges) {
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.collector_weekly_hint),color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(challenges.bingo.isEmpty()) EmptyGoals() else ChallengeCard {
            Text("${challenges.bingo.count { it.completed }}/9",fontWeight=FontWeight.Bold,fontSize=22.sp)
            challenges.bingo.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    row.forEach { goal ->
                        Column(Modifier.weight(1f).fillMaxHeight().heightIn(min=92.dp).clip(RoundedCornerShape(9.dp))
                            .background(if(goal.completed) MaterialTheme.colorScheme.primary.copy(alpha=.18f) else MaterialTheme.colorScheme.surfaceVariant).padding(8.dp),
                            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp,Alignment.CenterVertically)) {
                            Icon(if(goal.completed) Icons.Outlined.CheckCircle else goalIcon(goal.kind),null,tint=if(goal.completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(goalName(goal),textAlign=TextAlign.Center,fontSize=12.sp,lineHeight=16.sp)
                            Text("${goal.progress}/${goal.target}",style=MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(stringResource(R.string.collector_bingo_line),Modifier.weight(1f))
                Text(if(challenges.bingoLine) "✓ +3 XP" else "+3 XP",color=Color(0xFFEAB308))
            }
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(stringResource(R.string.collector_bingo_full),Modifier.weight(1f))
                Text(if(challenges.bingoFull) "✓ +10 XP" else "+10 XP",color=Color(0xFFEAB308))
            }
        }
    }
}

@Composable
private fun rewardName(reward:CollectorReward):String =
    stringResource(if(reward.items.size>1) R.string.collector_reward_supreme else reward.items.single().label)

/** Renders the same actual artwork as the profile selectors, not a separate drawing. */
@Composable
internal fun CollectorRewardArt(item:CollectorRewardItem,modifier:Modifier=Modifier,animate:Boolean=false) {
    val context=LocalContext.current
    when(item.slot) {
        "banner" -> CollectorBannerArt(item.id,modifier,animate)
        "theme" -> {
            val art=com.reianix.reianix_local.data.profile.ReiAnixArtPack.wallpapers.firstOrNull { it.id==item.id } ?: return
            coil3.compose.AsyncImage(model=com.reianix.reianix_local.data.profile.ReiAnixArtPack.model(art),
                contentDescription=null,modifier=modifier,contentScale=androidx.compose.ui.layout.ContentScale.Crop)
        }
        "avatar" -> {
            val resource=when(item.id) {
                "moon"->R.drawable.profile_avatar_raposa_curiosa
                "bolt"->R.drawable.profile_avatar_abraco_raposa
                else->R.drawable.profile_avatar_dragao_estiloso
            }
            // Match the actual circular profile portrait. The square source
            // has corner pixels outside the artwork; do not expose them in previews.
            coil3.compose.AsyncImage(model=resource,contentDescription=null,
                modifier=modifier.clip(CircleShape),
                contentScale=androidx.compose.ui.layout.ContentScale.Crop)
        }
        "frame" -> BoxWithConstraints(modifier,contentAlignment=Alignment.Center) {
            val profileStore=remember(context.applicationContext) { com.reianix.reianix_local.data.profile.ReiAnixProfileStore.from(context) }
            com.reianix.reianix_local.ui.profile.ProfileAvatar(
                com.reianix.reianix_local.data.profile.ReiAnixProfile(avatar="game",frame=item.id),
                profileStore,minOf(maxWidth,maxHeight),showRewards=false)
        }
    }
}

@Composable
private fun RewardPreview(reward:CollectorReward) {
    val shape=RoundedCornerShape(10.dp)
    val item=reward.items.last()
    if(reward.items.size>1) {
        Box(Modifier.size(70.dp).clip(shape),contentAlignment=Alignment.Center) {
            val context=LocalContext.current
            val profileStore=remember(context.applicationContext) { com.reianix.reianix_local.data.profile.ReiAnixProfileStore.from(context) }
            com.reianix.reianix_local.ui.profile.ProfileAvatar(
                com.reianix.reianix_local.data.profile.ReiAnixProfile(avatar="fire",frame="gold"),
                profileStore,70.dp,showRewards=false)
        }
    } else CollectorRewardArt(item,when(item.slot) {
        "banner"->Modifier.width(88.dp).height(46.dp)
        "theme"->Modifier.width(54.dp).height(84.dp)
        else->Modifier.size(62.dp)
    }.clip(if(item.slot=="avatar") CircleShape else shape))
}

@Composable
internal fun CollectorRewardsPage(level:Int) {
    val context=LocalContext.current
    val store=remember(context.applicationContext) { ReiAnixCollectorRewardStore.from(context) }
    val selection=rememberCollectorRewards()
    val scope=rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<CollectorReward?>(null) }
    fun toggle(reward:CollectorReward) {
        if(busy || level<reward.level) return
        busy=true;error=false
        scope.launch {
            try {
                val confirmed=ReiAnixAppDependencies.from(context).collectorJourneyService.loadJourney()
                store.toggle(reward,confirmed.level)
            } catch(cancelled:CancellationException){throw cancelled}
            catch(_:Exception){error=true}
            finally{busy=false}
        }
    }
    preview?.let { reward ->
        AlertDialog(
            onDismissRequest={preview=null},
            title={Text(rewardName(reward))},
            text={
                Column(Modifier.fillMaxWidth().heightIn(max=480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement=Arrangement.spacedBy(12.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    val shape=RoundedCornerShape(12.dp)
                    Text(stringResource(R.string.finish_journey_level,reward.level.toString()),color=MaterialTheme.colorScheme.onSurfaceVariant)
                    // Each of the three package items has its own full preview and name.
                    reward.items.forEach { item ->
                        if(reward.items.size>1) Text(stringResource(item.label),fontWeight=FontWeight.SemiBold)
                        BoxWithConstraints(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                            val width=minOf(maxWidth,if(item.slot=="banner") 360.dp else if(item.slot=="theme") 180.dp else 200.dp)
                            val ratio=when(item.slot) { "banner"->3f; "theme"->9f/16f;else->1f }
                            CollectorRewardArt(item,Modifier.size(width,width/ratio)
                                .clip(if(item.slot=="avatar") CircleShape else shape),animate=true)
                        }
                    }
                }
            },
            confirmButton={TextButton(onClick={preview=null}) { Text(stringResource(R.string.ui_close)) }},
        )
    }
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.collector_rewards_hint),color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(error) Text(stringResource(R.string.more_journey_error),color=MaterialTheme.colorScheme.error)
        CollectorReward.entries.forEach { reward ->
            val unlocked=level>=reward.level
            val selected=selection.selected(reward)
            ChallengeCard {
                Row(Modifier.fillMaxWidth().clickable { preview=reward },verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    RewardPreview(reward)
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Text(rewardName(reward),fontWeight=FontWeight.SemiBold,fontSize=16.sp)
                        Text(stringResource(R.string.finish_journey_level,reward.level.toString()),color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(if(selected) Icons.Outlined.CheckCircle else if(unlocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,null,
                        tint=if(unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if(unlocked) OutlinedButton(enabled=!busy,onClick={toggle(reward)},modifier=Modifier.fillMaxWidth()) {
                    Text(stringResource(if(selected) R.string.collector_unequip else R.string.collector_equip))
                }
            }
        }
    }
}
