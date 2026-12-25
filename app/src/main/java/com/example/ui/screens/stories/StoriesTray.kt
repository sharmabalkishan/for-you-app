package com.example.ui.screens.stories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.StoryV2
import com.example.data.model.UserProfile
import com.example.data.repository.StoryV2Repository
import com.example.ui.components.UserAvatar

@Composable
fun StoriesTray(
    me: UserProfile, stories: List<StoryV2>, repository: StoryV2Repository,
    onCompose: () -> Unit, onOpen: (List<StoryV2>, Int) -> Unit
) {
    var clock by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(15_000); clock = System.currentTimeMillis() } }
    val active = stories.filter { it.isActive(clock) }
    val seen = remember(me.userId) { mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(active.map { it.id }) {
        for (story in active.filter { it.authorId != me.userId && it.id !in seen }) {
            seen[story.id] = repository.seen(story.id, me.userId)
        }
    }
    val own = active.filter { it.authorId == me.userId }.sortedBy { it.createdAt?.seconds ?: 0L }
    val groups = active.filter { it.authorId != me.userId }.groupBy { it.authorId }.values
        .sortedWith(compareBy<List<StoryV2>> { group -> group.all { seen[it.id] == true } }
            .thenByDescending { group -> group.maxOf { it.createdAt?.seconds ?: 0L } })
        .map { it.sortedBy { story -> story.createdAt?.seconds ?: 0L } }
    val sequence = own + groups.flatten()
    fun open(group: List<StoryV2>) {
        val first = group.firstOrNull { seen[it.id] != true } ?: group.firstOrNull() ?: return
        val index = sequence.indexOfFirst { it.id == first.id }
        if (index >= 0) { seen[first.id] = true; onOpen(sequence,index) }
    }
    Surface(color = Color(0xFFFFFCF7), shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)) {
        LazyRow(contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            item(key = "own") {
                Column(Modifier.width(72.dp).clickable { if (own.isEmpty()) onCompose() else open(own) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        StoryRing(me.fullName, me.photoUrl, own.isNotEmpty(), own.isNotEmpty())
                        Box(Modifier.size(24.dp).clip(CircleShape).background(Color(0xFF846B5A)).clickable(onClick = onCompose), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Add, "Add story", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                    Text("Your story", fontSize = 11.sp, maxLines = 1)
                }
            }
            items(groups, key = { it.first().authorId }) { group ->
                val author = group.first()
                val unseen = group.any { seen[it.id] != true }
                Column(Modifier.width(72.dp).clickable { open(group) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    StoryRing(author.authorName, author.authorAvatar, true, unseen)
                    Text(author.authorUsername.ifBlank { author.authorName }, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable private fun StoryRing(name: String, photo: String, hasStory: Boolean, unseen: Boolean) {
    val ring = if (unseen) Brush.sweepGradient(listOf(Color(0xFFB9694D), Color(0xFFDBA568), Color(0xFF764E66), Color(0xFFB9694D)))
        else Brush.linearGradient(listOf(Color(0xFFA6A19B),Color(0xFFD9D4CE)))
    Box(Modifier.size(62.dp).then(if(hasStory) Modifier.border(2.dp, ring, CircleShape) else Modifier).padding(5.dp), contentAlignment = Alignment.Center) {
        UserAvatar(name, photo, size = 52.dp)
    }
}
