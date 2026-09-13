package com.summora.app.ui.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.summora.core.model.AppTheme
import com.summora.core.model.DownloadsPreference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileSheet(
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ProfileCardColor,
        contentColor = ProfilePrimaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("Edit Profile", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Display Name") },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ProfileAccentColor,
                    focusedLabelColor = ProfileAccentColor,
                    unfocusedTextColor = ProfilePrimaryText,
                    focusedTextColor = ProfilePrimaryText
                )
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = {
                    onSave(name)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = ProfileAccentColor)
            ) {
                Text("Save Changes", color = Color.White)
            }
        }
    }
}

@Composable
fun RadioDialog(
    title: String,
    options: List<String>,
    selectedOption: String,
    onOptionSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn {
                items(options) { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = (option == selectedOption),
                                onClick = {
                                    onOptionSelected(option)
                                    onDismiss()
                                }
                            )
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = (option == selectedOption),
                            onClick = null, // null recommended for accessibility with row click
                            colors = RadioButtonDefaults.colors(selectedColor = ProfileAccentColor)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(text = option, color = ProfilePrimaryText)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = ProfilePrimaryText)
            }
        },
        containerColor = ProfileCardColor,
        titleContentColor = ProfilePrimaryText,
        textContentColor = ProfilePrimaryText
    )
}
