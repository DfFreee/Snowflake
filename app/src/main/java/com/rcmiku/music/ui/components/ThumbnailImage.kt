package com.rcmiku.music.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.rcmiku.music.constants.GridThumbnailHeight
import com.rcmiku.music.constants.ListThumbnailSize
import com.rcmiku.music.constants.PlaylistThumbnailSize
import com.rcmiku.music.constants.ThumbnailCornerRadius
import com.rcmiku.music.utils.CoverImageSize
import com.rcmiku.music.utils.toCoverImageUrl

@Composable
fun rememberCrossfadeImageRequest(data: Any?, durationMs: Int = 180): ImageRequest {
    val context = LocalContext.current
    return ImageRequest.Builder(context)
        .data(data)
        .crossfade(durationMs)
        .build()
}

@Composable
fun ListThumbnailImage(url: Any?, modifier: Modifier = Modifier) =
    AsyncImage(
        model = rememberCrossfadeImageRequest(url.toCoverImageUrl(CoverImageSize.LIST)),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .clip(RoundedCornerShape(ThumbnailCornerRadius))
            .size(ListThumbnailSize)
    )

@Composable
fun GridThumbnailImage(url: Any?, modifier: Modifier = Modifier) =
    AsyncImage(
        model = rememberCrossfadeImageRequest(url.toCoverImageUrl(CoverImageSize.GRID)),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .clip(RoundedCornerShape(ThumbnailCornerRadius))
            .size(GridThumbnailHeight)
    )

@Composable
fun PlaylistThumbnailImage(url: Any?, modifier: Modifier = Modifier) =
    AsyncImage(
        model = rememberCrossfadeImageRequest(url.toCoverImageUrl(CoverImageSize.DETAIL)),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .clip(RoundedCornerShape(ThumbnailCornerRadius))
            .size(PlaylistThumbnailSize)
    )

@Composable
fun RadioThumbnailImage(url: Any?, modifier: Modifier = Modifier) =
    AsyncImage(
        model = rememberCrossfadeImageRequest(url.toCoverImageUrl(CoverImageSize.DETAIL)),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .clip(CircleShape)
            .size(PlaylistThumbnailSize)
    )
