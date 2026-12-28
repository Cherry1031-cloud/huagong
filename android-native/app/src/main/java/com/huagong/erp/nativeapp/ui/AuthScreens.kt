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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.BuildConfig
import com.huagong.erp.nativeapp.data.ApiException
import kotlinx.coroutines.launch

@Composable
fun SetupScreen(initial: String, onSaved: () -> Unit) {
    var input by rememberSaveable { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xxl),
            verticalArrangement = Arrangement.Center
        ) {
            Appear {
                GradientHero(corner = 28.dp, contentPadding = androidx.compose.foundation.layout.PaddingValues(24.dp)) {
                    Column {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Store, contentDescription = null, tint = Color.White)
                        }
                        Spacer(Modifier.height(AppSpacing.md))
                        Text(
                            "山东宇硕化工有限公司",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(Modifier.height(AppSpacing.xs))
                        Text(
                            "首次使用请填写服务器地址",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.86f)
                        )
                    }
                }
            }
            Spacer(Modifier.height(AppSpacing.lg))
            Appear(delayMillis = 80) {
                AppCard {
                    Column(
                        Modifier.padding(AppSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                    ) {
                        AppTextField(
                            value = input,
                            onChange = { input = it; error = null },
                            modifier = Modifier.fillMaxWidth(),
                            label = "服务器地址",
                            placeholder = "https://59.110.41.207",
                            leadingIcon = Icons.Default.Store,
                            isError = error != null,
                            supportingText = error,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Done
                            )
                        )
                        Text(
                            "HTTPS：https://59.110.41.207（不要带 :8080）\nHTTP：http://192.168.1.10:8080\n不需要填写 /api/v1；保存前先用手机浏览器确认能打开",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        PrimaryButton(
                            text = "保存并进入登录",
                            onClick = {
                                val normalized = normalizeServer(input)
                                if (normalized == null) {
                                    error = "请输入 http:// 或 https:// 开头的地址"
                                } else {
                                    AppGraph.session.setServer(normalized)
                                    onSaved()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LoginScreen(onChangeServer: () -> Unit) {
    val session = AppGraph.session
    val api = AppGraph.api
    val scope = rememberCoroutineScope()

    var userName by rememberSaveable { mutableStateOf(session.userName) }
    var password by remember { mutableStateOf("") }
    var mfaCode by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var mfaToken by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xxl),
            verticalArrangement = Arrangement.Center
        ) {
            Appear {
                GradientHero(corner = 28.dp, contentPadding = androidx.compose.foundation.layout.PaddingValues(24.dp)) {
                    Column {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Store, contentDescription = null, tint = Color.White)
                        }
                        Spacer(Modifier.height(AppSpacing.md))
                        Text(
                            "山东宇硕化工有限公司",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(Modifier.height(AppSpacing.xs))
                        Text(
                            "登录后使用客户、合同、审批、考勤",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.86f)
                        )
                        Spacer(Modifier.height(AppSpacing.md))
                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                            GlassTag("客户管理")
                            GlassTag("考勤打卡")
                            GlassTag("审批协同")
                        }
                    }
                }
            }
            Spacer(Modifier.height(AppSpacing.lg))

            Appear(delayMillis = 80) {
                AppCard {
                    Column(
                        Modifier.padding(AppSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                    ) {
                        if (mfaToken == null) {
                            Text(
                                "账号登录",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            AppTextField(
                                value = userName,
                                onChange = { userName = it; error = null },
                                modifier = Modifier.fillMaxWidth(),
                                label = "用户名",
                                placeholder = "请输入账号",
                                leadingIcon = Icons.Default.Person,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                            )
                            AppTextField(
                                value = password,
                                onChange = { password = it; error = null },
                                modifier = Modifier.fillMaxWidth(),
                                label = "密码",
                                placeholder = "请输入登录密码",
                                leadingIcon = Icons.Default.Lock,
                                trailingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .clickable { showPassword = !showPassword },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            if (showPassword) Icons.Outlined.VisibilityOff
                                            else Icons.Outlined.Visibility,
                                            contentDescription = if (showPassword) "隐藏密码" else "显示密码",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                visualTransformation = if (showPassword) {
                                    androidx.compose.ui.text.input.VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Next
                                )
                            )
                            if (error != null) {
                                NoticeCard(error!!, Icons.Outlined.Warning, AppAccent.Rose)
                            }
                            Spacer(Modifier.height(AppSpacing.xs))
                            PrimaryButton(
                                text = if (loading) "登录中…" else "登录",
                                loading = loading,
                                enabled = !loading,
                                onClick = {
                                    if (userName.isBlank() || password.isBlank()) {
                                        error = "请输入用户名和密码"
                                        return@PrimaryButton
                                    }
                                    loading = true
                                    error = null
                                    scope.launch {
                                        try {
                                            val result = api.login(
                                                userName.trim(),
                                                password
                                            )
                                            when {
                                                result.mfaRequired == true && !result.mfaToken.isNullOrBlank() ->
                                                    mfaToken = result.mfaToken
                                                !result.token.isNullOrBlank() -> {
                                                    session.saveLogin(result, userName.trim())
                                                }
                                                else -> error = "登录失败，请重试"
                                            }
                                        } catch (e: Exception) {
                                            error = friendlyError(e)
                                        } finally {
                                            loading = false
                                        }
                                    }
                                }
                            )
                        } else {
                            Text(
                                "安全验证",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "请输入手机验证器中的 6 位验证码",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            AppTextField(
                                value = mfaCode,
                                onChange = { mfaCode = it.take(6); error = null },
                                modifier = Modifier.fillMaxWidth(),
                                label = "动态验证码",
                                placeholder = "6 位数字验证码",
                                leadingIcon = Icons.Default.Lock,
                                isError = error != null,
                                supportingText = error,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.NumberPassword,
                                    imeAction = ImeAction.Done
                                )
                            )
                            PrimaryButton(
                                text = if (loading) "验证中…" else "验证并登录",
                                loading = loading,
                                enabled = !loading,
                                onClick = {
                                    if (mfaCode.length < 6) {
                                        error = "请输入 6 位验证码"
                                        return@PrimaryButton
                                    }
                                    loading = true
                                    error = null
                                    scope.launch {
                                        try {
                                            val result = api.verifyMfa(mfaToken!!, mfaCode)
                                            session.saveLogin(result, userName.trim())
                                        } catch (e: Exception) {
                                            error = friendlyError(e)
                                        } finally {
                                            loading = false
                                        }
                                    }
                                }
                            )
                            TextButton(
                                onClick = { mfaToken = null; mfaCode = ""; error = null },
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text("返回重新登录")
                            }
                        }
                    }
                }
            }

            // 正式包不向员工展示服务器地址；调试包保留，方便实施切环境。
            if (BuildConfig.DEBUG) {
                Spacer(Modifier.height(AppSpacing.xl))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        session.serverUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.width(AppSpacing.xs))
                    TextButton(onClick = onChangeServer) { Text("修改") }
                }
            }
        }
    }
}

private fun normalizeServer(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return null
    val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
        trimmed
    } else {
        "http://$trimmed"
    }
    return if (Regex("^https?://[^\\s/]+").containsMatchIn(withScheme)) {
        withScheme.trimEnd('/')
    } else {
        null
    }
}

private fun friendlyError(e: Throwable): String = when (e) {
    is ApiException -> when (e.code) {
        "A0400" -> e.message
        "A0403" -> "当前账号没有权限"
        "A0404" -> "服务器地址不正确"
        "8888" -> "登录已过期，请重新登录"
        "NETWORK_ERROR" -> networkErrorMessage()
        else -> e.message
    }
    else -> networkErrorMessage()
}

private fun networkErrorMessage(): String =
    if (BuildConfig.DEBUG) {
        "无法连接服务器：${AppGraph.session.serverUrl}\nHTTPS 不要带 :8080；HTTP 才用 :8080。手机浏览器能打开该地址再登录。"
    } else {
        "无法连接服务器，请检查手机网络后重试，或联系管理员。"
    }
