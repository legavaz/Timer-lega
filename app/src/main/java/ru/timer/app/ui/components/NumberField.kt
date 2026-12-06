package ru.timer.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ru.timer.app.R
import ru.timer.app.domain.model.ProgramValidationError

@Composable
fun NumberField(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    range: IntRange,
    step: Int,
    error: ProgramValidationError? = null,
    modifier: Modifier = Modifier,
) {
    var text by remember { mutableStateOf(value.toString()) }

    LaunchedEffect(value) {
        if (text.toIntOrNull() != value) {
            text = value.toString()
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = {
                    val next = (value - step).coerceIn(range)
                    text = next.toString()
                    onValueChange(next)
                },
                modifier = Modifier.width(56.dp),
            ) {
                Text("−", style = MaterialTheme.typography.titleLarge)
            }

            Spacer(Modifier.width(8.dp))

            OutlinedTextField(
                value = text,
                onValueChange = { input ->
                    if (input.length <= 4 && input.all(Char::isDigit)) {
                        text = input
                        input.toIntOrNull()?.let { parsed ->
                            onValueChange(parsed)
                        }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focusState ->
                        if (!focusState.isFocused) text = value.toString()
                    },
                singleLine = true,
                textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = error != null,
            )

            Spacer(Modifier.width(8.dp))

            OutlinedButton(
                onClick = {
                    val next = (value + step).coerceIn(range)
                    text = next.toString()
                    onValueChange(next)
                },
                modifier = Modifier.width(56.dp),
            ) {
                Text("+", style = MaterialTheme.typography.titleLarge)
            }
        }
        if (error != null) {
            Text(
                text = programErrorMessage(error),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp),
            )
        }
    }
}

@Composable
fun programErrorMessage(error: ProgramValidationError): String = stringResource(
    when (error) {
        ProgramValidationError.NameBlank -> R.string.error_name_blank
        ProgramValidationError.NameTooLong -> R.string.error_name_too_long
        ProgramValidationError.NameInvalidCharacters -> R.string.error_name_characters
        ProgramValidationError.DuplicateName -> R.string.error_duplicate_name
        ProgramValidationError.PrepareOutOfRange -> R.string.error_prepare_range
        ProgramValidationError.WorkOutOfRange -> R.string.error_work_range
        ProgramValidationError.RestOutOfRange -> R.string.error_rest_range
        ProgramValidationError.RoundsOutOfRange -> R.string.error_rounds_range
    },
)
