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

/** Original, hand-illustrated anime portraits, rendered from small vector resources. */
@Composable
internal fun CollectorAvatarArt(id:String,modifier:Modifier=Modifier) {
    val resource = when(id) {
        "LEGEND_AVATAR" -> R.drawable.collector_avatar_celestial
        "SUPREME" -> R.drawable.collector_avatar_supreme
        else -> R.drawable.collector_avatar_guardian
    }
    Image(painterResource(resource),null,modifier,contentScale=ContentScale.Crop)
}

internal fun collectorWallpaperResource(id:String):Int? = when(id) {
    "THEME" -> R.drawable.collector_wallpaper_neon
    "LEGEND_THEME" -> R.drawable.collector_wallpaper_legend
    "SUPREME" -> R.drawable.collector_wallpaper_supreme
    else -> null
}

@Composable
internal fun CollectorWallpaperArt(id:String,modifier:Modifier=Modifier) {
    collectorWallpaperResource(id)?.let { Image(painterResource(it),null,modifier,contentScale=ContentScale.Crop) }
}

/** City at dusk, orbital galaxy, and supreme horizon. Motion is active only
 * while the equipped banner is visible in a resumed lifecycle. */
@Composable
internal fun CollectorBannerArt(id:String,modifier:Modifier=Modifier,animate:Boolean=false) {
    if(id=="SUPREME") {
        androidx.compose.foundation.layout.Box(modifier) {
            Image(painterResource(R.drawable.collector_banner_supreme),null,Modifier.matchParentSize(),contentScale=ContentScale.Crop)
            val phase=rewardPhase(animate)
            Canvas(Modifier.matchParentSize()) {
                for(i in 0..16) {
                    val x=((i*.618f+phase*.05f)%1f)*size.width
                    val y=((i*.371f+.13f)%1f)*size.height
                    val pulse=(.35+.45*(.5+.5*sin((phase*2+i*.31)*2*PI))).toFloat()
                    val r=size.minDimension*(.003f+(i%3)*.002f)
                    drawCircle(gold.copy(alpha=pulse*.25f),r*3,Offset(x,y))
                    drawCircle(Color.White.copy(alpha=pulse),r,Offset(x,y))
                }
            }
        }
        return
    }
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

/** Ornamental, transparent frames. All motifs stay in the outer annulus;
 * the actual profile portrait remains clear. Animation uses one lifecycle-bound clock. */
@Composable
internal fun CollectorFrameArt(id:String,modifier:Modifier=Modifier,animate:Boolean=false) {
    val phase=rewardPhase(animate && id!="FRAME")
    Canvas(modifier) {
        val s=size.minDimension
        if(s<=0f) return@Canvas
        val c=center
        val supreme=id=="SUPREME"
        val mythic=id=="MYTHIC_FRAME"
        val accent=if(supreme) gold else if(mythic) violet else ice
        val secondary=if(supreme) violet else if(mythic) Color(0xFF80D7FF) else Color(0xFF4678F7)
        val metal=if(supreme) Color(0xFF6E3E31) else Color(0xFF202F58)
        val r=s*.435f
        fun pt(radius:Float,angle:Float):Offset {
            val rad=angle*PI/180
            return c+Offset(cos(rad).toFloat()*radius,sin(rad).toFloat()*radius)
        }
        drawCircle(accent.copy(alpha=.09f),r,style=Stroke(s*.11f))
        drawCircle(accent.copy(alpha=.24f),r,style=Stroke(s*.067f))
        drawCircle(metal,r,style=Stroke(s*.047f))
        drawCircle(Brush.sweepGradient(listOf(secondary,accent,Color(0xFFFFF4DE),accent,secondary),c),r,
            style=Stroke(s*.027f))
        drawCircle(accent.copy(alpha=.72f),s*.397f,style=Stroke(s*.007f))
        drawCircle(secondary.copy(alpha=.8f),s*.469f,style=Stroke(s*.006f))
        for(i in 0..11) {
            val angle=i*30f
            val p1=pt(s*.463f,angle)
            val p2=pt(s*.478f,angle)
            drawLine(accent.copy(alpha=.8f),p1,p2,s*.006f,StrokeCap.Round)
            if(i%3!=0) {
                val a=angle+8f
                drawLine(secondary.copy(alpha=.8f),pt(s*.403f,a),pt(s*.413f,a),s*.004f,StrokeCap.Round)
            }
        }
        // Hand-shaped enamel leaves and crystal blades. Each is shaded with a
        // dark base, metal edge and white facet, rather than a plain ring.
        val petals=if(supreme) 8 else if(mythic) 6 else 4
        for(i in 0 until petals) {
            val angle=i*360f/petals-90f
            val p=Path().apply {
                val start=pt(s*.403f,angle-10)
                val tip=pt(s*.496f,angle)
                val right=pt(s*.403f,angle+10)
                val root=pt(s*.387f,angle)
                moveTo(start.x,start.y)
                val leftControl=pt(s*.49f,angle-17)
                quadraticBezierTo(leftControl.x,leftControl.y,tip.x,tip.y)
                val rightControl=pt(s*.49f,angle+17)
                quadraticBezierTo(rightControl.x,rightControl.y,right.x,right.y)
                quadraticBezierTo(root.x,root.y,start.x,start.y)
                close()
            }
            drawPath(p,Brush.radialGradient(listOf(Color(0xFFFFF5DC),accent,metal),pt(s*.469f,angle),s*.1f))
            drawPath(p,metal,style=Stroke(s*.007f))
            val gem=pt(s*.443f,angle)
            drawCircle(secondary,s*.014f,gem)
            drawCircle(Color.White.copy(alpha=.94f),s*.005f,gem+Offset(-s*.004f,-s*.004f))
        }
        if(mythic || supreme) {
            // Two fine rotating sigil rings, with paired rune strokes.
            rotate(phase*360f,c) {
                for(i in 0..15) {
                    val angle=i*22.5f
                    drawLine(secondary.copy(alpha=.8f),pt(s*.412f,angle-3f),pt(s*.429f,angle),s*.005f,StrokeCap.Round)
                    drawLine(accent.copy(alpha=.8f),pt(s*.429f,angle),pt(s*.412f,angle+3f),s*.005f,StrokeCap.Round)
                }
            }
            for(i in 0..7) {
                val angle=45f*i-phase*360f
                val sparkle=pt(s*.46f,angle)
                val pulse=(.55+.35*sin((phase*2+i*.13)*PI*2)).toFloat()
                drawCircle(accent.copy(alpha=pulse*.19f),s*.021f,sparkle)
                drawCircle(Color.White.copy(alpha=pulse),s*.008f,sparkle)
            }
        }
        if(supreme) {
            // Imperial crest, winged laurels and a violet central gem. Original
            // silhouette differs from both other frames even at icon size.
            val crest=Path().apply {
                moveTo(c.x-s*.18f,c.y-s*.406f)
                lineTo(c.x-s*.22f,c.y-s*.482f)
                lineTo(c.x-s*.09f,c.y-s*.455f)
                lineTo(c.x,c.y-s*.499f)
                lineTo(c.x+s*.09f,c.y-s*.455f)
                lineTo(c.x+s*.22f,c.y-s*.482f)
                lineTo(c.x+s*.18f,c.y-s*.406f)
                quadraticBezierTo(c.x,c.y-s*.373f,c.x-s*.18f,c.y-s*.406f)
                close()
            }
            drawPath(crest,Brush.verticalGradient(listOf(Color(0xFFFFF1B5),gold,Color(0xFF9D5D37)),c.y-s*.5f,c.y-s*.38f))
            drawPath(crest,metal,style=Stroke(s*.007f))
            val gem=pt(s*.45f,-90f)
            drawCircle(violet,s*.019f,gem)
            drawCircle(Color.White,s*.006f,gem+Offset(-s*.005f,-s*.005f))
            for(side in listOf(-1,1)) for(i in 0..4) {
                val angle=90f+side*(28f+i*13f)
                val root=pt(s*.409f,angle)
                val leaf=Path().apply {
                    val tip=pt(s*.486f,angle+side*9f)
                    val mid=pt(s*.472f,angle-side*7f)
                    moveTo(root.x,root.y);quadraticBezierTo(mid.x,mid.y,tip.x,tip.y)
                    val back=pt(s*.438f,angle+side*14f)
                    quadraticBezierTo(back.x,back.y,root.x,root.y);close()
                }
                drawPath(leaf,Brush.radialGradient(listOf(Color(0xFFFFEAC3),gold,metal),root,s*.10f))
            }
        }
    }
}
