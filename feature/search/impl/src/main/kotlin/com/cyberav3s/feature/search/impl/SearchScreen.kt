package com.cyberav3s.feature.search.impl

import com.cyberav3s.core.designsystem.component.FilesLoadingState
import com.cyberav3s.core.designsystem.icon.FilesIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.ui.FileRow

@Composable
internal fun SearchScreen(
    uiState: SearchUiState,
    onAction: (SearchAction) -> Unit,
    onBack: () -> Unit,
    onFileClick: (FileItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().background(FilesTheme.colors.bgApp).imePadding()) {
        SearchBar(uiState.query, onAction, onBack)
        when {
            uiState.query.isBlank() -> RecentSearches(uiState.recents, onAction)
            else -> {
                FilterChips(uiState, onAction)
                when (val r = uiState.results) {
                    SearchResults.Idle -> Unit
                    SearchResults.Loading -> FilesLoadingState()
                    SearchResults.Empty -> Box(Modifier.fillMaxSize().padding(bottom = 64.dp), Alignment.Center) {
                        FilesHero(FilesIcons.Search, stringResource(R.string.search_no_results_title), stringResource(R.string.search_no_results_body))
                    }
                    is SearchResults.Found -> LazyColumn(
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp),
                    ) {
                        items(r.items, key = { it.path }) { item -> FileRow(item, onClick = { onFileClick(item) }) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchBar(query: String, onAction: (SearchAction) -> Unit, onBack: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val colors = FilesTheme.colors
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).heightIn(min = 52.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilesIconButton(FilesIcons.Back, stringResource(R.string.search_back), onBack)
        BasicTextField(
            value = query,
            onValueChange = { onAction(SearchAction.QueryChanged(it)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textPrimary),
            cursorBrush = SolidColor(colors.brand),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onAction(SearchAction.Submit) }),
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp).focusRequester(focus),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(stringResource(R.string.search_placeholder), style = MaterialTheme.typography.bodyLarge, color = colors.textTertiary)
                    inner()
                }
            },
        )
        if (query.isNotEmpty()) FilesIconButton(FilesIcons.Close, stringResource(R.string.search_clear), { onAction(SearchAction.QueryChanged("")) })
    }
}

@Composable
private fun FilterChips(state: SearchUiState, onAction: (SearchAction) -> Unit) {
    val colors = FilesTheme.colors
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(SearchFilter.entries) { filter ->
            val selected = filter in state.filters
            val (icon, label) = when (filter) {
                SearchFilter.Image -> FilesIcons.Image to R.string.search_filter_image
                SearchFilter.Video -> FilesIcons.Video to R.string.search_filter_video
                SearchFilter.Music -> FilesIcons.Audio to R.string.search_filter_music
                SearchFilter.Documents -> FilesIcons.Document to R.string.search_filter_documents
                SearchFilter.Code -> FilesIcons.Code to R.string.search_filter_code
                SearchFilter.Svg -> FilesIcons.Svg to R.string.search_filter_svg
                SearchFilter.Contacts -> FilesIcons.Contacts to R.string.search_filter_contacts
            }
            Row(
                Modifier.heightIn(min = 32.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .background(if (selected) colors.brand else colors.surface)
                    .clickable(role = Role.Checkbox, onClick = { onAction(SearchAction.FilterToggled(filter)) })
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilesIcon(icon, null, Modifier.size(16.dp), tint = if (selected) colors.onBrand else colors.textPrimary)
                Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = if (selected) colors.onBrand else colors.textPrimary)
            }
        }
    }
}

@Composable
private fun RecentSearches(recents: List<String>, onAction: (SearchAction) -> Unit) {
    if (recents.isEmpty()) return
    val colors = FilesTheme.colors
    LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.search_recent), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Text(
                    stringResource(R.string.search_clear_history), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary,
                    modifier = Modifier.clip(CircleShape).clickable(role = Role.Button) { onAction(SearchAction.ClearHistory) }.padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
        }
        items(recents, key = { it }) { q ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onAction(SearchAction.RecentClicked(q)) },
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilesIcon(FilesIcons.Recent, null, Modifier.size(20.dp), tint = colors.textSecondary)
                Text(q, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                FilesIconButton(FilesIcons.Close, stringResource(R.string.search_remove_recent), { onAction(SearchAction.RecentRemoved(q)) })
            }
        }
    }
}
