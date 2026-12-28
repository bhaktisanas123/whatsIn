package com.whatsin.app.ui

import android.content.pm.ApplicationInfo
import android.util.Patterns
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.whatsin.app.network.AuthApi
import com.whatsin.app.network.AuthOutcome
import com.whatsin.app.network.UserProfile
import com.whatsin.app.ui.components.PopButton
import com.whatsin.app.ui.components.PopCard
import com.whatsin.app.ui.components.PopChip
import com.whatsin.app.ui.components.popIn
import com.whatsin.app.ui.theme.Ink
import com.whatsin.app.ui.theme.LocalWhatsInExtras
import com.whatsin.app.ui.theme.Mango
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PHONE_PATTERN = Regex("^[6-9]\\d{9}$")
private val GENDERS = listOf("Male", "Female", "Other")

/** "kaustubh  joshi" -> "Kaustubh Joshi" */
private fun tidyName(raw: String): String =
    raw.trim().split(Regex("\\s+")).joinToString(" ") { word ->
        word.replaceFirstChar { it.uppercase() }
    }

private fun ageFrom(year: Int, month: Int, day: Int): Int {
    val today = Calendar.getInstance()
    var age = today.get(Calendar.YEAR) - year
    val m = today.get(Calendar.MONTH)
    val d = today.get(Calendar.DAY_OF_MONTH)
    if (m < month || (m == month && d < day)) age -= 1
    return age
}

// ===========================================================================
// Create account
// ===========================================================================

@Composable
fun CreateAccountScreen(
    backendUrl: String,
    onBackendUrlChange: (String) -> Unit,
    onAuthSuccess: (token: String, user: UserProfile) -> Unit,
    onNavigateToLogin: () -> Unit,
    onBackToLanding: () -> Unit,
    modifier: Modifier = Modifier
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("") }
    var dobYear by remember { mutableStateOf<Int?>(null) }
    var dobMonth by remember { mutableStateOf<Int?>(null) }
    var dobDay by remember { mutableStateOf<Int?>(null) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    var showDobPicker by remember { mutableStateOf(false) }
    var showServerSettings by remember { mutableStateOf(false) }

    var nameError by remember { mutableStateOf<String?>(null) }
    var emailError by remember { mutableStateOf<String?>(null) }
    var phoneError by remember { mutableStateOf<String?>(null) }
    var genderError by remember { mutableStateOf<String?>(null) }
    var dobError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var confirmError by remember { mutableStateOf<String?>(null) }
    var serverError by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    val age: Int? = if (dobYear != null && dobMonth != null && dobDay != null) {
        ageFrom(dobYear!!, dobMonth!!, dobDay!!)
    } else null
    val dobIso: String = if (age != null) {
        String.format(Locale.US, "%04d-%02d-%02d", dobYear, dobMonth!! + 1, dobDay)
    } else ""
    val dobDisplay: String? = if (age != null) "$dobDay ${MONTH_NAMES[dobMonth!!]} $dobYear" else null

    fun validateAll(): Boolean {
        nameError = if (name.trim().length < 2) "Enter your full name (min 2 characters)" else null
        emailError = if (!Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
            "Enter a valid email address"
        } else null
        phoneError = if (!PHONE_PATTERN.matches(phone.trim())) {
            "Enter a valid 10-digit mobile number (starting with 6–9)"
        } else null
        genderError = if (gender.isEmpty()) "Please select your gender" else null
        dobError = when {
            age == null -> "Please select your date of birth"
            age < 1 || age > 120 -> "Please select a valid date of birth (age 1–120)"
            else -> null
        }
        passwordError = if (password.length < 6) "Password must be at least 6 characters" else null
        confirmError = if (confirmPassword != password) "Passwords do not match" else null

        return listOf(
            nameError, emailError, phoneError, genderError, dobError, passwordError, confirmError
        ).all { it == null }
    }

    if (showDobPicker) {
        DobPickerDialog(
            initialYear = dobYear,
            initialMonth = dobMonth,
            initialDay = dobDay,
            onDismiss = { showDobPicker = false },
            onConfirm = { y, m, d ->
                dobYear = y
                dobMonth = m
                dobDay = d
                dobError = null
                showDobPicker = false
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures(onTap = { focusManager.clearFocus() }) }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        AuthHeader(
            lead = "Let's get you",
            marked = "scanning.",
            subtitle = "A few quick details so your food verdicts fit you.",
            onBack = onBackToLanding,
            modifier = Modifier.popIn(0)
        )

        SectionCard(title = "Basic info", modifier = Modifier.popIn(1)) {
            PopField(
                value = name,
                onValueChange = { name = it; nameError = null },
                label = "Full name",
                error = nameError,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Next
                )
            )
            PopField(
                value = email,
                onValueChange = { email = it; emailError = null },
                label = "Email address",
                error = emailError,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next
                )
            )
            PopField(
                value = phone,
                onValueChange = { input ->
                    phone = input.filter { it.isDigit() }.take(10)
                    phoneError = null
                },
                label = "Phone number (10 digits)",
                error = phoneError,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Next
                )
            )
        }

        SectionCard(title = "About you", modifier = Modifier.popIn(2)) {
            Text(
                text = "Gender",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GENDERS.forEach { option ->
                    PopChip(
                        text = option,
                        selected = gender == option,
                        onClick = { gender = option; genderError = null; focusManager.clearFocus() },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            genderError?.let { FieldError(it) }

            Spacer(Modifier.height(4.dp))
            Text(
                text = "Date of birth",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            DobField(
                display = dobDisplay,
                age = age,
                error = dobError,
                onClick = {
                    focusManager.clearFocus()
                    showDobPicker = true
                }
            )
        }

        SectionCard(title = "Security", modifier = Modifier.popIn(3)) {
            PopField(
                value = password,
                onValueChange = { password = it; passwordError = null },
                label = "Password (min 6 characters)",
                error = passwordError,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next
                ),
                trailingIcon = {
                    TextButton(onClick = { showPassword = !showPassword }) {
                        Text(if (showPassword) "Hide" else "Show")
                    }
                }
            )
            PopField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it; confirmError = null },
                label = "Confirm password",
                error = confirmError,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() })
            )
        }

        AnimatedVisibility(
            visible = serverError != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            ErrorBanner(serverError.orEmpty())
        }

        PopButton(
            text = "Create account",
            onClick = {
                serverError = null
                if (!validateAll()) return@PopButton
                focusManager.clearFocus()
                isLoading = true
                scope.launch {
                    val outcome = AuthApi.register(
                        baseUrl = backendUrl,
                        name = tidyName(name),
                        email = email,
                        phone = phone,
                        gender = gender,
                        dob = dobIso,
                        password = password
                    )
                    isLoading = false
                    when (outcome) {
                        is AuthOutcome.Success -> onAuthSuccess(outcome.token, outcome.user)
                        is AuthOutcome.Failure -> serverError = outcome.message
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .popIn(4),
            loading = isLoading,
            glitter = true
        )
        SlowServerHint(isLoading)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Already have an account?",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = onNavigateToLogin) {
                Text("Log in", style = MaterialTheme.typography.labelLarge)
            }
        }

        if (isDebugBuild()) {
            ServerUrlToggle(
                backendUrl = backendUrl,
                onBackendUrlChange = onBackendUrlChange,
                expanded = showServerSettings,
                onToggle = { showServerSettings = !showServerSettings }
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

// ===========================================================================
// Login
// ===========================================================================

@Composable
fun LoginScreen(
    backendUrl: String,
    onBackendUrlChange: (String) -> Unit,
    onAuthSuccess: (token: String, user: UserProfile) -> Unit,
    onNavigateToRegister: () -> Unit,
    onBackToLanding: () -> Unit,
    modifier: Modifier = Modifier
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showServerSettings by remember { mutableStateOf(false) }

    var emailError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var serverError by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    fun submit() {
        serverError = null
        emailError = if (!Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
            "Enter a valid email address"
        } else null
        passwordError = if (password.isEmpty()) "Enter your password" else null
        if (emailError != null || passwordError != null) return

        focusManager.clearFocus()
        isLoading = true
        scope.launch {
            val outcome = AuthApi.login(backendUrl, email, password)
            isLoading = false
            when (outcome) {
                is AuthOutcome.Success -> onAuthSuccess(outcome.token, outcome.user)
                is AuthOutcome.Failure -> serverError = outcome.message
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures(onTap = { focusManager.clearFocus() }) }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        AuthHeader(
            lead = "Welcome",
            marked = "back.",
            subtitle = "Log in to keep scanning smarter.",
            onBack = onBackToLanding,
            modifier = Modifier.popIn(0)
        )

        SectionCard(title = "Your account", modifier = Modifier.popIn(1)) {
            PopField(
                value = email,
                onValueChange = { email = it; emailError = null },
                label = "Email address",
                error = emailError,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next
                )
            )
            PopField(
                value = password,
                onValueChange = { password = it; passwordError = null },
                label = "Password",
                error = passwordError,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                trailingIcon = {
                    TextButton(onClick = { showPassword = !showPassword }) {
                        Text(if (showPassword) "Hide" else "Show")
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = serverError != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            ErrorBanner(serverError.orEmpty())
        }

        PopButton(
            text = "Log in",
            onClick = { submit() },
            modifier = Modifier
                .fillMaxWidth()
                .popIn(2),
            loading = isLoading,
            glitter = true
        )
        SlowServerHint(isLoading)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "New to WhatsIn?",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = onNavigateToRegister) {
                Text("Create account", style = MaterialTheme.typography.labelLarge)
            }
        }

        if (isDebugBuild()) {
            ServerUrlToggle(
                backendUrl = backendUrl,
                onBackendUrlChange = onBackendUrlChange,
                expanded = showServerSettings,
                onToggle = { showServerSettings = !showServerSettings }
            )
        }
    }
}

// ===========================================================================
// Shared pieces
// ===========================================================================

@Composable
private fun AuthHeader(
    lead: String,
    marked: String,
    subtitle: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val x = LocalWhatsInExtras.current
    val cs = MaterialTheme.colorScheme
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onBack)
                .padding(vertical = 8.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("←", style = MaterialTheme.typography.titleMedium, color = cs.onBackground)
            Spacer(Modifier.width(8.dp))
            Text("Back", style = MaterialTheme.typography.labelLarge, color = cs.onBackground)
        }
        Text(
            text = buildAnnotatedString {
                append(lead)
                append("\n")
                withStyle(SpanStyle(background = x.marker, color = Ink)) { append(" $marked ") }
            },
            style = MaterialTheme.typography.displaySmall,
            color = cs.onBackground
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyLarge,
            color = cs.onSurfaceVariant
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    PopCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun PopField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: String?,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    val x = LocalWhatsInExtras.current
    val cs = MaterialTheme.colorScheme
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { msg -> { Text(msg) } },
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        textStyle = MaterialTheme.typography.bodyLarge,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = cs.primary,
            unfocusedBorderColor = x.border.copy(alpha = 0.7f),
            errorBorderColor = cs.error,
            focusedContainerColor = cs.surface,
            unfocusedContainerColor = cs.surface,
            errorContainerColor = cs.surface,
            focusedLabelColor = cs.primary,
            unfocusedLabelColor = cs.onSurfaceVariant,
            cursorColor = cs.primary
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun DobField(
    display: String?,
    age: Int?,
    error: String?,
    onClick: () -> Unit
) {
    val x = LocalWhatsInExtras.current
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .background(cs.surface, shape)
                .border(
                    width = if (error != null) 2.dp else 1.5.dp,
                    color = if (error != null) cs.error else x.border.copy(alpha = 0.7f),
                    shape = shape
                )
                .clip(shape)
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = display ?: "Select date of birth",
                style = MaterialTheme.typography.bodyLarge,
                color = if (display == null) cs.onSurfaceVariant else cs.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (age != null) {
                Box(
                    modifier = Modifier
                        .background(Mango, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "Age $age",
                        style = MaterialTheme.typography.labelLarge,
                        color = Ink
                    )
                }
            } else {
                Text("Pick", style = MaterialTheme.typography.labelLarge, color = cs.primary)
            }
        }
        error?.let { FieldError(it, modifier = Modifier.padding(start = 16.dp, top = 4.dp)) }
    }
}

@Composable
private fun FieldError(message: String, modifier: Modifier = Modifier) {
    Text(
        text = message,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
        modifier = modifier
    )
}

@Composable
private fun ErrorBanner(message: String) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(cs.errorContainer, shape)
            .border(2.dp, cs.error, shape)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(cs.error, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text("!", color = cs.onError, style = MaterialTheme.typography.labelLarge)
        }
        Text(
            text = message,
            color = cs.onErrorContainer,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
    }
}

/** Shown if the server takes a while (free hosting sleeps when idle). */
@Composable
private fun SlowServerHint(isLoading: Boolean) {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(isLoading) {
        slow = false
        if (isLoading) {
            delay(6000)
            slow = true
        }
    }
    AnimatedVisibility(visible = isLoading && slow) {
        Text(
            text = "Waking the server up… the first request after a quiet spell can take up to a minute.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun isDebugBuild(): Boolean {
    val context = LocalContext.current
    return (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
}

@Composable
private fun ServerUrlToggle(
    backendUrl: String,
    onBackendUrlChange: (String) -> Unit,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = onToggle) {
            Text(if (expanded) "Hide developer server URL" else "Developer: change server URL")
        }
        if (expanded) {
            PopField(
                value = backendUrl,
                onValueChange = onBackendUrlChange,
                label = "FastAPI server URL",
                error = null,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    keyboardType = KeyboardType.Uri
                )
            )
        }
    }
}
