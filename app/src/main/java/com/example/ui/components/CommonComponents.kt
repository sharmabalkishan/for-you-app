package com.example.ui.components

import com.example.ui.theme.AppAppearance

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.MediaUtils
import com.example.ui.theme.PlayfairDisplayFontFamily
import com.example.ui.theme.AppearanceBorder as SoftLoveBorder
import com.example.ui.theme.AppearanceDarkText as SoftLoveDarkText
import com.example.ui.theme.AppearanceDeepPink as SoftLoveDeepPink
import com.example.ui.theme.AppearanceGradient as SoftLoveGradient
import com.example.ui.theme.AppearanceLightPink as SoftLoveLightPink
import com.example.ui.theme.SoftLoveOnlineGreen
import com.example.ui.theme.AppearancePrimaryPink as SoftLovePrimaryPink
import com.example.ui.theme.AppearanceSecondaryText as SoftLoveSecondaryText

enum class MainTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "HOME", Icons.Filled.Home, Icons.Outlined.Home),
    FRIENDS("friends", "FRIENDS", Icons.Filled.Group, Icons.Outlined.Group),
    REQUESTS("requests", "REQUESTS", Icons.Filled.PersonAdd, Icons.Outlined.PersonAdd),
    PROFILE("profile", "PROFILE", Icons.Filled.AccountCircle, Icons.Outlined.AccountCircle),
    SEARCH("search", "SEARCH", Icons.Filled.Search, Icons.Filled.Search),
    CREATE("create", "CREATE", Icons.Filled.Add, Icons.Filled.Add),
    CLIPS("clips", "CLIPS", Icons.Filled.PlayCircleOutline, Icons.Filled.PlayCircleOutline)
}

@Composable
fun ForYouBrandLogo(
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 30.dp else 36.dp)
                .clip(CircleShape)
                .background(SoftLoveGradient),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = "For You logo",
                tint = Color.White,
                modifier = Modifier.size(if (compact) 16.dp else 20.dp)
            )
        }
        Text(
            text = "FOR YOU",
            fontFamily = PlayfairDisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = if (compact) 18.sp else 22.sp,
            letterSpacing = 0.8.sp,
            color = SoftLoveDarkText,
            maxLines = 1
        )
    }
}

/**
 * Exact Main Header placement:
 * - EXTREME TOP LEFT: Plus (+) Create Post / Upload icon, followed by FOR YOU logo & identity.
 * - TOP RIGHT: Notification bell icon (with unread badge), followed by Chat bubble icon (with unread badge) at extreme top-right.
 */
@Composable
fun MainHeader(
    unreadMessages: Int,
    unreadNotifications: Int,
    onChatClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onCreatePostClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = AppAppearance.surfaceFor(Color.White)
    ) {
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val brand = com.example.core.OwnerAppControl.state.value
                if(brand.brandLogo.isNotEmpty()) {
                    UserAvatar(name=brand.brandName,photoUrl=brand.brandLogo,size=30.dp,modifier=Modifier.padding(start=8.dp))
                }
                Text(brand.brandName, fontFamily = PlayfairDisplayFontFamily, fontWeight = FontWeight.Bold,
                    fontSize = 28.sp, color = AppAppearance.accentFor(Color(0xFF302D28)), maxLines=1,
                    overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 8.dp))

                // TOP RIGHT: Notification bell icon
                Box(contentAlignment = Alignment.Center) {
                    IconButton(
                        onClick = onNotificationsClick,
                        modifier = Modifier.testTag("header_notifications_button")
                    ) {
                        Icon(
                            imageVector = if (unreadNotifications > 0) Icons.Filled.Notifications else Icons.Outlined.Notifications,
                            contentDescription = "Notifications",
                            tint = SoftLoveDarkText,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                    if (unreadNotifications > 0) {
                        UnreadBadge(
                            count = unreadNotifications,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = (-6).dp, y = 8.dp)
                        )
                    }
                }

                // EXTREME TOP RIGHT: Chat icon
                Box(contentAlignment = Alignment.Center) {
                    IconButton(
                        onClick = onChatClick,
                        modifier = Modifier.testTag("header_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Messages",
                            tint = AppAppearance.accentFor(Color(0xFF302D28)),
                            modifier = Modifier.size(23.dp)
                        )
                    }
                    if (unreadMessages > 0) {
                        UnreadBadge(
                            count = unreadMessages,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = (-6).dp, y = 8.dp)
                        )
                    }
                }
                IconButton(onClick = onCreatePostClick, modifier = Modifier.testTag("header_create_post_button")) {
                    Icon(Icons.Filled.Add, contentDescription = "Create post", tint = AppAppearance.accentFor(Color(0xFF302D28)))
                }
            }
            HorizontalDivider(thickness = 1.dp, color = AppAppearance.borderFor(Color(0xFFF0EDE9)))
        }
    }
}

@Composable
fun UnreadBadge(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(17.dp)
            .clip(CircleShape)
            .background(SoftLoveDeepPink)
            .border(1.dp, Color.White, CircleShape)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            color = Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/**
 * Exact Fixed Bottom Navigation Bar with EXACTLY FOUR items:
 * HOME, FRIENDS, REQUESTS, PROFILE.
 */
@Composable
fun MainBottomBar(
    currentTab: MainTab,
    pendingRequestsCount: Int,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
    profileName: String = "",
    profilePhotoUrl: String = ""
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = AppAppearance.surfaceFor(Color.White),
        shadowElevation = 6.dp
    ) {
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
            HorizontalDivider(thickness = 1.dp, color = SoftLoveBorder)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(MainTab.HOME, MainTab.SEARCH, MainTab.CREATE, MainTab.CLIPS, MainTab.PROFILE).forEach { tab ->
                    val selected = tab == currentTab
                    val tint by animateColorAsState(
                        targetValue = if (selected) AppAppearance.accentFor(Color(0xFF302D28)) else AppAppearance.mutedFor(Color(0xFF8B8378)),
                        label = "navTint"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .testTag("bottom_nav_${tab.route}")
                            .clickable { onSelectTab(tab) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .width(48.dp)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) AppAppearance.tintFor(Color(0xFFE7DED0)) else Color.Transparent),
                                contentAlignment = Alignment.Center
                            ) {
                                if (tab == MainTab.PROFILE && profileName.isNotBlank()) {
                                    UserAvatar(profileName, profilePhotoUrl, size = 25.dp)
                                } else Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                    tint = tint,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            if (tab == MainTab.REQUESTS && pendingRequestsCount > 0) {
                                UnreadBadge(
                                    count = pendingRequestsCount,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 2.dp, y = (-4).dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MainNavRail(
    currentTab: MainTab,
    pendingRequestsCount: Int,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationRail(
        modifier = modifier,
        containerColor = AppAppearance.surfaceFor(Color.White),
        contentColor = SoftLoveDarkText
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        listOf(MainTab.HOME, MainTab.SEARCH, MainTab.CREATE, MainTab.CLIPS, MainTab.PROFILE).forEach { tab ->
            val selected = tab == currentTab
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    Box {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label
                        )
                        if (tab == MainTab.REQUESTS && pendingRequestsCount > 0) {
                            UnreadBadge(
                                count = pendingRequestsCount,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 8.dp, y = (-6).dp)
                            )
                        }
                    }
                },
                label = { Text(tab.label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = SoftLoveDeepPink,
                    selectedTextColor = SoftLoveDeepPink,
                    indicatorColor = SoftLoveLightPink,
                    unselectedIconColor = SoftLoveSecondaryText,
                    unselectedTextColor = SoftLoveSecondaryText
                )
            )
        }
    }
}

@Composable
fun UserAvatar(
    name: String,
    photoUrl: String = "",
    @DrawableRes drawableRes: Int? = null,
    size: Dp = 44.dp,
    showOnline: Boolean = false,
    online: Boolean = false,
    showStoryRing: Boolean = false,
    modifier: Modifier = Modifier,
    storySeen: Boolean = false
) {
    val outerSize = if (showStoryRing) size + 6.dp else size
    Box(
        modifier = modifier.size(outerSize),
        contentAlignment = Alignment.Center
    ) {
        if (showStoryRing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(
                        Brush.sweepGradient(
                            if (storySeen) listOf(Color(0xFFD8D8D8), Color(0xFFD8D8D8)) else listOf(SoftLoveDeepPink, Color(0xFFF6B46C), SoftLovePrimaryPink, SoftLoveDeepPink)
                        )
                    )
                    .padding(2.5.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
        val innerModifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(SoftLoveLightPink)
            .border(1.dp, SoftLoveBorder, CircleShape)

        when {
            drawableRes != null -> {
                Image(
                    painter = painterResource(id = drawableRes),
                    contentDescription = "$name avatar",
                    modifier = innerModifier,
                    contentScale = ContentScale.Crop
                )
            }
            photoUrl.startsWith("data:image/") -> {
                val bitmap = remember(photoUrl) { MediaUtils.decodeDataUri(photoUrl)?.asImageBitmap() }
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "$name avatar",
                        modifier = innerModifier,
                        contentScale = ContentScale.Crop
                    )
                } else {
                    InitialsAvatar(name = name, modifier = innerModifier)
                }
            }
            photoUrl.startsWith("http") -> {
                AsyncImage(
                    model = photoUrl,
                    contentDescription = "$name avatar",
                    modifier = innerModifier,
                    contentScale = ContentScale.Crop
                )
            }
            else -> InitialsAvatar(name = name, modifier = innerModifier)
        }

        if (showOnline && online) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size.value * 0.27f).coerceIn(10f, 14f).dp)
                    .clip(CircleShape)
                    .background(SoftLoveOnlineGreen)
                    .border(2.dp, Color.White, CircleShape)
            )
        }
    }
}

@Composable
private fun InitialsAvatar(name: String, modifier: Modifier) {
    val initials = name.trim().split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "F" }
    Box(
        modifier = modifier.background(SoftLoveGradient),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )
    }
}

@Composable
fun MediaImage(
    mediaUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    onImageDimensions: ((Int, Int) -> Unit)? = null
) {
    if (mediaUrl.startsWith("data:image/")) {
        val bitmap = remember(mediaUrl) { MediaUtils.decodeDataUri(mediaUrl)?.asImageBitmap() }
        if (bitmap != null) {
            androidx.compose.runtime.LaunchedEffect(bitmap) {
                onImageDimensions?.invoke(bitmap.width, bitmap.height)
            }
            Image(
                bitmap = bitmap,
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale
            )
            return
        }
    }
    if (mediaUrl.startsWith("http") || mediaUrl.startsWith("content://")) {
        AsyncImage(
            model = mediaUrl,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale,
            onSuccess = { state ->
                val drawable = state.result.drawable
                if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
                    onImageDimensions?.invoke(drawable.intrinsicWidth, drawable.intrinsicHeight)
                }
            }
        )
    } else {
        Image(
            painter = painterResource(id = R.drawable.img_empty_love),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale
        )
    }
}

@Composable
fun AiBotBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = SoftLoveLightPink,
        border = BorderStroke(1.dp, SoftLovePrimaryPink.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = "AI Bot",
                tint = SoftLoveDeepPink,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = "AI Bot",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = SoftLoveDeepPink
            )
        }
    }
}

@Composable
fun PrimaryGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            disabledContainerColor = SoftLoveLightPink
        ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
        modifier = modifier.height(50.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (enabled) SoftLoveGradient
                    else Brush.horizontalGradient(listOf(SoftLoveLightPink, SoftLoveLightPink))
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                color = if (enabled) Color.White else SoftLoveSecondaryText,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = AppAppearance.surfaceFor(Color.White),
        border = BorderStroke(1.dp, SoftLoveBorder)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_love),
                contentDescription = title,
                modifier = Modifier
                    .fillMaxWidth(0.7f)
                    .height(140.dp)
                    .clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = SoftLoveDarkText,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = SoftLoveSecondaryText,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                PrimaryGradientButton(
                    text = actionLabel,
                    onClick = onAction,
                    modifier = Modifier.fillMaxWidth(0.72f)
                )
            }
        }
    }
}
