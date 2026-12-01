package com.reianix.reianix_local.ui.hybrid

import android.content.Context
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.recyclerview.widget.AsyncListDiffer
import androidx.recyclerview.widget.DefaultItemAnimator
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView
import com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationActive
import com.reianix.reianix_local.ui.motion.LocalPosterMotionSelection
import com.reianix.reianix_local.ui.motion.PosterDestination
import com.reianix.reianix_local.ui.motion.PosterTransition
import com.reianix.reianix_local.ui.motion.ReiAnixMotionPolicy
import kotlinx.coroutines.delay

/** Native scroll position retained across navigation and configuration changes. */
internal class HybridScrollState(index: Int = 0, offset: Int = 0) {
    var firstVisibleItemIndex by mutableIntStateOf(index)
        private set
    var firstVisibleItemScrollOffset by mutableIntStateOf(offset)
        private set
    var lastVisibleItemIndex by mutableIntStateOf(-1)
        private set
    var totalItemsCount by mutableIntStateOf(0)
        private set
    var canScrollBackward by mutableStateOf(index > 0 || offset > 0)
        private set
    private var recycler: RecyclerView? = null
    private var restorePending = true
    fun attach(view: RecyclerView) {
        if (recycler === view) return
        recycler = view
        restorePending = true
    }
    fun detach(view: RecyclerView) {
        if (recycler !== view) return
        recycler = null
        restorePending = true
    }
    fun restore(view: RecyclerView) {
        val count = view.adapter?.itemCount ?: 0
        if (recycler !== view || !restorePending || count == 0) return
        val manager = view.layoutManager as? LinearLayoutManager ?: return
        restorePending = false
        manager.scrollToPositionWithOffset(firstVisibleItemIndex.coerceIn(0, count - 1), -firstVisibleItemScrollOffset)
    }
    fun read(view: RecyclerView) {
        if (recycler !== view) return
        totalItemsCount = view.adapter?.itemCount ?: 0
        if (restorePending || totalItemsCount == 0) return
        val manager = view.layoutManager as? LinearLayoutManager ?: return
        val position = manager.findFirstVisibleItemPosition()
        if (position != RecyclerView.NO_POSITION) {
            firstVisibleItemIndex = position
            val child = manager.findViewByPosition(position)
            firstVisibleItemScrollOffset = if (child == null) 0 else if (manager.orientation == RecyclerView.VERTICAL)
                (view.paddingTop - manager.getDecoratedTop(child)).coerceAtLeast(0)
            else if (view.layoutDirection == View.LAYOUT_DIRECTION_RTL)
                (manager.getDecoratedRight(child) - (view.width - view.paddingRight)).coerceAtLeast(0)
            else (view.paddingLeft - manager.getDecoratedLeft(child)).coerceAtLeast(0)
        }
        lastVisibleItemIndex = manager.findLastVisibleItemPosition()
        canScrollBackward = if (manager.orientation == RecyclerView.VERTICAL) view.canScrollVertically(-1)
            else firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > 0
    }
    fun stopScroll() { recycler?.stopScroll() }
    suspend fun scrollToItem(index: Int) {
        val view = recycler ?: return
        val count = view.adapter?.itemCount ?: return
        if (count > 0) (view.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(index.coerceIn(0, count - 1), 0)
    }
    suspend fun animateScrollToItem(index: Int) {
        val view = recycler ?: return
        val count = view.adapter?.itemCount ?: return
        val manager = view.layoutManager as? LinearLayoutManager ?: return
        if (count == 0) return
        val scroller = object : LinearSmoothScroller(view.context) {
            override fun getVerticalSnapPreference() = SNAP_TO_START
            override fun getHorizontalSnapPreference() = SNAP_TO_START
        }
        scroller.targetPosition = index.coerceIn(0, count - 1)
        manager.startSmoothScroll(scroller)
        try {
            while (recycler === view && (scroller.isRunning || view.scrollState != RecyclerView.SCROLL_STATE_IDLE)) delay(16)
        } finally {
            if (scroller.isRunning) view.stopScroll()
        }
    }
    companion object {
        val Saver = listSaver<HybridScrollState, Int>(
            save = { listOf(it.firstVisibleItemIndex, it.firstVisibleItemScrollOffset) },
            restore = { HybridScrollState(it[0], it[1]) })
    }
}

@Composable
internal fun rememberHybridScrollState(): HybridScrollState =
    rememberSaveable(saver = HybridScrollState.Saver) { HybridScrollState() }

/** RecyclerView runs the placement animation once, not one animation per composition. */
internal object HybridItemScope {
    @Suppress("UNUSED_PARAMETER")
    fun Modifier.animateItem(
        fadeInSpec: FiniteAnimationSpec<Float>? = null,
        placementSpec: FiniteAnimationSpec<IntOffset>? = null,
        fadeOutSpec: FiniteAnimationSpec<Float>? = null,
    ): Modifier = this
}
internal class HybridSpanScope(val maxLineSpan: Int)
internal data class HybridCell(
    val key: Any,
    val type: Any,
    val fullSpan: Boolean,
    val version: Any?,
    val compareVersion: Boolean,
    val content: @Composable HybridItemScope.() -> Unit,
) {
    val nativeArtwork get() = type in nativeTypes
    val keepState get() = !nativeArtwork || type in statefulMediaTypes
    companion object {
        private val statefulMediaTypes = setOf("details-episode", "details-movie", "details-special")
        private val nativeTypes = setOf("library-anime-card", "home-media-anime", "home-continue-episode",
            "search-result-anime-card", "anilist-search-result", "details-episode", "details-movie", "details-special")
    }
}
internal class HybridScope {
    internal val cells = ArrayList<HybridCell>()
    // The migrated grids use only full-span headers and single-span media items.
    fun item(key: Any? = null, contentType: Any? = null,
        span: (HybridSpanScope.() -> GridItemSpan)? = null,
        content: @Composable HybridItemScope.() -> Unit) {
        cells.add(HybridCell(key ?: "implicit:" + cells.size, contentType ?: "section", span != null,
            null, false, content))
    }
    fun items(count: Int, key: ((Int) -> Any)? = null, contentType: (Int) -> Any? = { null },
        version: ((Int) -> Any?)? = null, itemContent: @Composable HybridItemScope.(Int) -> Unit) {
        repeat(count) { index ->
            cells.add(HybridCell(key?.invoke(index) ?: "implicit:" + cells.size,
                contentType(index) ?: "cell", false, version?.invoke(index), version != null,
                { itemContent(index) }))
        }
    }
    fun <T> items(items: List<T>, key: ((T) -> Any)? = null, contentType: (T) -> Any? = { null },
        version: ((T) -> Any?)? = null, itemContent: @Composable HybridItemScope.(T) -> Unit) =
        items(items.size, key = { index -> key?.invoke(items[index]) ?: index },
            contentType = { index -> contentType(items[index]) },
            version = version?.let { makeVersion -> { index: Int -> makeVersion(items[index]) } },
            itemContent = { index -> itemContent(items[index]) })
}

private val LocalRailPool = staticCompositionLocalOf<RecyclerView.RecycledViewPool?> { null }
internal val LocalHybridArtwork = staticCompositionLocalOf { false }

private data class CellEnvironment(
    val parent: CompositionContext, val density: Density, val direction: LayoutDirection,
    val lifecycle: LifecycleOwner, val saved: SaveableStateHolder,
    val railPool: RecyclerView.RecycledViewPool,
)
private class HybridHolder(val compose: ComposeView) : RecyclerView.ViewHolder(compose) {
    var cell by mutableStateOf<HybridCell?>(null, referentialEqualityPolicy())
    var environment by mutableStateOf<CellEnvironment?>(null)
    init {
        compose.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
        compose.setContent {
            val item = cell
            val env = environment
            if (item != null && env != null) key(item.key) {
                CompositionLocalProvider(
                    LocalDensity provides env.density,
                    LocalLayoutDirection provides env.direction,
                    LocalLifecycleOwner provides env.lifecycle,
                    LocalRailPool provides env.railPool,
                    LocalHybridArtwork provides item.nativeArtwork,
                    // Cross-owner shared-element coordinates are unsafe. Preserve
                    // regular route animation and the existing long-press dialog.
                    PosterTransition provides null,
                    PosterDestination provides null,
                    LocalPosterMotionSelection provides null,
                ) {
                    if (item.keepState) env.saved.SaveableStateProvider(item.key) { item.content(HybridItemScope) }
                    else item.content(HybridItemScope)
                    SideEffect { compose.alpha = 1f }
                }
            }
        }
    }
    fun bind(item: HybridCell, env: CellEnvironment) {
        if (cell?.key != item.key) compose.alpha = 0f
        if (environment?.parent !== env.parent) compose.setParentCompositionContext(env.parent)
        environment = env
        cell = item
    }
    fun recycle() {
        // Save nested scroll/header state before another holder claims the key.
        if (cell?.keepState == true) compose.disposeComposition()
        compose.alpha = 0f
        cell = null
    }
}
private class HybridAdapter(private val horizontal: Boolean, private var env: CellEnvironment) :
    RecyclerView.Adapter<HybridHolder>() {
    private val ids = HashMap<Pair<Any, Any>, Long>()
    private var nextId = 0L
    private val differ = AsyncListDiffer(this, object : DiffUtil.ItemCallback<HybridCell>() {
        override fun areItemsTheSame(a: HybridCell, b: HybridCell) = a.key == b.key && a.type == b.type
        override fun areContentsTheSame(a: HybridCell, b: HybridCell): Boolean =
            a.fullSpan == b.fullSpan && if (a.compareVersion && b.compareVersion) a.version == b.version else a.content == b.content
    })
    private var submitted: List<HybridCell> = emptyList()
    private var appliedEnvironment = env
    init {
        setHasStableIds(true)
        stateRestorationPolicy = RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY
    }
    override fun getItemCount() = differ.currentList.size
    override fun getItemId(position: Int): Long {
        val item = differ.currentList[position]
        return ids.getOrPut(item.type to item.key) { ++nextId }
    }
    override fun getItemViewType(position: Int): Int = if (differ.currentList[position].nativeArtwork) 1 else 2
    fun fullSpan(position: Int): Boolean = differ.currentList.getOrNull(position)?.fullSpan == true
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HybridHolder =
        HybridHolder(ComposeView(parent.context).apply {
            id = View.generateViewId()
            layoutParams = RecyclerView.LayoutParams(
                if (horizontal) ViewGroup.LayoutParams.WRAP_CONTENT else ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT)
        })
    override fun onBindViewHolder(holder: HybridHolder, position: Int) {
        holder.bind(differ.currentList[position], env)
    }
    override fun onViewRecycled(holder: HybridHolder) { holder.recycle(); super.onViewRecycled(holder) }
    fun submit(cells: List<HybridCell>, environment: CellEnvironment, committed: () -> Unit) {
        val environmentChanged = env != environment
        env = environment
        if (submitted == cells && !environmentChanged) { committed(); return }
        submitted = cells
        differ.submitList(cells) {
            ids.keys.retainAll(cells.mapTo(HashSet(cells.size)) { it.type to it.key })
            // A newer differ generation can supersede the previous commit
            // callback; compare with the last applied environment, not merely
            // the most recent submission.
            if (appliedEnvironment != env) {
                appliedEnvironment = env
                if (itemCount > 0) notifyItemRangeChanged(0, itemCount, "environment")
            }
            committed()
        }
    }
}
private class MoveOnlyAnimator : DefaultItemAnimator() {
    init { supportsChangeAnimations = false; moveDuration = 180 }
    override fun animateAdd(holder: RecyclerView.ViewHolder): Boolean { dispatchAddFinished(holder); return false }
    override fun animateRemove(holder: RecyclerView.ViewHolder): Boolean { dispatchRemoveFinished(holder); return false }
}
private class HybridRecyclerView(context: Context) : RecyclerView(context) {
    var scrollingEnabled = true
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean = !scrollingEnabled || super.onInterceptTouchEvent(e)
    override fun onTouchEvent(e: MotionEvent): Boolean = if (scrollingEnabled) super.onTouchEvent(e) else true
}
private class CellSpacing(private val horizontal: Boolean) : RecyclerView.ItemDecoration() {
    var x = 0
    var y = 0
    override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
        val position = parent.getChildAdapterPosition(view)
        if (position == RecyclerView.NO_POSITION) return
        outRect.set(0, 0, 0, 0)
        val rtl = parent.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val manager = parent.layoutManager
        if (horizontal) {
            if (position < state.itemCount - 1) { if (rtl) outRect.left = x else outRect.right = x }
        } else if (manager is GridLayoutManager) {
            val lp = view.layoutParams as? GridLayoutManager.LayoutParams ?: return
            val count = manager.spanCount
            val start = lp.spanIndex.coerceAtLeast(0)
            val end = (start + lp.spanSize).coerceAtMost(count)
            val left = start * x / count
            val right = x - end * x / count
            if (rtl) { outRect.left = right; outRect.right = left }
            else { outRect.left = left; outRect.right = right }
            if (position < state.itemCount - 1) {
                val lastGroup = manager.spanSizeLookup.getSpanGroupIndex(state.itemCount - 1, count)
                if (manager.spanSizeLookup.getSpanGroupIndex(position, count) < lastGroup) outRect.bottom = y
            }
        } else if (position < state.itemCount - 1) outRect.bottom = y
    }
}
@Composable
private fun RecyclerSurface(modifier: Modifier, state: HybridScrollState, horizontal: Boolean,
    columns: Int, grid: Boolean, contentPadding: PaddingValues, horizontalSpacing: Dp,
    verticalSpacing: Dp, userScrollEnabled: Boolean, content: HybridScope.() -> Unit) {
    val parent = rememberCompositionContext()
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val lifecycle = LocalLifecycleOwner.current
    val saved = rememberSaveableStateHolder()
    val inheritedRailPool = LocalRailPool.current
    val ownPool = remember { RecyclerView.RecycledViewPool().apply { setMaxRecycledViews(1, 8); setMaxRecycledViews(2, 3) } }
    val railPool = remember { RecyclerView.RecycledViewPool().apply { setMaxRecycledViews(1, 12); setMaxRecycledViews(2, 2) } }
    val pool = if (horizontal) inheritedRailPool ?: ownPool else ownPool
    val childRailPool = inheritedRailPool ?: railPool
    DisposableEffect(ownPool, railPool) { onDispose { ownPool.clear(); railPool.clear() } }
    val environment = CellEnvironment(parent, density, direction, lifecycle, saved, childRailPool)
    val adapter = remember(horizontal, grid) { HybridAdapter(horizontal, environment) }
    val cells = HybridScope().apply(content).cells.toList()
    val spacing = remember(horizontal) { CellSpacing(horizontal) }
    val animate = ReiAnixMotionPolicy.systemAnimationsEnabled()
    val animator = remember { MoveOnlyAnimator() }
    val left = with(density) { contentPadding.calculateLeftPadding(direction).roundToPx() }
    val right = with(density) { contentPadding.calculateRightPadding(direction).roundToPx() }
    val top = with(density) { contentPadding.calculateTopPadding().roundToPx() }
    val bottom = with(density) { contentPadding.calculateBottomPadding().roundToPx() }
    val gapX = with(density) { horizontalSpacing.roundToPx().coerceAtLeast(0) }
    val gapY = with(density) { verticalSpacing.roundToPx().coerceAtLeast(0) }
    AndroidView(
        factory = { context ->
            HybridRecyclerView(context).apply {
                clipToPadding = false
                overScrollMode = View.OVER_SCROLL_NEVER
                isNestedScrollingEnabled = true
                setRecycledViewPool(pool)
                setItemViewCacheSize(if (horizontal) 2 else 3)
                layoutManager = if (grid) GridLayoutManager(context, columns.coerceAtLeast(1)).apply {
                    spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                        override fun getSpanSize(position: Int) = if (adapter.fullSpan(position)) spanCount else 1
                    }.apply { isSpanIndexCacheEnabled = true; isSpanGroupIndexCacheEnabled = true }
                    isItemPrefetchEnabled = true
                    initialPrefetchItemCount = 2
                } else LinearLayoutManager(context, if (horizontal) RecyclerView.HORIZONTAL else RecyclerView.VERTICAL, false).apply {
                    isItemPrefetchEnabled = true
                    initialPrefetchItemCount = 2
                }
                this.adapter = adapter
                addItemDecoration(spacing)
                state.attach(this)
                addOnScrollListener(object : RecyclerView.OnScrollListener() {
                    override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) { state.read(recyclerView) }
                    override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) { state.read(recyclerView) }
                })
                addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> state.read(this) }
            }
        },
        modifier = modifier,
        onReset = null,
        onRelease = { view -> state.detach(view); view.stopScroll(); view.adapter = null },
        update = { view ->
            state.attach(view)
            view.layoutDirection = if (direction == LayoutDirection.Rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            view.scrollingEnabled = userScrollEnabled
            if (!userScrollEnabled) view.stopScroll()
            val desiredAnimator = if (animate) animator else null
            if (view.itemAnimator !== desiredAnimator) view.itemAnimator = desiredAnimator
            if (view.paddingLeft != left || view.paddingTop != top || view.paddingRight != right || view.paddingBottom != bottom)
                view.setPadding(left, top, right, bottom)
            val manager = view.layoutManager as? GridLayoutManager
            if (manager != null && manager.spanCount != columns) manager.spanCount = columns.coerceAtLeast(1)
            if (spacing.x != gapX || spacing.y != gapY) {
                spacing.x = gapX; spacing.y = gapY
                view.invalidateItemDecorations()
            }
            adapter.submit(cells, environment) {
                state.restore(view)
                view.post { state.read(view) }
            }
        },
    )
}

@Composable
internal fun HybridRecyclerGrid(columns: GridCells, modifier: Modifier = Modifier,
    state: HybridScrollState, userScrollEnabled: Boolean = LocalReiAnixDestinationActive.current,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top, content: HybridScope.() -> Unit) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    BoxWithConstraints(modifier) {
        val width = with(density) {
            (constraints.maxWidth - contentPadding.calculateLeftPadding(direction).roundToPx()
                - contentPadding.calculateRightPadding(direction).roundToPx()).coerceAtLeast(1)
        }
        val count = remember(columns, width, density, horizontalArrangement.spacing) {
            with(columns) { with(density) {
                calculateCrossAxisCellSizes(width, horizontalArrangement.spacing.roundToPx()).size.coerceAtLeast(1)
            } }
        }
        RecyclerSurface(Modifier.fillMaxSize(), state, false, count, true, contentPadding,
            horizontalArrangement.spacing, verticalArrangement.spacing, userScrollEnabled, content)
    }
}
@Composable
internal fun HybridRecyclerGrid(spanCount: Int, modifier: Modifier = Modifier,
    state: HybridScrollState, userScrollEnabled: Boolean = LocalReiAnixDestinationActive.current,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top, content: HybridScope.() -> Unit) =
    RecyclerSurface(modifier.fillMaxSize(), state, false, spanCount.coerceAtLeast(1), true, contentPadding,
        horizontalArrangement.spacing, verticalArrangement.spacing, userScrollEnabled, content)

@Composable
internal fun HybridRecyclerColumn(modifier: Modifier = Modifier, state: HybridScrollState,
    userScrollEnabled: Boolean = LocalReiAnixDestinationActive.current,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top, content: HybridScope.() -> Unit) =
    RecyclerSurface(modifier.fillMaxSize(), state, false, 1, false, contentPadding,
        0.dp, verticalArrangement.spacing, userScrollEnabled, content)
@Composable
internal fun HybridRecyclerRow(modifier: Modifier = Modifier, state: HybridScrollState,
    userScrollEnabled: Boolean = LocalReiAnixDestinationActive.current,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start, content: HybridScope.() -> Unit) =
    RecyclerSurface(modifier.fillMaxWidth(), state, true, 1, false, contentPadding,
        horizontalArrangement.spacing, 0.dp, userScrollEnabled, content)
