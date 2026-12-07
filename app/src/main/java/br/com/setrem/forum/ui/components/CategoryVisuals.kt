package br.com.setrem.forum.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Agriculture
import androidx.compose.material.icons.outlined.AssignmentInd
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.ui.graphics.vector.ImageVector

/** Ícone de cada categoria, para a tela Explorar e o feed por categoria. */
fun categoryIcon(id: String): ImageVector = when (id) {
    "matricula" -> Icons.Outlined.AssignmentInd
    "financeiro" -> Icons.Outlined.Payments
    "ead" -> Icons.Outlined.Computer
    "biblioteca" -> Icons.Outlined.LocalLibrary
    "estagio" -> Icons.Outlined.WorkOutline
    "ti" -> Icons.Outlined.Code
    "administracao" -> Icons.Outlined.BarChart
    "agro" -> Icons.Outlined.Agriculture
    "saude" -> Icons.Outlined.HealthAndSafety
    "educacao" -> Icons.Outlined.AutoStories
    "direito" -> Icons.Outlined.Gavel
    "eventos" -> Icons.Outlined.Celebration
    else -> Icons.Outlined.Forum
}
