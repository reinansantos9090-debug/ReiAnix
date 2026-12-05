package com.reianix.reianix_local.ui.collector

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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

/** Original lightweight vector portraits: blue guardian, celestial gold knight,
 * and a distinct supreme cosmic guardian. No network, bitmap or extra library. */
@Composable
internal fun CollectorAvatarArt(id:String,modifier:Modifier=Modifier) {
    Canvas(modifier) {
        val accent=when(id) { "LEGEND_AVATAR"->gold;"SUPREME"->violet;else->ice }
        drawRect(Brush.radialGradient(listOf(accent.copy(alpha=.42f),obsidian),center=center,radius=size.maxDimension*.68f))
        stars(accent,0f,18)
        drawCircle(accent.copy(alpha=.3f),size.minDimension*.34f,style=Stroke(size.minDimension*.012f))
        polygon(Color(0xFF131D34),.08f to 1f,.18f to .72f,.37f to .59f,.63f to .59f,.82f to .72f,.92f to 1f)
        polygon(accent.copy(alpha=.76f),.14f to .82f,.32f to .64f,.43f to .73f,.32f to .94f)
        polygon(accent.copy(alpha=.76f),.86f to .82f,.68f to .64f,.57f to .73f,.68f to .94f)
        polygon(Color(0xFF253750),.28f to .27f,.42f to .13f,.58f to .13f,.72f to .27f,.69f to .55f,.50f to .69f,.31f to .55f)
        polygon(accent,.28f to .30f,.38f to .12f,.50f to .24f,.62f to .12f,.72f to .30f,.65f to .38f,.50f to .32f,.35f to .38f)
        polygon(Color(0xFF060B17),.32f to .40f,.50f to .36f,.68f to .40f,.65f to .50f,.50f to .53f,.35f to .50f)
        polygon(accent,.35f to .42f,.47f to .43f,.43f to .48f,.36f to .46f)
        polygon(accent,.65f to .42f,.53f to .43f,.57f to .48f,.64f to .46f)
        polygon(accent.copy(alpha=.9f),.50f to .67f,.58f to .78f,.50f to .91f,.42f to .78f)
        if(id!="AVATAR") {
            val crown=if(id=="SUPREME") gold else accent
            polygon(crown,.25f to .21f,.21f to .08f,.40f to .16f,.50f to .025f,.60f to .16f,.79f to .08f,.75f to .21f,.50f to .27f)
        }
    }
}

/** City at dusk, orbital galaxy, and supreme horizon. Motion is active only
 * while the equipped banner is visible in a resumed lifecycle. */
@Composable
internal fun CollectorBannerArt(id:String,modifier:Modifier=Modifier,animate:Boolean=false) {
    val phase=rewardPhase(animate && id!="BANNER")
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

@Composable
internal fun CollectorFrameArt(id:String,modifier:Modifier=Modifier,animate:Boolean=false) {
    val phase=rewardPhase(animate && id!="FRAME")
    Canvas(modifier) {
        val accent=if(id=="FRAME") ice else if(id=="SUPREME") gold else violet
        val r=size.minDimension*.44f
        val stroke=size.minDimension*.035f
        drawCircle(accent.copy(alpha=.22f),r,style=Stroke(stroke*2.3f))
        drawCircle(accent,r,style=Stroke(stroke))
        drawCircle(Color.White.copy(alpha=.62f),r-stroke*1.3f,style=Stroke(stroke*.35f))
        for(i in 0..7) {
            val angle=(i*45+phase*360)*PI/180
            val pos=center+Offset(cos(angle).toFloat()*r,sin(angle).toFloat()*r)
            val d=size.minDimension*.037f
            val path=Path().apply { moveTo(pos.x,pos.y-d*1.7f);lineTo(pos.x+d,pos.y);lineTo(pos.x,pos.y+d*1.7f);lineTo(pos.x-d,pos.y);close() }
            drawPath(path,accent)
            if(id!="FRAME") drawCircle(Color.White.copy(alpha=.55f),d*.42f,pos)
        }
    }
}
