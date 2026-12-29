@file:OptIn(ExperimentalMaterial3Api::class)

package com.trackr.ui.screens.favoritesedit

import com.trackr.core.designsystem.component.dashboard.*
import com.trackr.core.designsystem.theme.groupAccentColor
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import com.trackr.core.designsystem.component.TrackrSurfaceCard
import com.trackr.core.designsystem.component.TrackrTopBar
import com.trackr.core.designsystem.component.TrackrTopBarAction
import com.trackr.core.designsystem.component.TrackrTopBarNavigation
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.designsystem.resources.action_cancel
import com.trackr.core.designsystem.resources.action_delete
import com.trackr.core.designsystem.resources.action_done
import com.trackr.core.designsystem.resources.action_save
import com.trackr.core.designsystem.resources.group_none
import com.trackr.core.designsystem.resources.ic_check
import com.trackr.core.designsystem.resources.ic_delete
import com.trackr.core.designsystem.resources.ic_edit
import com.trackr.core.designsystem.resources.ic_plus
import com.trackr.core.designsystem.resources.ic_place
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.FavoriteItem
import com.trackr.core.model.GroupColor
import com.trackr.core.navigation.TrackrNavigator
import com.trackr.feature.favorites.resources.Res as FavoritesRes
import com.trackr.feature.favorites.resources.fav_edit_create
import com.trackr.feature.favorites.resources.fav_edit_delete_group_body
import com.trackr.feature.favorites.resources.fav_edit_delete_group_empty
import com.trackr.feature.favorites.resources.fav_edit_delete_group_title
import com.trackr.feature.favorites.resources.fav_edit_delete_route_body
import com.trackr.feature.favorites.resources.fav_edit_delete_route_title
import com.trackr.feature.favorites.resources.fav_edit_delete_this_group
import com.trackr.feature.favorites.resources.fav_edit_drag
import com.trackr.feature.favorites.resources.fav_edit_empty
import com.trackr.feature.favorites.resources.fav_edit_group_color
import com.trackr.feature.favorites.resources.fav_edit_group_dialog_title
import com.trackr.feature.favorites.resources.fav_edit_group_name
import com.trackr.feature.favorites.resources.fav_edit_group_name_hint
import com.trackr.feature.favorites.resources.fav_edit_group_picker_title
import com.trackr.feature.favorites.resources.fav_edit_new_group
import com.trackr.feature.favorites.resources.fav_edit_title
import com.trackr.ui.components.arrival.LineBadge
import com.trackr.ui.components.message.HostMessage
import com.trackr.ui.components.message.UserMessageHost
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/** 编辑收藏页的动作 */
sealed interface FavoritesEditEvent {
    data object Back : FavoritesEditEvent
    data object Done : FavoritesEditEvent
    data class CreateGroup(val name: String, val color: GroupColor? = null) : FavoritesEditEvent
    data class RenameGroup(val groupId: String, val name: String) : FavoritesEditEvent

    /** 改分组颜色（issue #38），null = 不设颜色 */
    data class SetGroupColor(val groupId: String, val color: GroupColor?) : FavoritesEditEvent
    data class DeleteGroup(val groupId: String) : FavoritesEditEvent
    data class ReorderGroups(val ids: List<String>) : FavoritesEditEvent

    /** 把一条收藏（车、站或路线）移到 [groupId]；null = 不分组 */
    data class SetGroup(val key: String, val groupId: String?) : FavoritesEditEvent

    /** 删掉一条收藏，[key] 是 [FavoriteItem.key] */
    data class DeleteItem(val key: String) : FavoritesEditEvent

    /** 拖动排序，[keys] 是这一列的新先后 */
    data class MoveItems(val keys: List<String>) : FavoritesEditEvent
}

/**
 * 编辑收藏：分组和收藏都在这一页管，拖动排序、改名、删除、改分组。
 *
 * 收藏区是首页「收藏」的同一份合一列表：车（线路 + 候车站）、站和路线排在一起，顺序也一致。
 * 删分组时里面的收藏变成「不分组」；点一条收藏改分组。
 */
@Composable
fun FavoritesEditScreen(
    items: List<FavoriteItem>,
    favoriteGroups: List<FavoriteGroup>,
    onEvent: (FavoritesEditEvent) -> Unit,
    modifier: Modifier = Modifier,
    message: HostMessage? = null,
    onMessageShown: (key: Any) -> Unit = {}
) {
    var deleteGroup by remember { mutableStateOf(false) }
    var showCreateGroup by remember { mutableStateOf(false) }
    var editingGroup by remember { mutableStateOf<FavoriteGroup?>(null) }
    var deletingKey by remember { mutableStateOf<String?>(null) }
    var groupingKey by remember { mutableStateOf<String?>(null) }

    val groupIds = remember(favoriteGroups) { favoriteGroups.map { it.id } }
    val groupById = remember(favoriteGroups) { favoriteGroups.associateBy { it.id } }
    val itemKeys = remember(items) { items.map { it.key } }
    val itemCountByGroupId = remember(items) { items.groupingBy { it.groupId }.eachCount() }

    val groupsHeader = rememberGroupsHeaderModel(onCreateGroup = { showCreateGroup = true })
    val favoritesHeader = rememberFavoritesHeaderModel(itemCount = items.size)
    val groupModels = rememberFavoriteGroupRowModels(
        groups = favoriteGroups,
        itemCountByGroupId = itemCountByGroupId,
        onEditGroup = { group ->
            deleteGroup = false
            editingGroup = group
        },
        onDeleteGroup = { group ->
            deleteGroup = true
            editingGroup = group
        },
    )
    val itemModels = rememberFavoriteItemRowModels(
        items = items,
        groupById = groupById,
        onClickItem = { key -> groupingKey = key },
        onDeleteItem = { key -> deletingKey = key },
    )
    val itemByKey = remember(items) { items.associateBy { it.key } }

    // 拖动到屏幕上下边缘时自动翻页（收藏多的时候能一路拖下去）
    val listState = rememberLazyListState()
    val autoScroll = rememberEdgeAutoScroller(listState)
    // 仅在拖动手势回调中读取，用非可观察引用避免每次布局/滚动触发整页重组
    val viewportRef = remember { MutableRef(Rect.Zero) }

    val isBento = TrackrTheme.componentStyle == com.trackr.core.model.ComponentStyle.Bento
    val rowSpacing = if (isBento) 10.dp else 16.dp
    val groupContainer = if (isBento) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerLow
    val itemContainer = if (isBento) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            UserMessageHost(
                message = message,
                onResult = { key, _ -> onMessageShown(key) }
            )
        },
        topBar = {
            val doneLabel = stringResource(Res.string.action_done)
            TrackrTopBar(
                title = stringResource(FavoritesRes.string.fav_edit_title),
                bentoSubtitle = "GROUPS · LONG-PRESS TO REORDER",
                navigation = TrackrTopBarNavigation(
                    contentDescription = stringResource(Res.string.action_back),
                    onClick = { onEvent(FavoritesEditEvent.Back) },
                ),
                actions = listOf(
                    TrackrTopBarAction(
                        icon = Res.drawable.ic_check,
                        contentDescription = doneLabel,
                        label = doneLabel,
                        inverse = true,
                        onClick = { onEvent(FavoritesEditEvent.Done) },
                    )
                ),
                containerColor = MaterialTheme.colorScheme.surface,
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                // 视口边界：判断手指是不是拖到了上下边缘
                .onGloballyPositioned { viewportRef.value = it.boundsInWindow() },
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                end = 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(rowSpacing)
        ) {
            item(key = "groups_title") {
                if (isBento) {
                    DashboardSectionHeader(groupsHeader)
                } else {
                    SectionTitle(groupsHeader.title)
                }
            }

            item(key = "groups_card") {
                TrackrSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = groupContainer,
                    contentPadding = PaddingValues(0.dp)
                ) {
                    ReorderableColumn(
                        ids = groupIds,
                        onReorder = { onEvent(FavoritesEditEvent.ReorderGroups(it)) },
                        autoScroll = autoScroll,
                        viewportProvider = { viewportRef.value }
                    ) { id, handle, _ ->
                        val groupModel = groupModels[id] ?: return@ReorderableColumn
                        if (isBento) {
                            DashboardGroupRow(model = groupModel, handle = handle)
                        } else {
                            GroupRow(model = groupModel, handle = handle)
                        }
                    }

                    if (!isBento && favoriteGroups.isNotEmpty()) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }

                    if (!isBento) Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCreateGroup = true }
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("btn_create_favorite_group"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.ic_plus),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(FavoritesRes.string.fav_edit_new_group),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item(key = "favorites_title") {
                if (isBento) {
                    DashboardSectionHeader(favoritesHeader, Modifier.padding(top = 10.dp))
                } else {
                    SectionTitle(favoritesHeader.title)
                }
            }

            if (items.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(FavoritesRes.string.fav_edit_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
            } else {
                item(key = "favorites_card") {
                    TrackrSurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = itemContainer,
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        ReorderableColumn(
                            ids = itemKeys,
                            onReorder = { onEvent(FavoritesEditEvent.MoveItems(it)) },
                            autoScroll = autoScroll,
                            viewportProvider = { viewportRef.value }
                        ) { key, handle, lifted ->
                            val itemModel = itemModels[key] ?: return@ReorderableColumn
                            if (isBento) {
                                DashboardFavoriteRow(model = itemModel, handle = handle, lifted = lifted)
                            } else {
                                FavoriteRow(model = itemModel, handle = handle)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateGroup) {
        NameDialog(
            title = stringResource(FavoritesRes.string.fav_edit_new_group),
            initial = "",
            confirmLabel = stringResource(FavoritesRes.string.fav_edit_create),
            onDismiss = { showCreateGroup = false },
            onConfirm = { name, color ->
                showCreateGroup = false
                onEvent(FavoritesEditEvent.CreateGroup(name, color))
            }
        )
    }

    editingGroup?.let { group ->
        EditGroupDialog(
            group = group,
            deleteFirst = deleteGroup,
            count = items.count { it.groupId == group.id },
            onDismiss = {
                editingGroup = null
                deleteGroup = false
            },
            onSave = { name, color ->
                editingGroup = null
                onEvent(FavoritesEditEvent.RenameGroup(group.id, name))
                if (color != group.color) onEvent(FavoritesEditEvent.SetGroupColor(group.id, color))
            },
            onDelete = {
                editingGroup = null
                onEvent(FavoritesEditEvent.DeleteGroup(group.id))
            }
        )
    }

    val groupingItem = groupingKey?.let(itemByKey::get)
    if (groupingItem != null) {
        GroupPickerDialog(
            currentGroupId = groupingItem.groupId,
            groups = favoriteGroups,
            onDismiss = { groupingKey = null },
            onPick = { groupId ->
                groupingKey = null
                onEvent(FavoritesEditEvent.SetGroup(groupingItem.key, groupId))
            }
        )
    }

    val deletingModel = deletingKey?.let(itemModels::get)
    if (deletingModel != null) {
        AlertDialog(
            onDismissRequest = { deletingKey = null },
            title = { Text(stringResource(FavoritesRes.string.fav_edit_delete_route_title)) },
            text = { Text(stringResource(FavoritesRes.string.fav_edit_delete_route_body, deletingModel.classicTitle)) },
            confirmButton = {
                TextButton(onClick = {
                    deletingKey = null
                    onEvent(FavoritesEditEvent.DeleteItem(deletingModel.key))
                }) {
                    Text(stringResource(Res.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingKey = null }) { Text(stringResource(Res.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun DashboardSectionHeader(
    model: FavoritesEditSectionHeaderModel,
    modifier: Modifier = Modifier,
) {
    DashRow(modifier) {
        InstrumentLabel(model.bentoLabel, Modifier.weight(1f), size = 11)
        model.bentoCountText?.let { InstrumentLabel(it) }
        val actionLabel = model.actionLabel
        val onAction = model.onAction
        if (actionLabel != null && onAction != null) {
            DashChip(
                actionLabel,
                model.actionTestTag?.let { Modifier.testTag(it) } ?: Modifier,
                selected = true,
                onClick = onAction,
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun DashboardGroupRow(
    model: FavoriteGroupRowModel,
    handle: Modifier,
) {
    DashRow(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 12.dp)) {
        Box(
            handle.width(24.dp).height(44.dp).semantics { contentDescription = model.dragDescription },
            contentAlignment = Alignment.Center
        ) {
            SignalDot(model.color?.let { groupAccentColor(it) } ?: MaterialTheme.colorScheme.onSurface)
        }
        DashRow(Modifier.weight(1f)) {
            DashTitle(model.name, Modifier.weight(1f, fill = false))
            InstrumentLabel(model.bentoCountText)
        }
        DashIcon(
            Res.drawable.ic_edit,
            model.editDescription,
            Modifier.testTag("btn_edit_group_${model.id}"),
            size = 34,
            color = MaterialTheme.colorScheme.background,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = model.onEdit,
        )
        DashIcon(
            Res.drawable.ic_delete,
            model.deleteDescription,
            Modifier.testTag("btn_delete_group_${model.id}"),
            size = 34,
            color = MaterialTheme.colorScheme.background,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = model.onDelete,
        )
    }
    if (!model.isLast) {
        HorizontalDivider(
            Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.background
        )
    }
}

@Composable
private fun GroupRow(
    model: FavoriteGroupRowModel,
    handle: Modifier,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DragHandle(handle, model.dragDescription)
        Spacer(modifier = Modifier.width(8.dp))
        if (model.color != null) {
            GroupColorDot(model.color, modifier = Modifier.testTag("group_color_dot_${model.id}"))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = model.name,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                // 名字长也不换行：拖动排序按「第一行高度」算，行高得一致
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = model.classicCountText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = model.onEdit, modifier = Modifier.testTag("btn_edit_group_${model.id}")) {
            Icon(
                imageVector = vectorResource(Res.drawable.ic_edit),
                contentDescription = model.editDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** 一行收藏：把手 | 线路号（车）、路线图标或站图钉 | 主副文案 | 删除 */
@Composable
private fun FavoriteRow(
    model: FavoriteItemRowModel,
    handle: Modifier,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = model.onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("favorite_row_${model.key}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DragHandle(handle)
        Spacer(modifier = Modifier.width(8.dp))
        when (model.kind) {
            // 老收藏里可能没存到名字：退回线路号，避免只剩一个空徽标（issue #20）
            FavoriteRowKind.Stop -> LineBadge(name = model.badgeText)
            FavoriteRowKind.Route -> TrackrTheme.icons.Route(
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                size = 20.dp
            )
            // 收藏的站（issue #47）：绿色图钉，和首页一样
            FavoriteRowKind.Station -> Icon(
                imageVector = vectorResource(Res.drawable.ic_place),
                contentDescription = null,
                tint = TrackrTheme.colors.go,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = model.classicTitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = model.classicSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = model.onDelete, modifier = Modifier.testTag("btn_delete_favorite_${model.key}")) {
            Icon(
                imageVector = vectorResource(Res.drawable.ic_delete),
                contentDescription = model.deleteDescription,
                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun DashboardFavoriteRow(
    model: FavoriteItemRowModel,
    handle: Modifier,
    lifted: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val ink = if (lifted) colors.inverseOnSurface else colors.onSurface
    DashRow(
        Modifier.padding(vertical = 5.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(if (lifted) colors.inverseSurface else colors.surfaceContainer)
            .clickable(onClick = model.onClick).testTag("favorite_row_${model.key}")
            .heightIn(min = 66.dp).padding(horizontal = 6.dp),
        3
    ) {
        DragHandle(handle)
        Column(Modifier.weight(1f)) {
            DashRow {
                DashChip(model.badgeText, Modifier.widthIn(max = 86.dp), selected = !lifted && model.kind == FavoriteRowKind.Stop)
                DashTitle(model.bentoTitle, Modifier.weight(1f), 14, ink)
            }
            InstrumentLabel(model.bentoDetail, Modifier.padding(top = 4.dp), ink.copy(alpha = .65f))
        }
        DashChip(
            model.groupName,
            Modifier.widthIn(max = 78.dp),
            size = 10,
            dot = model.groupColor?.let { groupAccentColor(it) },
            background = ink.copy(alpha = .07f),
            ink = ink
        )
        DashIcon(
            Res.drawable.ic_delete,
            model.deleteDescription,
            Modifier.testTag("btn_delete_favorite_${model.key}"),
            size = 36,
            color = Color.Transparent,
            tint = ink.copy(alpha = .55f),
            onClick = model.onDelete,
        )
    }
}

/** 拖动把手：长按后上下拖。热区 36dp，比图标本身宽一点，好按 */
@Composable
private fun DragHandle(
    modifier: Modifier,
    description: String = stringResource(FavoritesRes.string.fav_edit_drag),
) {
    Box(modifier = modifier.size(36.dp), contentAlignment = Alignment.Center) {
        TrackrTheme.icons.DragGrip(
            contentDescription = description,
            // 拖拽是这一页唯一的排序入口，别用 outlineVariant（浅到看不见）
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.alpha(0.9f),
            size = 20.dp
        )
    }
}

/** 改分组：不分组 + 各个分组，当前那个打勾 */
@Composable
private fun GroupPickerDialog(
    currentGroupId: String?,
    groups: List<FavoriteGroup>,
    onDismiss: () -> Unit,
    onPick: (String?) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(FavoritesRes.string.fav_edit_group_picker_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                GroupOption(
                    name = stringResource(Res.string.group_none),
                    selected = currentGroupId == null,
                    testTag = "group_option_none",
                    onClick = { onPick(null) }
                )
                groups.forEach { group ->
                    GroupOption(
                        name = group.name,
                        selected = currentGroupId == group.id,
                        testTag = "group_option_${group.id}",
                        onClick = { onPick(group.id) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
        }
    )
}

@Composable
private fun GroupOption(
    name: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                imageVector = vectorResource(Res.drawable.ic_check),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun NameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String, GroupColor?) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial) }
    var color by remember { mutableStateOf<GroupColor?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(FavoritesRes.string.fav_edit_group_name)) },
                    placeholder = { Text(stringResource(FavoritesRes.string.fav_edit_group_name_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_group_name")
                )
                GroupColorSection(selected = color, onSelect = { color = it })
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.trim(), color) }, enabled = name.isNotBlank()) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
        }
    )
}

@Composable
private fun EditGroupDialog(
    deleteFirst: Boolean,
    group: FavoriteGroup,
    count: Int,
    onDismiss: () -> Unit,
    onSave: (String, GroupColor?) -> Unit,
    onDelete: () -> Unit
) {
    var name by remember(group.id) { mutableStateOf(group.name) }
    var color by remember(group.id) { mutableStateOf(group.color) }
    var confirmingDelete by remember { mutableStateOf(deleteFirst) }

    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { if (deleteFirst) onDismiss() else confirmingDelete = false },
            title = { Text(stringResource(FavoritesRes.string.fav_edit_delete_group_title, group.name)) },
            text = {
                Text(
                    if (count == 0) stringResource(FavoritesRes.string.fav_edit_delete_group_empty)
                    else stringResource(FavoritesRes.string.fav_edit_delete_group_body, count)
                )
            },
            confirmButton = {
                TextButton(onClick = onDelete) {
                    Text(stringResource(Res.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { if (deleteFirst) onDismiss() else confirmingDelete = false }) { Text(stringResource(Res.string.action_cancel)) }
            }
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(FavoritesRes.string.fav_edit_group_dialog_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(FavoritesRes.string.fav_edit_group_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    GroupColorSection(selected = color, onSelect = { color = it })
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = { confirmingDelete = true }) {
                        Text(stringResource(FavoritesRes.string.fav_edit_delete_this_group), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onSave(name.trim(), color) }, enabled = name.isNotBlank()) {
                    Text(stringResource(Res.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
            }
        )
    }
}

/** 分组对话框里的「颜色」一节：小标题 + 选色 */
@Composable
private fun GroupColorSection(selected: GroupColor?, onSelect: (GroupColor?) -> Unit) {
    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = stringResource(FavoritesRes.string.fav_edit_group_color),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(8.dp))
    GroupColorPicker(selected = selected, onSelect = onSelect)
}

/** 编辑收藏 Route：读状态、翻译事件 */
@Composable
fun FavoritesEditRoute(
    viewModel: FavoritesEditViewModel,
    navigator: TrackrNavigator,
    modifier: Modifier = Modifier
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val favoriteGroups by viewModel.favoriteGroups.collectAsStateWithLifecycle()
    val userMessages by viewModel.userMessages.collectAsStateWithLifecycle()
    val back = dropUnlessResumed { navigator.popChildPage() }

    FavoritesEditScreen(
        items = items,
        favoriteGroups = favoriteGroups,
        onEvent = { event ->
            when (event) {
                FavoritesEditEvent.Back, FavoritesEditEvent.Done -> back()
                is FavoritesEditEvent.CreateGroup -> viewModel.createFavoriteGroup(event.name, event.color)
                is FavoritesEditEvent.SetGroupColor -> viewModel.setFavoriteGroupColor(event.groupId, event.color)
                is FavoritesEditEvent.RenameGroup -> viewModel.renameFavoriteGroup(event.groupId, event.name)
                is FavoritesEditEvent.DeleteGroup -> viewModel.deleteFavoriteGroup(event.groupId)
                is FavoritesEditEvent.ReorderGroups -> viewModel.reorderFavoriteGroups(event.ids)
                is FavoritesEditEvent.SetGroup -> viewModel.setItemGroup(event.key, event.groupId)
                is FavoritesEditEvent.DeleteItem -> viewModel.removeItem(event.key)
                is FavoritesEditEvent.MoveItems -> viewModel.moveItems(event.keys)
            }
        },
        modifier = modifier,
        message = userMessages.firstOrNull(),
        onMessageShown = viewModel::onMessageShown
    )
}
