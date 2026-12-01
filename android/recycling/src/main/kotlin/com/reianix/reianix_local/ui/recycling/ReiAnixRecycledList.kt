package com.reianix.reianix_local.ui.recycling

import android.content.Context
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.scrollToIndex
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.recyclerview.widget.AsyncListDiffer
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SimpleItemAnimator

class ReiAnixRecycledListState(
    index: Int = 0,
    offset: Int = 0,
) {
    var firstVisibleItemIndex by mutableIntStateOf(index)
        private set
    var firstVisibleItemScrollOffset by mutableIntStateOf(offset)
        private set
    var lastVisibleItemIndex by mutableIntStateOf(-1)
        private set
    var totalItemsCount by mutableIntStateOf(0)
        private set
    val canScrollBackward: Boolean
        get() = firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > 0

    internal var view: RecyclerView? = null

    fun stopScroll() {
        view?.stopScroll()
    }

    fun scrollToItem(index: Int) {
        (view?.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(index, 0)
    }

    fun animateScrollToItem(index: Int) {
        view?.smoothScrollToPosition(index)
    }

    internal fun readPosition(list: RecyclerView) {
        val layout = list.layoutManager as LinearLayoutManager
        totalItemsCount = layout.itemCount
        lastVisibleItemIndex = layout.findLastVisibleItemPosition()
        val first = layout.findFirstVisibleItemPosition()
        val child = layout.findViewByPosition(first) ?: return
        firstVisibleItemIndex = first
        firstVisibleItemScrollOffset = when {
            layout.orientation == RecyclerView.VERTICAL -> list.paddingTop - layout.getDecoratedTop(child)
            list.layoutDirection == View.LAYOUT_DIRECTION_RTL ->
                layout.getDecoratedRight(child) - (list.width - list.paddingRight)
            else -> list.paddingLeft - layout.getDecoratedLeft(child)
        }.coerceAtLeast(0)
    }

    companion object {
        val Saver: Saver<ReiAnixRecycledListState, List<Int>> = Saver(
            save = { listOf(it.firstVisibleItemIndex, it.firstVisibleItemScrollOffset) },
            restore = { ReiAnixRecycledListState(it[0], it[1]) },
        )
    }
}

@Composable
fun rememberReiAnixRecycledListState(): ReiAnixRecycledListState =
    rememberSaveable(saver = ReiAnixRecycledListState.Saver) { ReiAnixRecycledListState() }

class ReiAnixRecycledRows {
    internal val rows = ArrayList<ReiAnixRecycledRow>()

    fun item(
        key: Any,
        contentType: Any = Unit,
        fullWidth: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        rows.add(ReiAnixRecycledRow(key, contentType, fullWidth, Unit, content, content))
    }

    fun <T> items(
        items: List<T>,
        key: (T) -> Any,
        contentType: (T) -> Any,
        content: @Composable (T) -> Unit,
    ) {
        for (item in items) {
            rows.add(ReiAnixRecycledRow(key(item), contentType(item), false, item, content) { content(item) })
        }
    }
}

internal class ReiAnixRecycledRow(
    val key: Any,
    val type: Any,
    val fullWidth: Boolean,
    val model: Any?,
    val renderer: Any,
    val content: @Composable () -> Unit,
)

class ReiAnixRecycledRailPool internal constructor() {
    internal val views = RecyclerView.RecycledViewPool()
}

@Composable
fun rememberReiAnixRecycledRailPool(): ReiAnixRecycledRailPool {
    val pool = remember { ReiAnixRecycledRailPool() }
    DisposableEffect(pool) {
        onDispose { pool.views.clear() }
    }
    return pool
}

@Composable
fun ReiAnixRecycledList(
    modifier: Modifier = Modifier,
    state: ReiAnixRecycledListState = rememberReiAnixRecycledListState(),
    minColumnWidth: Dp? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalSpacing: Dp = 0.dp,
    verticalSpacing: Dp = 0.dp,
    userScrollEnabled: Boolean = true,
    accessibilityId: Int = View.NO_ID,
    railPool: ReiAnixRecycledRailPool? = null,
    retainRowState: Boolean = false,
    content: ReiAnixRecycledRows.() -> Unit,
) {
    val parent = rememberCompositionContext()
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val rows = ReiAnixRecycledRows().apply(content).rows
    val minimum = with(density) { minColumnWidth?.roundToPx()?.coerceAtLeast(1) }
    val gutter = with(density) { horizontalSpacing.roundToPx() }
    val gap = with(density) { verticalSpacing.roundToPx() }
    val horizontal = railPool != null
    val savedRows = if (retainRowState) rememberSaveableStateHolder() else null
    val listAdapter = remember(parent, density, direction, state, horizontal, savedRows) {
        RowAdapter(parent, density, direction, horizontal, savedRows)
    }

    key(state, listAdapter, railPool) {
        AndroidView(
            modifier = modifier.then(if (horizontal) Modifier.fillMaxWidth() else Modifier).semantics {
                scrollToIndex { index ->
                    if (index in 0 until listAdapter.itemCount) {
                        state.scrollToItem(index)
                        true
                    } else false
                }
            },
            factory = { context ->
                RecycledListView(context).apply {
                    id = accessibilityId
                    if (railPool != null) setRecycledViewPool(railPool.views)
                    clipToPadding = false
                    adapter = listAdapter
                    layoutManager = if (horizontal) {
                        LinearLayoutManager(context, RecyclerView.HORIZONTAL, false)
                    } else GridLayoutManager(context, 1).apply {
                        spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                            override fun getSpanSize(position: Int): Int =
                                if (listAdapter.isFullWidth(position)) spanCount else 1
                        }.apply {
                            isSpanIndexCacheEnabled = true
                            isSpanGroupIndexCacheEnabled = true
                        }
                    }
                    // Keep the same holder and image request when a row's content changes.
                    (itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
                    addItemDecoration(SpacingDecoration())
                    addOnScrollListener(object : RecyclerView.OnScrollListener() {
                        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                            state.readPosition(recyclerView)
                        }
                    })
                    addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> state.readPosition(this) }
                    state.view = this
                }
            },
            onRelease = { list ->
                if (state.view === list) state.view = null
                list.stopScroll()
                list.adapter = null
                if (railPool == null) list.recycledViewPool.clear()
            },
            update = { list ->
                list.touchScrolling = userScrollEnabled
                if (!userScrollEnabled) list.stopScroll()
                list.layoutDirection = if (direction == LayoutDirection.Rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
                with(density) {
                    list.setPaddingRelative(
                        contentPadding.calculateStartPadding(direction).roundToPx(),
                        contentPadding.calculateTopPadding().roundToPx(),
                        contentPadding.calculateEndPadding(direction).roundToPx(),
                        contentPadding.calculateBottomPadding().roundToPx(),
                    )
                }
                list.setSpacing(minimum, gutter, gap)
                val isRestoring = listAdapter.itemCount == 0
                listAdapter.submit(rows) {
                    if (isRestoring && listAdapter.itemCount > 0) {
                        val manager = list.layoutManager as LinearLayoutManager
                        androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation {
                            manager.scrollToPositionWithOffset(
                                state.firstVisibleItemIndex.coerceAtMost(listAdapter.itemCount - 1),
                                -state.firstVisibleItemScrollOffset,
                            )
                        }
                    }
                }
            },
        )
    }
}

private class RecycledListView(context: Context) : RecyclerView(context) {
    var touchScrolling = true
    private var minimumColumn: Int? = null
    var columnGap = 0
        private set
    var lineGap = 0
        private set

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean =
        touchScrolling && super.onInterceptTouchEvent(event)

    override fun onTouchEvent(event: MotionEvent): Boolean =
        touchScrolling && super.onTouchEvent(event)

    fun setSpacing(minimum: Int?, gutter: Int, gap: Int) {
        if (minimum == minimumColumn && gutter == columnGap && gap == lineGap) return
        minimumColumn = minimum
        columnGap = gutter
        lineGap = gap
        invalidateItemDecorations()
        requestLayout()
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val manager = layoutManager as? GridLayoutManager
        if (manager == null) {
            super.onMeasure(widthSpec, heightSpec)
            return
        }
        val space = (View.MeasureSpec.getSize(widthSpec) - paddingLeft - paddingRight).coerceAtLeast(0)
        val minimum = minimumColumn
        manager.spanCount = if (minimum == null) 1 else ((space + columnGap) / (minimum + columnGap)).coerceAtLeast(1)
        super.onMeasure(widthSpec, heightSpec)
    }
}

private class SpacingDecoration : RecyclerView.ItemDecoration() {
    override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
        val list = parent as RecycledListView
        val position = list.getChildAdapterPosition(view)
        if (position !in 0 until (list.adapter?.itemCount ?: 0)) return
        val manager = list.layoutManager as? GridLayoutManager
        if (manager == null) {
            val start = if (position == 0) 0 else list.columnGap
            if (list.layoutDirection == View.LAYOUT_DIRECTION_RTL) outRect.right = start
            else outRect.left = start
            return
        }
        val params = view.layoutParams as GridLayoutManager.LayoutParams
        if (params.spanIndex < 0) return
        val spans = manager.spanCount
        val index = params.spanIndex
        val start = index * list.columnGap / spans
        val end = list.columnGap - (index + params.spanSize) * list.columnGap / spans
        val top = if (manager.spanSizeLookup.getSpanGroupIndex(position, spans) == 0) 0 else list.lineGap
        if (parent.layoutDirection == View.LAYOUT_DIRECTION_RTL) outRect.set(end, top, start, 0)
        else outRect.set(start, top, end, 0)
    }
}

private class RowHolder(view: ComposeView) : RecyclerView.ViewHolder(view) {
    var row by mutableStateOf<ReiAnixRecycledRow?>(null)
    var density by mutableStateOf<Density?>(null)
    var direction by mutableStateOf(LayoutDirection.Ltr)
    var savedRows by mutableStateOf<SaveableStateHolder?>(null)
}

private class RowAdapter(
    private val parent: CompositionContext,
    private val density: Density,
    private val direction: LayoutDirection,
    private val horizontal: Boolean,
    private val savedRows: SaveableStateHolder?,
) : RecyclerView.Adapter<RowHolder>() {
    private val ids = HashMap<Any, Long>()
    private val types = HashMap<Any, Int>()
    private val differ = AsyncListDiffer(this, object : DiffUtil.ItemCallback<ReiAnixRecycledRow>() {
        override fun areItemsTheSame(old: ReiAnixRecycledRow, new: ReiAnixRecycledRow): Boolean =
            old.key == new.key && old.type == new.type

        override fun areContentsTheSame(old: ReiAnixRecycledRow, new: ReiAnixRecycledRow): Boolean =
            old.model == new.model && old.renderer == new.renderer && old.fullWidth == new.fullWidth
    })

    init {
        setHasStableIds(true)
    }

    fun submit(rows: List<ReiAnixRecycledRow>, onCommitted: Runnable) = differ.submitList(rows, onCommitted)
    fun isFullWidth(position: Int): Boolean = differ.currentList.getOrNull(position)?.fullWidth == true
    override fun getItemCount(): Int = differ.currentList.size
    override fun getItemId(position: Int): Long {
        val row = differ.currentList[position]
        return ids.getOrPut(row.type to row.key) { ids.size.toLong() }
    }
    override fun getItemViewType(position: Int): Int =
        if (horizontal) 0 else types.getOrPut(differ.currentList[position].type) { types.size }

    override fun onCreateViewHolder(container: ViewGroup, viewType: Int): RowHolder {
        val view = ComposeView(container.context).apply {
            val width = if (horizontal) ViewGroup.LayoutParams.WRAP_CONTENT else ViewGroup.LayoutParams.MATCH_PARENT
            layoutParams = RecyclerView.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val holder = RowHolder(view)
        view.setContent {
            val row = holder.row
            val rowDensity = holder.density
            if (row != null && rowDensity != null) {
                CompositionLocalProvider(LocalDensity provides rowDensity, LocalLayoutDirection provides holder.direction) {
                    val state = holder.savedRows
                    if (state != null) {
                        state.SaveableStateProvider(row.key) { RecycledRowContent(row) }
                    } else key(row.key) { RecycledRowContent(row) }
                }
            }
        }
        return holder
    }

    override fun onBindViewHolder(holder: RowHolder, position: Int) {
        (holder.itemView as ComposeView).setParentCompositionContext(parent)
        holder.density = density
        holder.direction = direction
        holder.savedRows = savedRows
        holder.row = differ.currentList[position]
    }

    override fun onViewRecycled(holder: RowHolder) {
        holder.row = null
        if (holder.savedRows != null) (holder.itemView as ComposeView).disposeComposition()
        holder.savedRows = null
    }
}

@Composable
private fun RecycledRowContent(row: ReiAnixRecycledRow) {
    Box(Modifier.semantics { testTagsAsResourceId = true }) { row.content() }
}
