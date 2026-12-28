package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.MediaUtils
import com.example.data.model.MemeCategories
import com.example.ui.MainViewModel
import com.example.ui.components.MediaImage
import com.example.ui.theme.AppearanceBorder as SoftLoveBorder
import com.example.ui.theme.AppearanceDarkText as SoftLoveDarkText
import com.example.ui.theme.AppearanceDeepPink as SoftLoveDeepPink
import com.example.ui.theme.AppearanceLightPink as SoftLoveLightPink
import com.example.ui.theme.AppearanceSecondaryText as SoftLoveSecondaryText
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IndianMemesSheet(
    viewModel: MainViewModel,
    onDismiss: () -> Unit,
    onSendSticker: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val favorites by viewModel.favoriteMemesState.collectAsStateWithLifecycle()

    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Trending") }

    val stickerPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaUtils.compressUriToDataUri(context, uri, maxDimension = 512, quality = 70)
                    .onSuccess { dataUri ->
                        val title = "$selectedCategory Meme"
                        viewModel.socialRepo.saveFavoriteMeme(title, selectedCategory, dataUri)
                        viewModel.showToast("Saved to Favorites! Tap to send.")
                    }
                    .onFailure { viewModel.showToast("Could not add sticker.") }
            }
        }
    }

    val filtered = remember(favorites, search, selectedCategory) {
        favorites.filter { m ->
            (search.isBlank() || m.title.contains(search, true)) &&
                (selectedCategory == "Trending" || m.category.equals(selectedCategory, true))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Indian Memes", style = MaterialTheme.typography.headlineMedium, color = SoftLoveDarkText)

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search Indian memes...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = SoftLoveDeepPink) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SoftLoveDeepPink,
                    unfocusedBorderColor = SoftLoveBorder
                ),
                modifier = Modifier.fillMaxWidth()
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(MemeCategories) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SoftLoveLightPink,
                            selectedLabelColor = SoftLoveDeepPink
                        )
                    )
                }
            }

            // Honest notice per specification: never fabricate fake meme results
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SoftLoveLightPink.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, SoftLoveBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "External Meme API Not Configured",
                        style = MaterialTheme.typography.titleSmall,
                        color = SoftLoveDeepPink
                    )
                    Text(
                        text = "Connect a licensed meme/GIF source to browse live online memes. You can add your own meme stickers below into Favorites and send them directly in chat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftLoveSecondaryText
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    stickerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, tint = SoftLoveDeepPink)
                Spacer(modifier = Modifier.padding(4.dp))
                Text("Add Meme Sticker to $selectedCategory", color = SoftLoveDeepPink, fontWeight = FontWeight.SemiBold)
            }

            if (filtered.isEmpty()) {
                Text(
                    text = "No saved stickers in \"$selectedCategory\" yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SoftLoveSecondaryText,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.height(220.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { meme ->
                        Surface(
                            modifier = Modifier.clickable { onSendSticker(meme.title, meme.mediaUrl) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SoftLoveBorder)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                MediaImage(
                                    mediaUrl = meme.mediaUrl,
                                    contentDescription = meme.title,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp)
                                        .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                                )
                                Text(meme.title, style = MaterialTheme.typography.labelSmall, color = SoftLoveDarkText, modifier = Modifier.padding(6.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
