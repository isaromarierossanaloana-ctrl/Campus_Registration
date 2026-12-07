package com.example.campusregistration.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.campusregistration.data.PrintRequest
import com.example.campusregistration.ui.theme.CancelledBg
import com.example.campusregistration.ui.theme.CancelledFg
import com.example.campusregistration.ui.theme.InProgressBg
import com.example.campusregistration.ui.theme.InProgressFg
import com.example.campusregistration.ui.theme.PendingBg
import com.example.campusregistration.ui.theme.PendingFg
import com.example.campusregistration.ui.theme.ReadyBg
import com.example.campusregistration.ui.theme.ReadyFg

@Composable
fun StatusChip(request: PrintRequest) {
    val (label, bg, fg) = when {
        request.isCancelled -> Triple("CANCELLED", CancelledBg, CancelledFg)
        request.status == "pending" -> Triple("PENDING", PendingBg, PendingFg)
        request.status == "in_progress" -> Triple("IN PROGRESS", InProgressBg, InProgressFg)
        request.status == "ready" -> Triple("READY", ReadyBg, ReadyFg)
        else -> Triple(request.status.uppercase(), PendingBg, PendingFg)
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ErrorBanner(
    message: String,
    isConnectionError: Boolean,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CancelledBg),
        border = BorderStroke(1.dp, CancelledFg.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (isConnectionError) "Connection Error" else "Action Failed",
                color = CancelledFg,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = message,
                color = CancelledFg,
                style = MaterialTheme.typography.bodyMedium
            )
            if (onRetry != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onRetry,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CancelledFg),
                        border = BorderStroke(1.dp, CancelledFg)
                    ) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Retry")
                    }
                }
            }
        }
    }
}
