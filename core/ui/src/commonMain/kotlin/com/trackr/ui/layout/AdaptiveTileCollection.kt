package com.trackr.ui.layout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trackr.core.model.CardLayoutStyle

/** 标题、提示等固定占满一行，前一组有奇数张磁贴时也从新行开始。 */
fun LazyGridScope.fullWidthItem(key: Any, contentType: Any, content: @Composable () -> Unit) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = contentType) { content() }
}

/** 每张卡都有独立的索引和 key，切换单双列或恢复滚动位置时都指向同一条数据。 */
fun <T> LazyGridScope.adaptiveTileItems(
    items: List<T>,
    cardLayout: CardLayoutStyle,
    key: (T) -> Any,
    contentType: (T) -> Any? = { null },
    horizontalPadding: Dp = 0.dp,
    itemSpacing: Dp = 8.dp,
    itemContent: @Composable (item: T, isCompactTile: Boolean) -> Unit,
) {
    itemsIndexed(
        items = items,
        key = { _, item -> key(item) },
        contentType = { _, item -> contentType(item) },
    ) { index, item ->
        if (cardLayout == CardLayoutStyle.BentoTiles) {
            val firstColumn = index % 2 == 0
            Box(
                Modifier.padding(
                    start = if (firstColumn) horizontalPadding else itemSpacing / 2,
                    end = if (firstColumn) itemSpacing / 2 else horizontalPadding,
                )
            ) {
                itemContent(item, true)
            }
        } else {
            itemContent(item, false)
        }
    }
}
