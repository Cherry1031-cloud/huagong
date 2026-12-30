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
import com.huagong.erp.nativeapp.data.TenantLookupItem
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
                            "推荐填写：https://59.110.41.207（不带 :8080，不带 /api/v1）\n不带协议头时默认按 https:// 处理（安卓默认禁止明文 http）\n保存前先用手机浏览器确认该地址能打开",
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
    var tenantCode by remember { mutableStateOf("") }
    var needTenantCode by remember { mutableStateOf(false) }
    var tenantChoices by remember { mutableStateOf<List<TenantLookupItem>>(emptyList()) }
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
                                onChange = { userName = it; error = null; tenantChoices = emptyList() },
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
                            if (tenantChoices.isNotEmpty()) {
                                Text("请选择所属企业：", style = MaterialTheme.typography.bodySmall)
                                tenantChoices.forEach { choice ->
                                    androidx.compose.material3.OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                loading = true
                                                error = null
                                                try {
                                                    val result = api.login(
                                                        userName.trim(),
                                                        password,
                                                        tenantCode = choice.code
                                                    )
                                                    tenantChoices = emptyList()
                                                    when {
                                                        result.mfaRequired == true && !result.mfaToken.isNullOrBlank() ->
                                                            mfaToken = result.mfaToken
                                                        !result.token.isNullOrBlank() ->
                                                            session.saveLogin(result, userName.trim())
                                                        else -> error = "登录失败，请重试"
                                                    }
                                                } catch (e: Exception) {
                                                    error = friendlyError(e)
                                                } finally {
                                                    loading = false
                                                }
                                            }
                                        },
                                        enabled = !loading,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(choice.name?.takeIf { it.isNotBlank() } ?: choice.code)
                                    }
                                }
                            }
                            if (needTenantCode) {
                                AppTextField(
                                    value = tenantCode,
                                    onChange = { tenantCode = it; error = null },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = "租户编码",
                                    placeholder = "请输入公司分配的租户编码",
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
                                )
                            }
                            if (error != null) {
                                NoticeCard(error!!, Icons.Outlined.Warning, AppAccent.Rose)
                            }
                            if (!needTenantCode) {
                                TextButton(onClick = { needTenantCode = true }) {
                                    Text("多租户同名账号？填写租户编码", fontSize = 12.sp)
                                }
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
                                                password,
                                                tenantCode = tenantCode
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
                                            if (e is ApiException && e.code == "TENANT_CHOICE_REQUIRED" && e.tenantOptions.isNotEmpty()) {
                                                tenantChoices = e.tenantOptions
                                                needTenantCode = false
                                                error = e.message
                                            } else {
                                                tenantChoices = emptyList()
                                                val msg = friendlyError(e)
                                                if (msg.contains("租户编码") || msg.contains("多个租户")) {
                                                    needTenantCode = true
                                                }
                                                error = msg
                                            }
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
        "https://$trimmed"
    }
    return if (Regex("^https?://[^\\s/]+").containsMatchIn(withScheme)) {
        withScheme.trimEnd('/')
    } else {
        null
    }
}

private fun friendlyError(e: Throwable): String = when (e) {
    is ApiException -> when (e.code) {
        "A0400", "A0409", "A0411", "A0412", "SSL_ERROR" ->
            e.message?.takeIf { it.isNotBlank() } ?: "登录请求被拒绝"
        "A0401" -> e.message?.takeIf { it.isNotBlank() } ?: "用户名或密码错误"
        "A0403" -> {
            val msg = e.message
            if (msg.isNullOrBlank() || msg == "没有权限") "当前账号没有权限或未开放登录" else msg
        }
        "A0404" -> "服务器地址不正确（接口不存在）"
        "8888", "9999" -> "登录已过期，请重新登录"
        "NETWORK_ERROR" -> networkErrorMessage()
        else -> e.message?.takeIf { it.isNotBlank() } ?: "登录失败，请重试"
    }
    else -> networkErrorMessage()
}

private fun networkErrorMessage(): String =
    "无法连接服务器（当前地址：${AppGraph.session.serverUrl}）。\n请确认手机已联网、该地址在手机浏览器可打开；若提示证书问题请联系管理员。"
