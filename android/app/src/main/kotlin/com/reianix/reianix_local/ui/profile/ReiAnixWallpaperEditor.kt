package com.reianix.reianix_local.ui.profile

import com.reianix.reianix_local.R
import com.reianix.reianix_local.ReiAnixAppDependencies
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reianix.reianix_local.data.collector.CollectorRewardItem
import com.reianix.reianix_local.data.collector.ReiAnixCollectorRewardStore
import com.reianix.reianix_local.data.profile.ReiAnixWallpaper
import com.reianix.reianix_local.data.profile.ReiAnixWallpaperStore
import com.reianix.reianix_local.ui.ReiAnixTopBar
import com.reianix.reianix_local.ui.collector.CollectorRewardArt
import com.reianix.reianix_local.ui.collector.rememberCollectorRewards
import com.reianix.reianix_local.ui.collector.rememberCollectorRewardLevel
import com.reianix.reianix_local.ui.theme.ReiAnixWallpaperLayer
import com.reianix.reianix_local.ui.theme.rememberWallpaperImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Existing gallery now shares the exact reward catalog; locked items remain
 * previewable, but applying them always checks the reconciled level. */
@Composable
internal fun ReiAnixWallpaperEditor(onBack:()->Unit,banner:Boolean=false) {
    val context=LocalContext.current
    val store=remember(context,banner) {
        if(banner) ReiAnixWallpaperStore.banner(context) else ReiAnixWallpaperStore.from(context)
    }
    val saved by store.state.collectAsStateWithLifecycle()
    val rewardStore=remember(context.applicationContext) { ReiAnixCollectorRewardStore.from(context) }
    val selection=rememberCollectorRewards()
    val level=rememberCollectorRewardLevel(refresh=true)
    val slot=if(banner) "banner" else "theme"
    val equipped=CollectorRewardItem.find(slot,selection.id(slot))
    val arts=remember(slot) { CollectorRewardItem.entries.filter { it.slot==slot } }
    var selectedId by rememberSaveable(banner) { mutableStateOf<String?>(null) }
    val selected=arts.firstOrNull { it.id==selectedId }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    fun leave() {
        if(!busy) { if(selectedId!=null) selectedId=null else onBack() }
    }
    fun selectArt(item:CollectorRewardItem) {
        if(busy || level<item.level) return
        busy=true;error=null
        scope.launch {
            try {
                val confirmed=ReiAnixAppDependencies.from(context).collectorJourneyService.loadJourney()
                rewardStore.equip(item,confirmed.level)
                selectedId=null
            } catch(cancelled:CancellationException) { throw cancelled }
            catch(_:Exception) { error=context.getString(R.string.profile_art_apply_error) }
            finally { busy=false }
        }
    }
    BackHandler { leave() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).navigationBarsPadding()) {
        ReiAnixTopBar(if(banner) stringResource(R.string.profile_banner) else stringResource(R.string.profile_wallpaper),
            navigationIcon=Icons.AutoMirrored.Filled.ArrowBack,onNavigationClick={leave()},
            actions={
                if((equipped!=null || saved.imageName!=null) && selected==null)
                    IconButton(onClick={confirmRemove=true},enabled=!busy) {
                        Icon(Icons.Outlined.DeleteOutline,if(banner) stringResource(R.string.profile_banner_remove) else stringResource(R.string.profile_wallpaper_remove))
                    }
            })
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it,color=MaterialTheme.colorScheme.error,modifier=Modifier.padding(16.dp)) }
        if(selected!=null) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(16.dp),contentAlignment=Alignment.Center) {
                val ratio=if(banner) 3f else 9f/16f
                val width=minOf(maxWidth,maxHeight*ratio)
                CollectorRewardArt(selected,Modifier.size(width,width/ratio).clip(RoundedCornerShape(12.dp)),animate=true)
            }
            Text(stringResource(selected.label),modifier=Modifier.align(Alignment.CenterHorizontally).padding(8.dp),
                style=MaterialTheme.typography.titleMedium)
            val locked=level<selected.level
            Button(onClick={selectArt(selected)},enabled=!busy && !locked,
                modifier=Modifier.fillMaxWidth().padding(16.dp).heightIn(min=52.dp)) {
                if(locked) {
                    Icon(Icons.Outlined.Lock,null);Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.finish_journey_level,selected.level.toString()))
                } else Text(if(banner) stringResource(R.string.profile_banner_apply) else stringResource(R.string.profile_wallpaper_apply))
            }
        } else {
            val columns=if(banner) 2 else 3
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                if(equipped!=null || saved.imageName!=null) item {
                    Text(if(banner) stringResource(R.string.profile_banner_current) else stringResource(R.string.profile_wallpaper_current),
                        style=MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth().height(if(banner) 112.dp else 160.dp)
                        .clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment=Alignment.Center) {
                        if(equipped!=null) CollectorRewardArt(equipped,Modifier.matchParentSize(),animate=true)
                        else {
                            val current=rememberWallpaperImage(store,saved)
                            current.image?.let { ReiAnixWallpaperLayer(it,saved,Modifier.matchParentSize(),editing=true) }
                            if(current.loading) CircularProgressIndicator(Modifier.size(24.dp))
                        }
                    }
                }
                item { Text(if(banner) stringResource(R.string.profile_banner_choose) else stringResource(R.string.profile_wallpaper_choose),
                    style=MaterialTheme.typography.titleMedium) }
                items(arts.chunked(columns),key={it.first().id}) { row ->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        row.forEach { art ->
                            Column(Modifier.weight(1f).clickable(enabled=!busy){selectedId=art.id}) {
                                Box(Modifier.fillMaxWidth().aspectRatio(if(banner) 2f else 9f/16f).clip(RoundedCornerShape(10.dp))) {
                                    CollectorRewardArt(art,Modifier.matchParentSize())
                                    if(level<art.level) Icon(Icons.Outlined.Lock,stringResource(R.string.more_locked),
                                        tint=androidx.compose.ui.graphics.Color.White,
                                        modifier=Modifier.align(Alignment.TopEnd).padding(5.dp).size(22.dp).background(androidx.compose.ui.graphics.Color.Black.copy(alpha=.65f),RoundedCornerShape(6.dp)))
                                }
                                // Keep captions outside the image's rounded clipping layer.
                                // Reserve actual font metrics for custom fonts and accessibility
                                // scaling; the row grows naturally rather than clipping glyphs.
                                val captionStyle=MaterialTheme.typography.bodySmall.copy(
                                    fontSize=12.sp,
                                    lineHeight=20.sp,
                                    platformStyle=PlatformTextStyle(includeFontPadding=true)
                                )
                                Column(Modifier.fillMaxWidth().padding(top=5.dp,bottom=8.dp),
                                    verticalArrangement=Arrangement.spacedBy(2.dp)) {
                                    Text(stringResource(art.label),style=captionStyle,
                                        modifier=Modifier.fillMaxWidth(),maxLines=2,overflow=TextOverflow.Ellipsis)
                                    if(level<art.level) Text(
                                        stringResource(R.string.finish_journey_level,art.level.toString()),
                                        style=captionStyle,
                                        color=MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier=Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                        repeat(columns-row.size){Spacer(Modifier.weight(1f))}
                    }
                }
            }
        }
    }
    if(confirmRemove) AlertDialog(onDismissRequest={confirmRemove=false},
        title={Text(if(banner) stringResource(R.string.profile_banner_remove_question) else stringResource(R.string.profile_wallpaper_remove_question))},
        text={Text(stringResource(R.string.tail_wallpaper_default))},
        confirmButton={TextButton(enabled=!busy,onClick={
            confirmRemove=false;busy=true;error=null
            scope.launch {
                try { store.save(ReiAnixWallpaper());rewardStore.clear(slot) }
                catch(cancelled:CancellationException){throw cancelled}
                catch(_:Exception){error=context.getString(R.string.profile_art_remove_error)}
                finally{busy=false}
            }
        }){Text(stringResource(R.string.extra_remove))}},
        dismissButton={TextButton(onClick={confirmRemove=false}){Text(stringResource(R.string.locale_cancel))}})
}
