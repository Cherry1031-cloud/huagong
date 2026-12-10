package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.BuildConfig
import com.huagong.erp.nativeapp.data.ApiException
import kotlinx.coroutines.launch

@Composable
fun SetupScreen(initial: String, onSaved: () -> Unit) {
    var input by rememberSaveable { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xxxl),
            verticalArrangement = Arrangement.Center
        ) {
            Text("山东宇硕化工有限公司", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(AppSpacing.sm))
            Text(
                "首次使用请填写服务器地址",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(AppSpacing.xxl))
            OutlinedTextField(
                value = input,
                onValueChange = { input = it; error = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("服务器地址") },
                placeholder = { Text("https://59.110.41.207") },
                leadingIcon = { Icon(Icons.Default.Store, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done
                )
            )
            Spacer(Modifier.height(AppSpacing.sm))
            Text(
                "HTTPS：https://59.110.41.207（不要带 :8080）\nHTTP：http://192.168.1.10:8080\n不需要填写 /api/v1；保存前先用手机浏览器确认能打开",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (error != null) {
                Spacer(Modifier.height(AppSpacing.sm))
                Text(error!!, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(AppSpacing.xl))
            Button(
                onClick = {
                    val normalized = normalizeServer(input)
                    if (normalized == null) {
                        error = "请输入 http:// 或 https:// 开头的地址"
                    } else {
                        AppGraph.session.setServer(normalized)
                        onSaved()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(AppSizes.buttonHeight)
            ) {
                Text("保存并进入登录")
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
    var tenantCode by rememberSaveable { mutableStateOf(session.tenantCode) }
    var mfaCode by remember { mutableStateOf("") }
    var mfaToken by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xxxl),
            verticalArrangement = Arrangement.Center
        ) {
            Text("山东宇硕化工有限公司", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(AppSpacing.sm))
            Text(
                if (mfaToken == null) "登录后使用客户、合同、审批、考勤" else "请输入手机验证器中的 6 位验证码",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(AppSpacing.xxl))

            if (mfaToken == null) {
                OutlinedTextField(
                    value = userName,
                    onValueChange = { userName = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("用户名") },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                )
                Spacer(Modifier.height(AppSpacing.md))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("密码") },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next
                    )
                )
                Spacer(Modifier.height(AppSpacing.md))
                OutlinedTextField(
                    value = tenantCode,
                    onValueChange = { tenantCode = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("租户编码（平台账号留空）") },
                    placeholder = { Text("例如 huagong") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
                )
                Spacer(Modifier.height(AppSpacing.xl))
                Button(
                    onClick = {
                        if (userName.isBlank() || password.isBlank()) {
                            error = "请输入用户名和密码"
                            return@Button
                        }
                        loading = true
                        error = null
                        scope.launch {
                            try {
                                val result = api.login(
                                    userName.trim(),
                                    password,
                                    tenantCode = tenantCode.trim().ifBlank { null }
                                )
                                when {
                                    result.mfaRequired == true && !result.mfaToken.isNullOrBlank() ->
                                        mfaToken = result.mfaToken
                                    !result.token.isNullOrBlank() -> {
                                        session.saveTenantCode(tenantCode)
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
                    },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth().height(AppSizes.buttonHeight)
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(AppSizes.iconSm),
                            strokeWidth = AppSizes.progressStroke,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("登录")
                    }
                }
            } else {
                OutlinedTextField(
                    value = mfaCode,
                    onValueChange = { mfaCode = it.take(6); error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("动态验证码") },
                    placeholder = { Text("000000") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done
                    )
                )
                Spacer(Modifier.height(AppSpacing.xl))
                Button(
                    onClick = {
                        if (mfaCode.length < 6) {
                            error = "请输入 6 位验证码"
                            return@Button
                        }
                        loading = true
                        error = null
                        scope.launch {
                            try {
                                val result = api.verifyMfa(mfaToken!!, mfaCode)
                                session.saveTenantCode(tenantCode)
                                session.saveLogin(result, userName.trim())
                            } catch (e: Exception) {
                                error = friendlyError(e)
                            } finally {
                                loading = false
                            }
                        }
                    },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth().height(AppSizes.buttonHeight)
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(AppSizes.iconSm),
                            strokeWidth = AppSizes.progressStroke,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("验证并登录")
                    }
                }
                TextButton(
                    onClick = { mfaToken = null; mfaCode = ""; error = null },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("返回重新登录")
                }
            }

            if (error != null) {
                Spacer(Modifier.height(AppSpacing.md))
                Text(
                    error!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            // 正式包不向员工展示服务器地址；调试包保留，方便实施切环境。
            if (BuildConfig.DEBUG) {
                Spacer(Modifier.height(AppSpacing.xxl))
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
