package com.pawar47.scanly.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pawar47.scanly.R
import com.pawar47.scanly.core.designsystem.ScanlyTheme
import com.pawar47.scanly.core.designsystem.components.Glyph
import com.pawar47.scanly.core.designsystem.components.SAlertDialog
import com.pawar47.scanly.core.designsystem.components.SEmptyState
import com.pawar47.scanly.core.designsystem.components.SIconButton
import com.pawar47.scanly.core.designsystem.components.SInputDialog
import com.pawar47.scanly.core.designsystem.components.SListItem
import com.pawar47.scanly.core.designsystem.components.SLoadingState
import com.pawar47.scanly.core.designsystem.components.SPill
import com.pawar47.scanly.core.designsystem.components.SSheet
import com.pawar47.scanly.core.designsystem.components.SText
import com.pawar47.scanly.core.designsystem.components.ScanlyIcon
import com.pawar47.scanly.di.AppContainer
import com.pawar47.scanly.domain.model.DocumentFilter
import com.pawar47.scanly.domain.model.DocumentSort

/**
 * The document library: search, filter, sort, grid/list layouts, multi-select and bulk
 * actions. Selection is a first-class mode rather than a long-press menu so that moving,
 * duplicating or deleting several documents stays predictable.
 */
@Composable
fun LibraryScreen(
    container: AppContainer,
    onOpenDocument: (Long) -> Unit,
    onScan: () -> Unit,
    viewModel: LibraryViewModel = viewModel(factory = LibraryViewModel.factory(container)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = ScanlyTheme.colors
    val spacing = ScanlyTheme.spacing

    var showSortSheet by remember { mutableStateOf(false) }
    var showMoveSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Expanded windows get two panes: the filters become a rail, and the documents keep the
        // rest. A single column stretched across a tablet put a 2-column grid of covers on 1200 dp
        // and pushed every control to the far edge, which is neither easier to read nor to reach.
        val expanded = maxWidth >= EXPANDED_BREAKPOINT
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.page, vertical = spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.selection.isNotEmpty()) {
                    SText(
                        text = stringResource(R.string.documents_selected, state.selection.size),
                        style = ScanlyTheme.typography.title,
                        color = colors.ink,
                        modifier = Modifier.weight(1f),
                    )
                    SIconButton(
                        glyph = Glyph.Check,
                        contentDescription = stringResource(R.string.action_select_all),
                        onClick = { viewModel.selectAll() },
                    )
                    SIconButton(
                        glyph = Glyph.Close,
                        contentDescription = stringResource(R.string.action_close),
                        onClick = { viewModel.clearSelection() },
                    )
                } else {
                    SText(
                        text = stringResource(R.string.documents_title),
                        style = ScanlyTheme.typography.title,
                        color = colors.ink,
                        modifier = Modifier.weight(1f),
                    )
                    SIconButton(
                        glyph = if (state.layout == DocumentLayout.Grid) Glyph.ListView else Glyph.Grid,
                        contentDescription = stringResource(
                            if (state.layout == DocumentLayout.Grid) {
                                R.string.documents_layout_list
                            } else {
                                R.string.documents_layout_grid
                            },
                        ),
                        onClick = { viewModel.toggleLayout() },
                    )
                }
            }

            SearchField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier.padding(horizontal = spacing.page),
            )

            Spacer(Modifier.height(spacing.md))

            val documents: @Composable () -> Unit = {
                LibraryDocuments(
                    state = state,
                    onOpenDocument = onOpenDocument,
                    onScan = onScan,
                    onToggleSelection = viewModel::toggleSelection,
                    onStartSelection = viewModel::startSelection,
                )
            }

            if (expanded) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LibraryFilterRail(
                        state = state,
                        onFilter = viewModel::setFilter,
                        onSort = { showSortSheet = true },
                        modifier = Modifier.padding(start = spacing.page, end = spacing.sm),
                    )
                    Box(modifier = Modifier.weight(1f)) { documents() }
                }
            } else {
                LibraryFilterRow(
                    state = state,
                    onFilter = viewModel::setFilter,
                    onSort = { showSortSheet = true },
                )
                Spacer(Modifier.height(spacing.md))
                Box(modifier = Modifier.weight(1f)) { documents() }
            }
        }

        if (state.selection.isNotEmpty()) {
            SelectionBar(
                inTrash = state.filter == DocumentFilter.Trash,
                onFavourite = { viewModel.setFavourite(state.selection, true) },
                onMove = { showMoveSheet = true },
                onDuplicate = { viewModel.duplicate(state.selection) },
                onExport = { showExportSheet = true },
                onRestore = { viewModel.restore(state.selection) },
                onDelete = { confirmDelete = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = spacing.page, vertical = 100.dp),
            )
        }
    }

    if (showSortSheet) {
        SSheet(onDismiss = { showSortSheet = false }) {
            SText(
                text = stringResource(R.string.documents_sort),
                style = ScanlyTheme.typography.section,
                modifier = Modifier.padding(horizontal = spacing.xl),
            )
            Spacer(Modifier.height(spacing.sm))
            val options = listOf(
                DocumentSort.DateNewest to R.string.sort_date_newest,
                DocumentSort.DateOldest to R.string.sort_date_oldest,
                DocumentSort.NameAZ to R.string.sort_name_az,
                DocumentSort.NameZA to R.string.sort_name_za,
                DocumentSort.SizeLarge to R.string.sort_size_large,
                DocumentSort.SizeSmall to R.string.sort_size_small,
            )
            options.forEach { (sort, labelRes) ->
                SListItem(
                    title = stringResource(labelRes),
                    glyph = if (state.sort == sort) Glyph.Check else null,
                    onClick = {
                        viewModel.setSort(sort)
                        showSortSheet = false
                    },
                )
            }
            Spacer(Modifier.height(spacing.sm))
        }
    }

    if (showMoveSheet) {
        SSheet(onDismiss = { showMoveSheet = false }) {
            SText(
                text = stringResource(R.string.action_move),
                style = ScanlyTheme.typography.section,
                modifier = Modifier.padding(horizontal = spacing.xl),
            )
            Spacer(Modifier.height(spacing.sm))
            SListItem(
                title = stringResource(R.string.filter_all),
                glyph = Glyph.Documents,
                onClick = {
                    viewModel.moveToFolder(state.selection, null)
                    showMoveSheet = false
                },
            )
            state.folders.forEach { folder ->
                SListItem(
                    title = folder.name,
                    subtitle = stringResource(R.string.count_documents, folder.documentCount),
                    glyph = Glyph.Folder,
                    onClick = {
                        viewModel.moveToFolder(state.selection, folder.id)
                        showMoveSheet = false
                    },
                )
            }
            SListItem(
                title = stringResource(R.string.settings_new_folder),
                glyph = Glyph.FolderPlus,
                onClick = {
                    showMoveSheet = false
                    showNewFolder = true
                },
            )
        }
    }

    if (showExportSheet) {
        SSheet(onDismiss = { showExportSheet = false }) {
            SText(
                text = stringResource(R.string.export_title),
                style = ScanlyTheme.typography.section,
                modifier = Modifier.padding(horizontal = spacing.xl),
            )
            Spacer(Modifier.height(spacing.sm))
            SListItem(
                title = stringResource(R.string.export_pdf),
                subtitle = stringResource(R.string.export_pdf_body),
                glyph = Glyph.Pdf,
                enabled = !state.busy,
                onClick = {
                    showExportSheet = false
                    viewModel.exportPdf(state.selection)
                },
            )
            SListItem(
                title = stringResource(R.string.export_searchable),
                subtitle = stringResource(R.string.export_searchable_body),
                glyph = Glyph.TextScan,
                enabled = !state.busy,
                onClick = {
                    showExportSheet = false
                    viewModel.exportSearchablePdf(state.selection)
                },
            )
            SListItem(
                title = stringResource(R.string.export_jpeg),
                subtitle = stringResource(R.string.export_image_body),
                glyph = Glyph.ImageText,
                enabled = !state.busy,
                onClick = {
                    showExportSheet = false
                    viewModel.exportImages(state.selection, png = false, zip = false)
                },
            )
            SListItem(
                title = stringResource(R.string.export_png),
                subtitle = stringResource(R.string.export_png_body),
                glyph = Glyph.Layers,
                enabled = !state.busy,
                onClick = {
                    showExportSheet = false
                    viewModel.exportImages(state.selection, png = true, zip = false)
                },
            )
            SListItem(
                title = stringResource(R.string.export_zip),
                subtitle = stringResource(R.string.export_zip_body),
                glyph = Glyph.Compress,
                enabled = !state.busy,
                onClick = {
                    showExportSheet = false
                    viewModel.exportImages(state.selection, png = false, zip = true)
                },
            )
            SListItem(
                title = stringResource(R.string.export_text),
                subtitle = stringResource(R.string.export_text_body),
                glyph = Glyph.TextScan,
                enabled = !state.busy,
                onClick = {
                    showExportSheet = false
                    viewModel.exportText(state.selection)
                },
            )
            Spacer(Modifier.height(spacing.md))
        }
    }

    if (showNewFolder) {
        SInputDialog(
            title = stringResource(R.string.settings_new_folder),
            confirmLabel = stringResource(R.string.action_save),
            placeholder = stringResource(R.string.settings_folder_name),
            onConfirm = { name -> viewModel.createFolder(name) },
            onDismiss = { showNewFolder = false },
        )
    }

    if (confirmDelete) {
        SAlertDialog(
            title = stringResource(R.string.action_delete),
            message = stringResource(R.string.documents_delete_message, state.selection.size),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                if (state.filter == DocumentFilter.Trash) {
                    viewModel.deleteForever(state.selection)
                } else {
                    viewModel.moveToTrash(state.selection)
                }
                confirmDelete = false
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** Material's expanded breakpoint: 840 dp is the width at which a two-pane layout earns its keep. */
private val EXPANDED_BREAKPOINT = 840.dp

/** The filter facets, in the order the row and the rail both show them. */
private val LIBRARY_FILTERS: List<Pair<DocumentFilter, Int>> = listOf(
    DocumentFilter.All to R.string.filter_all,
    DocumentFilter.Favourites to R.string.filter_favourites,
    DocumentFilter.Scanned to R.string.filter_scanned,
    DocumentFilter.Imported to R.string.filter_imported,
    DocumentFilter.Trash to R.string.filter_trash,
)

/** The filters as a row, for compact and medium windows. */
@Composable
private fun LibraryFilterRow(
    state: LibraryUiState,
    onFilter: (DocumentFilter) -> Unit,
    onSort: () -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = ScanlyTheme.spacing.page),
        horizontalArrangement = Arrangement.spacedBy(ScanlyTheme.spacing.sm),
    ) {
        items(LIBRARY_FILTERS) { (filter, labelRes) ->
            SPill(
                text = stringResource(labelRes),
                selected = state.filter == filter,
                onClick = { onFilter(filter) },
            )
        }
        item {
            SPill(
                text = stringResource(R.string.documents_sort),
                selected = false,
                leadingGlyph = Glyph.Sort,
                onClick = onSort,
            )
        }
    }
}

/** The same filters as a navigation rail, which is what makes the expanded layout two panes. */
@Composable
private fun LibraryFilterRail(
    state: LibraryUiState,
    onFilter: (DocumentFilter) -> Unit,
    onSort: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(ScanlyTheme.spacing.xs),
        horizontalAlignment = Alignment.Start,
    ) {
        LIBRARY_FILTERS.forEach { (filter, labelRes) ->
            SPill(
                text = stringResource(labelRes),
                selected = state.filter == filter,
                onClick = { onFilter(filter) },
            )
        }
        SPill(
            text = stringResource(R.string.documents_sort),
            selected = false,
            leadingGlyph = Glyph.Sort,
            onClick = onSort,
        )
    }
}

/**
 * The documents pane: loading, the three empty states, the grid and the list.
 *
 * One composable rather than a block inside the screen, because the expanded layout composes it
 * beside the filter rail and the compact one below the filter row: the same content, two frames.
 */
@Composable
private fun LibraryDocuments(
    state: LibraryUiState,
    onOpenDocument: (Long) -> Unit,
    onScan: () -> Unit,
    onToggleSelection: (Long) -> Unit,
    onStartSelection: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = ScanlyTheme.spacing
    Box(modifier = modifier.fillMaxSize()) {
        when {
            state.loading -> SLoadingState()
            state.documents.isEmpty() && state.filter == DocumentFilter.Trash -> SEmptyState(
                glyph = Glyph.Trash,
                title = stringResource(R.string.filter_trash),
                body = stringResource(R.string.documents_empty_body),
            )
            state.documents.isEmpty() && state.query.isNotBlank() -> SEmptyState(
                glyph = Glyph.Search,
                title = stringResource(R.string.documents_no_results_title),
                body = stringResource(R.string.documents_no_results_body),
            )
            state.documents.isEmpty() -> SEmptyState(
                glyph = Glyph.Documents,
                title = stringResource(R.string.documents_empty_title),
                body = stringResource(R.string.documents_empty_body),
                actionLabel = stringResource(R.string.home_scan_headline),
                onAction = onScan,
            )
            state.layout == DocumentLayout.Grid -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(
                    start = spacing.page,
                    end = spacing.page,
                    top = spacing.xs,
                    bottom = 120.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                items(state.documents, key = { it.id }) { document ->
                    DocumentCard(
                        document = document,
                        onClick = {
                            if (state.selection.isEmpty()) {
                                onOpenDocument(document.id)
                            } else {
                                onToggleSelection(document.id)
                            }
                        },
                        onLongClick = { onStartSelection(document.id) },
                        selectionMode = state.selection.isNotEmpty(),
                        selected = state.selection.contains(document.id),
                        layout = DocumentLayout.Grid,
                    )
                }
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(
                    start = spacing.page,
                    end = spacing.page,
                    top = spacing.xs,
                    bottom = 120.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                items(state.documents, key = { it.id }) { document ->
                    DocumentCard(
                        document = document,
                        onClick = {
                            if (state.selection.isEmpty()) {
                                onOpenDocument(document.id)
                            } else {
                                onToggleSelection(document.id)
                            }
                        },
                        onLongClick = { onStartSelection(document.id) },
                        selectionMode = state.selection.isNotEmpty(),
                        selected = state.selection.contains(document.id),
                        layout = DocumentLayout.List,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ScanlyTheme.colors
    val shape = RoundedCornerShape(ScanlyTheme.radii.md)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.hairline, shape)
            .padding(horizontal = ScanlyTheme.spacing.md, vertical = ScanlyTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ScanlyIcon(glyph = Glyph.Search, tint = colors.inkTertiary, size = 18.dp)
        Spacer(Modifier.width(ScanlyTheme.spacing.sm))
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                SText(
                    text = stringResource(R.string.documents_search_hint),
                    style = ScanlyTheme.typography.body,
                    color = colors.inkTertiary,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = ScanlyTheme.typography.body.copy(color = colors.ink),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            SIconButton(
                glyph = Glyph.Close,
                contentDescription = stringResource(R.string.action_close),
                onClick = { onValueChange("") },
                surfaceSize = 30.dp,
                glyphSize = 14.dp,
            )
        }
    }
}

@Composable
private fun SelectionBar(
    inTrash: Boolean,
    onFavourite: () -> Unit,
    onMove: () -> Unit,
    onDuplicate: () -> Unit,
    onExport: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ScanlyTheme.colors
    val shape = RoundedCornerShape(ScanlyTheme.radii.lg)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.ink)
            .padding(horizontal = ScanlyTheme.spacing.sm, vertical = ScanlyTheme.spacing.xs),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (inTrash) {
            BarAction(Glyph.CheckCircle, stringResource(R.string.action_restore), onRestore)
        } else {
            BarAction(Glyph.Star, stringResource(R.string.action_favourite), onFavourite)
            BarAction(Glyph.Move, stringResource(R.string.action_move), onMove)
            BarAction(Glyph.Download, stringResource(R.string.action_export), onExport)
            BarAction(Glyph.Duplicate, stringResource(R.string.action_duplicate), onDuplicate)
        }
        BarAction(
            Glyph.Trash,
            stringResource(R.string.action_delete),
            onDelete,
            tint = colors.danger,
        )
    }
}

@Composable
private fun BarAction(
    glyph: Glyph,
    label: String,
    onClick: () -> Unit,
    tint: Color? = null,
) {
    val colors = ScanlyTheme.colors
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        ScanlyIcon(
            glyph = glyph,
            // The icon's description is merged into the clickable node, so TalkBack reads
            // "Favourite, button". Passing null here — which this bar did — left five unnamed
            // buttons in a row: the action was only discoverable by sight.
            contentDescription = label,
            tint = tint ?: colors.surface,
            size = 21.dp,
        )
    }
}
