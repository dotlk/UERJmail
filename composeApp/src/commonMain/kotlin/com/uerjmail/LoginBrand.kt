package com.uerjmail

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import uerjmail.composeapp.generated.resources.Res
import uerjmail.composeapp.generated.resources.uerj_logo

@Composable
fun LoginBrand(modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            painter = painterResource(Res.drawable.uerj_logo),
            contentDescription = "Marca oficial da Universidade do Estado do Rio de Janeiro",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(width = 108.dp, height = 118.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "UERJ Mail",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(5.dp))
        Text(
            "Seu e-mail institucional, em um s\u00F3 lugar.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
