package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huagong.erp.nativeapp.AppGraph
import kotlinx.coroutines.launch

/**
 * 修改密码页：支持两种模式
 * - forced = true：首次登录或管理员重置密码后的强制拦截页（不可跳过，改密成功自动重登换取新 Token）
 * - forced = false：从“我的”进入的自愿改密页（可返回）
 */
@Composable
fun ChangePasswordScreen(forced: Boolean, onDone: () -> Unit) {
    val api = AppGraph.api
    val session = AppGraph.session
    val scope = rememberCoroutineScope()

    var oldPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showOld by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }

    fun passwordEye(visible: Boolean, onToggle: () -> Unit): @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                contentDescription = if (visible) "隐藏密码" else "显示密码",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }

    fun submit() {
        if (submitting) return
        if (oldPassword.isBlank()) {
            error = "请输入当前密码（或初始密码）"
            return
        }
        if (newPassword.length < 8 || newPassword.length > 64) {
            error = "新密码长度需为 8–64 位，建议字母+数字组合"
            return
        }
        if (newPassword == oldPassword) {
            error = "新密码不能与当前密码相同"
            return
        }
        if (newPassword != confirmPassword) {
            error = "两次输入的新密码不一致"
            return
        }
        submitting = true
        error = null
        val loginUser = session.userName
        scope.launch {
            try {
                api.changePassword(oldPassword.trim(), newPassword)
                session.updateMustChangePassword(false)
                // 服务端改密会拉黑旧 Token，用新密码静默重登换取新会话
                val result = runCatchingUi { api.login(loginUser, newPassword) }.getOrNull()
                if (result?.token != null && result.mfaRequired != true) {
                    session.saveLogin(result, loginUser)
                    runCatchingUi { session.saveUserInfo(api.userInfo()) }
                    onDone()
                } else {
                    // 开启了二次验证（MFA）时回登录页完成完整验证
                    session.clearLogin()
                    onDone()
                }
            } catch (e: Exception) {
                error = when {
                    e.message?.contains("原密码") == true -> "当前密码不正确，请核对后重试"
                    else -> e.message ?: "修改密码失败，请稍后重试"
                }
            } finally {
                submitting = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.lg)
    ) {
        if (!forced) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (!submitting) onDone() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
                Text("修改登录密码", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        }

        Appear {
            GradientHero {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (forced) Icons.Outlined.Shield else Icons.Outlined.LockReset,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(Modifier.width(AppSpacing.md))
                    Column {
                        Text(
                            if (forced) "请先设置新密码" else "账号安全",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (forced) "首次登录或密码被管理员重置后，需设置专属新密码以保障数据安全"
                            else "定期更换密码可以防止他人冒用您的账号",
                            color = Color.White.copy(alpha = 0.88f),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        AppCard {
            Column(
                Modifier.padding(AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                Text("设置登录密码", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                AppTextField(
                    value = oldPassword,
                    onChange = { oldPassword = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = if (forced) "当前密码 / 初始密码" else "当前密码",
                    placeholder = if (forced) "请输入当前使用的密码" else "请输入原登录密码",
                    leadingIcon = Icons.Filled.Lock,
                    trailingIcon = passwordEye(showOld) { showOld = !showOld },
                    visualTransformation = if (showOld) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next)
                )
                AppTextField(
                    value = newPassword,
                    onChange = { newPassword = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = "新密码",
                    placeholder = "8–64 位，建议字母与数字组合",
                    leadingIcon = Icons.Filled.Lock,
                    trailingIcon = passwordEye(showNew) { showNew = !showNew },
                    visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next)
                )
                AppTextField(
                    value = confirmPassword,
                    onChange = { confirmPassword = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = "确认新密码",
                    placeholder = "再次输入新密码",
                    leadingIcon = Icons.Filled.Lock,
                    trailingIcon = passwordEye(showConfirm) { showConfirm = !showConfirm },
                    visualTransformation = if (showConfirm) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    isError = confirmPassword.isNotEmpty() && confirmPassword != newPassword,
                    supportingText = if (confirmPassword.isNotEmpty() && confirmPassword != newPassword) "两次输入的密码不一致" else null
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = AppAccent.Emerald,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "修改成功后将自动保持登录，无需重新输入",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (error != null) {
            BannerCard(text = error!!, icon = Icons.Outlined.LockReset, accent = MaterialTheme.colorScheme.error)
        }

        PrimaryButton(
            text = if (submitting) "正在修改…" else "确认修改并进入",
            loading = submitting,
            enabled = !submitting,
            onClick = { submit() }
        )

        if (forced) {
            TextButton(
                onClick = {
                    session.clearLogin()
                },
                enabled = !submitting,
                modifier = Modifier.fillMaxWidth()
            ) { Text("暂不修改，退出登录") }
        }
    }
}
