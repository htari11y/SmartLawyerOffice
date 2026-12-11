package com.smartlawyer.office.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun DraftingScreen(
    country: String,
    jurisdiction: String,
    caseFacts: String,
    onCountryChanged: (String) -> Unit,
    onJurisdictionChanged: (String) -> Unit,
    onFactsChanged: (String) -> Unit,
    onRequestDraft: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("إعداد مسودة قانونية", style = MaterialTheme.typography.headlineSmall)
        Text(
            "هذه واجهة إدخال فقط. لا تُنشأ مسودة حتى يُربط محرك الصياغة بمصادر قانونية موثقة.",
            style = MaterialTheme.typography.bodyMedium
        )
        OutlinedTextField(
            value = country,
            onValueChange = onCountryChanged,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("الدولة") },
            singleLine = true
        )
        OutlinedTextField(
            value = jurisdiction,
            onValueChange = onJurisdictionChanged,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("الاختصاص القضائي") },
            singleLine = true
        )
        OutlinedTextField(
            value = caseFacts,
            onValueChange = onFactsChanged,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("وقائع القضية") },
            minLines = 5
        )
        Button(
            onClick = onRequestDraft,
            enabled = country.isNotBlank() &&
                jurisdiction.isNotBlank() &&
                caseFacts.isNotBlank()
        ) {
            Text("طلب إعداد مسودة")
        }
    }
}
