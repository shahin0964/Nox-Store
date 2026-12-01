package com.nox.store.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import com.nox.store.R
import com.nox.store.data.model.AppItem
import com.nox.store.data.model.Review
import com.nox.store.data.model.ReviewsState
import com.nox.store.data.repository.ReviewsRepository
import com.nox.store.ui.theme.NoxStar
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Play Store style "Ratings and reviews" block for the app page. */
@Composable
fun ReviewsSection(
    app: AppItem,
    repository: ReviewsRepository,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val allStates by repository.states.collectAsState()
    val state = allStates[app.packageName] ?: ReviewsState()

    LaunchedEffect(app.packageName) { repository.load(app.packageName) }

    var dialogRating by remember { mutableIntStateOf(0) }
    var showDialog by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }

    val thanksText = stringResource(R.string.reviews_thanks)
    val savedLocalText = stringResource(R.string.reviews_saved_local)

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = stringResource(R.string.reviews_title),
            subtitle = if (repository.isOnline) null else stringResource(R.string.reviews_local_note)
        )

        // Summary: big average + distribution bars
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (state.summary.count > 0) DecimalFormat("0.0").format(state.summary.average) else "–",
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface
                )
                StarRow(rating = state.summary.average, sizeDp = 14)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.reviews_count, state.summary.count),
                    fontSize = 12.sp,
                    color = colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(24.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (stars in 5 downTo 1) {
                    val count = state.summary.distribution.getOrElse(stars - 1) { 0 }
                    val fraction = if (state.summary.count > 0) count.toFloat() / state.summary.count else 0f
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "$stars",
                            fontSize = 12.sp,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(14.dp)
                        )
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = colorScheme.primary,
                            trackColor = colorScheme.surfaceContainerHigh
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Rate this app
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Text(
                text = if (state.myReview != null) stringResource(R.string.reviews_your_review)
                else stringResource(R.string.reviews_rate_this),
                style = MaterialTheme.typography.titleMedium.copy(color = colorScheme.onSurface)
            )
            Text(
                text = stringResource(R.string.reviews_rate_sub),
                fontSize = 12.sp,
                color = colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                val current = state.myReview?.rating ?: 0
                for (i in 1..5) {
                    Icon(
                        imageVector = if (i <= current) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = "$i",
                        tint = if (i <= current) NoxStar else colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                dialogRating = i
                                showDialog = true
                            }
                            .padding(8.dp)
                    )
                }
            }
            if (state.myReview != null) {
                Spacer(modifier = Modifier.height(6.dp))
                ReviewItem(review = state.myReview, highlight = true)
            }
        }

        // List of reviews
        val others = state.reviews.filter { it.deviceId != repository.deviceId && (it.comment.isNotBlank()) }
        if (state.isLoading && state.reviews.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        } else if (others.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            val visible = if (showAll) others else others.take(3)
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                visible.forEach { review ->
                    ReviewItem(review = review)
                }
            }
            if (others.size > 3) {
                Text(
                    text = if (showAll) stringResource(R.string.reviews_show_less)
                    else stringResource(R.string.reviews_see_all, others.size),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.primary,
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showAll = !showAll }
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                )
            }
        }
    }

    if (showDialog) {
        WriteReviewDialog(
            appName = app.name,
            initialRating = dialogRating,
            initialName = repository.savedUserName,
            initialComment = state.myReview?.comment.orEmpty(),
            isSubmitting = state.isSubmitting,
            onDismiss = { showDialog = false },
            onSubmit = { rating, name, comment ->
                repository.submit(
                    packageName = app.packageName,
                    rating = rating,
                    comment = comment,
                    userName = name,
                    appVersion = app.installedVersionName ?: app.latestVersionName
                ) { ok ->
                    Toast.makeText(
                        context,
                        if (ok) thanksText else savedLocalText,
                        Toast.LENGTH_SHORT
                    ).show()
                }
                showDialog = false
            }
        )
    }
}

@Composable
private fun StarRow(rating: Float, sizeDp: Int) {
    Row {
        for (i in 1..5) {
            Icon(
                imageVector = if (rating >= i - 0.25f) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                contentDescription = null,
                tint = if (rating >= i - 0.25f) NoxStar else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(sizeDp.dp)
            )
        }
    }
}

@Composable
private fun ReviewItem(review: Review, highlight: Boolean = false) {
    val colorScheme = MaterialTheme.colorScheme
    val date = remember(review.createdAt) {
        if (review.createdAt > 0) SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(review.createdAt))
        else ""
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (highlight) colorScheme.primary.copy(alpha = 0.08f) else Color.Transparent)
            .padding(if (highlight) 12.dp else 0.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(colorScheme.primary.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = review.userName.firstOrNull()?.uppercase() ?: "N",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = review.userName,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StarRow(rating = review.rating.toFloat(), sizeDp = 12)
            if (date.isNotBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = date, fontSize = 12.sp, color = colorScheme.onSurfaceVariant)
            }
        }
        if (review.comment.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = review.comment,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WriteReviewDialog(
    appName: String,
    initialRating: Int,
    initialName: String,
    initialComment: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (rating: Int, name: String, comment: String) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    var rating by remember { mutableIntStateOf(initialRating.coerceIn(1, 5)) }
    var name by remember { mutableStateOf(initialName) }
    var comment by remember { mutableStateOf(initialComment) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.reviews_dialog_title, appName),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    for (i in 1..5) {
                        Icon(
                            imageVector = if (i <= rating) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = "$i",
                            tint = if (i <= rating) NoxStar else colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable { rating = i }
                                .padding(6.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(stringResource(R.string.reviews_your_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it.take(ReviewsRepository.MAX_COMMENT) },
                    label = { Text(stringResource(R.string.reviews_comment_hint)) },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                    supportingText = {
                        Text("${comment.length}/${ReviewsRepository.MAX_COMMENT}")
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(rating, name, comment) },
                enabled = !isSubmitting
            ) {
                Text(stringResource(R.string.reviews_post), fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.reviews_cancel))
            }
        }
    )
}
