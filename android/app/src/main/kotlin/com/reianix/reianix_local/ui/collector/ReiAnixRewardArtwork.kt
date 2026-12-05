package com.reianix.reianix_local.ui.collector

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import com.reianix.reianix_local.R
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reianix.reianix_local.data.collector.CollectorRewardSelection
import com.reianix.reianix_local.data.collector.ReiAnixCollectorRewardStore
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.PI

@Composable
internal fun rememberCollectorRewards(): CollectorRewardSelection {
    val context=LocalContext.current
    val store=remember(context.applicationContext) { ReiAnixCollectorRewardStore.from(context) }
    val selection by store.state.collectAsStateWithLifecycle()
    return selection
}

private val ice=Color(0xFF62C9FF)
private val gold=Color(0xFFFFD073)
private val violet=Color(0xFFBA80FF)
private val obsidian=Color(0xFF080A16)

@Composable
private fun rewardPhase(enabled:Boolean):Float {
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var active by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle) {
        val observer=LifecycleEventObserver { _,_ -> active=lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    if (!enabled || !active) return 0f
    val transition=rememberInfiniteTransition(label="collector_reward")
    val phase by transition.animateFloat(0f,1f,infiniteRepeatable(tween(12000,easing=LinearEasing),RepeatMode.Restart),label="orbit")
    return phase
}

private fun DrawScope.polygon(color:Color,vararg points:Pair<Float,Float>) {
    if(points.isEmpty()) return
    val path=Path().apply {
        moveTo(points[0].first*size.width,points[0].second*size.height)
        points.drop(1).forEach { (x,y)->lineTo(x*size.width,y*size.height) }
        close()
    }
    drawPath(path,color)
}
private fun DrawScope.stars(color:Color,phase:Float,count:Int=24) {
    for(i in 0 until count) {
        val x=((i*0.6180339f+phase*.09f)%1f)*size.width
        val y=((i*0.3719f+.12f)%1f)*size.height
        val radius=(1f+(i%3)*.5f)*size.minDimension/120f
        drawCircle(color.copy(alpha=.32f+(i%4)*.18f),radius,Offset(x,y))
    }
}

/** The sole retained reward illustration is the original animated galaxy banner.
 * All other cosmetics use the user's existing assets and frame renderer. */
@Composable
internal fun rememberCollectorRewardLevel(refresh:Boolean=false):Int {
    val context=LocalContext.current
    val store=remember(context.applicationContext) { ReiAnixCollectorRewardStore.from(context) }
    val level by store.level.collectAsStateWithLifecycle()
    LaunchedEffect(store,refresh) {
        if(refresh) {
            try { com.reianix.reianix_local.ReiAnixAppDependencies.from(context).collectorJourneyService.loadJourney() }
            catch(cancelled:kotlinx.coroutines.CancellationException) { throw cancelled }
            catch(failure:Exception) { android.util.Log.w("CollectorRewards","Could not refresh rewards",failure) }
        }
    }
    return level
}

@Composable
internal fun CollectorBannerArt(id:String,modifier:Modifier=Modifier,animate:Boolean=false) {
    if(id!="ANIMATED_BANNER") {
        val art=com.reianix.reianix_local.data.profile.ReiAnixArtPack.banners.firstOrNull { it.id==id } ?: return
        coil3.compose.AsyncImage(model=com.reianix.reianix_local.data.profile.ReiAnixArtPack.model(art),
            contentDescription=null,modifier=modifier,contentScale=ContentScale.Crop)
        return
    }
    val phase=rewardPhase(animate)
    Canvas(modifier) {
        val accent=if(id=="BANNER") ice else if(id=="SUPREME") gold else violet
        drawRect(Brush.verticalGradient(listOf(obsidian,Color(0xFF241847),accent.copy(alpha=.65f))))
        stars(accent,phase,38)
        if(id=="BANNER") {
            drawCircle(Color(0xFF58C9FF).copy(alpha=.72f),size.height*.25f,Offset(size.width*.73f,size.height*.35f))
            for(i in 0..15) {
                val w=size.width/16f
                val height=size.height*(.18f+((i*7)%9)*.052f)
                val x=i*w
                drawRect(Color(0xFF0A1024),Offset(x,size.height-height),Size(w*.87f,height))
                for(j in 1..4) {
                    val y=size.height-height+j*height/5
                    drawLine(accent.copy(alpha=.68f),Offset(x+w*.20f,y),Offset(x+w*.65f,y),size.height*.009f)
                }
            }
            drawLine(accent,Offset(0f,size.height*.94f),Offset(size.width,size.height*.94f),size.height*.014f)
        } else {
            val c=Offset(size.width*.60f,size.height*.50f)
            val r=size.height*.32f
            drawCircle(Brush.radialGradient(listOf(accent,accent.copy(alpha=.15f),Color.Transparent),c,r*1.7f),r*1.7f,c)
            for(i in 0..5) {
                val angle=(phase*360f+i*60f)*PI/180
                val x=c.x+cos(angle).toFloat()*size.width*.26f
                val y=c.y+sin(angle).toFloat()*size.height*.32f
                drawCircle(accent.copy(alpha=.75f),size.height*.023f,Offset(x,y))
                drawOval(accent.copy(alpha=.18f),Offset(c.x-size.width*.31f,c.y-r*.65f),Size(size.width*.62f,r*1.3f),style=Stroke(size.height*.008f))
            }
            drawCircle(Color(0xFF12132A),r,c)
            drawCircle(accent,r,c,style=Stroke(size.height*.017f))
            polygon(accent.copy(alpha=.6f),0f to 1f,.19f to .78f,.30f to .95f,.46f to .73f,.60f to 1f)
        }
    }
}
