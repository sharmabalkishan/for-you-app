package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Post
import com.example.data.model.UiState
import com.example.data.repository.HiddenPostMarker
import com.example.data.repository.HiddenPostRepository
import com.example.ui.MainViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable internal fun HiddenPostsSettings(vm: MainViewModel, uid: String, availablePosts: List<Post>) {
    val repository = remember(vm) { HiddenPostRepository(vm.socialRepo.firestoreDb) }
    val scope = rememberCoroutineScope()
    var retry by remember(uid) { mutableIntStateOf(0) }
    val flow = remember(uid, retry) {
        flow { emitAll(repository.observe(uid)) }
            .map<List<HiddenPostMarker>, UiState<List<HiddenPostMarker>>> { UiState.Success(it) }
            .onStart { emit(UiState.Loading) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(UiState.Error("Could not load hidden posts. Try again."))
            }
    }
    val state by flow.collectAsStateWithLifecycle(initialValue = UiState.Loading)
    var restoring by remember(uid) { mutableStateOf<String?>(null) }
    var message by remember(uid) { mutableStateOf<String?>(null) }
    val previews = remember(availablePosts) { availablePosts.associateBy { it.id } }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Posts you chose not to see in your feed. Restoring a post removes only its hidden marker. It may appear again if you still have access.",
                style = MaterialTheme.typography.bodyMedium)
        }
        message?.let { value -> item { Text(value, color = ProfileAccent) } }
        when (val current = state) {
            UiState.Loading -> item { CircularProgressIndicator(Modifier.size(28.dp)) }
            is UiState.Error -> item {
                Text("Could not load hidden posts.", color = ProfileAccent)
                TextButton(onClick = { retry++ }) { Text("Retry") }
            }
            is UiState.Success -> {
                if (current.data.isEmpty()) item { Text("No hidden posts.") }
                items(current.data, key = { it.postId }) { marker ->
                    val post = previews[marker.postId]
                    Surface(shape = RoundedCornerShape(16.dp), color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFE9DDE5)), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(post?.authorName?.takeIf { it.isNotBlank() } ?: "Previously hidden post", fontWeight = FontWeight.SemiBold)
                                if (marker.hiddenAtMillis > 0) Text("Hidden " + DateFormat.getDateInstance().format(Date(marker.hiddenAtMillis)), style = MaterialTheme.typography.bodySmall)
                                else Text("Hidden from feed", style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(enabled = restoring == null, onClick = {
                                restoring = marker.postId
                                message = null
                                scope.launch {
                                    try {
                                        repository.restore(uid, marker.postId).getOrThrow()
                                        message = "Post restored to eligible feed results."
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        message = "Could not restore this post. Retry."
                                    } finally { restoring = null }
                                }
                            }) { Text(if (restoring == marker.postId) "Restoring..." else "Restore") }
                        }
                    }
                }
            }
        }
    }
}
