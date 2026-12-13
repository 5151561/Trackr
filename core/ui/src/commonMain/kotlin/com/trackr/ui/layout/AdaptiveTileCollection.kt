package com.trackr.ui.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trackr.core.model.CardLayoutStyle

/**
 * 消费 [CardLayoutStyle] 布局语义的 LazyColumn 辅助扩展：
 * - [CardLayoutStyle.StandardList]：单列全宽列表；
 * - [CardLayoutStyle.BentoTiles]：双列 Bento 磁贴行（奇数最后一项左侧对齐、右侧留白占位）。
 */
fun <T> LazyListScope.adaptiveTileItems(
    items: List<T>,
    cardLayout: CardLayoutStyle,
    key: (T) -> Any,
    contentType: (T) -> Any? = { null },
    horizontalPadding: Dp = 0.dp,
    itemSpacing: Dp = 8.dp,
    itemContent: @Composable (item: T, isCompactTile: Boolean) -> Unit,
) {
    when (cardLayout) {
        CardLayoutStyle.StandardList -> {
            items(
                items = items,
                key = key,
                contentType = contentType,
            ) { item ->
                itemContent(item, false)
            }
        }
        CardLayoutStyle.BentoTiles -> {
            val rows = items.chunked(2)
            items(
                items = rows,
                key = { row -> "bento_${key(row.first())}" },
                contentType = { "bento_row" },
            ) { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPadding),
                    horizontalArrangement = Arrangement.spacedBy(itemSpacing),
                ) {
                    Box(Modifier.weight(1f)) {
                        itemContent(row[0], true)
                    }
                    if (row.size > 1) {
                        Box(Modifier.weight(1f)) {
                            itemContent(row[1], true)
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
