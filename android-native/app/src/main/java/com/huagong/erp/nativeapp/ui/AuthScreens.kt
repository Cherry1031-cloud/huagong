package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huagong.erp.nativeapp.AppGraph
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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 56.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text("山东宇硕化工有限公司", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                "首次使用请填写服务器地址",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(28.dp))
            OutlinedTextField(
                value = input,
                onValueChange = { input = it; error = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("服务器地址") },
                placeholder = { Text("http://59.110.41.207:8080") },
                leadingIcon = { Icon(Icons.Default.Store, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done
                )
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "示例：http://192.168.1.10:8080\n不需要填写 /api/v1",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (error != null) {
                Spacer(Modifier.height(10.dp))
                Text(error!!, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(24.dp))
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
                modifier = Modifier.fillMaxWidth().height(50.dp)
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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 48.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text("山东宇硕化工有限公司", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                if (mfaToken == null) "登录后使用客户、合同、审批、考勤" else "请输入手机验证器中的 6 位验证码",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(28.dp))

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
                Spacer(Modifier.height(14.dp))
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
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = tenantCode,
                    onValueChange = { tenantCode = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("租户编码（平台账号留空）") },
                    placeholder = { Text("例如 huagong") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
                )
                Spacer(Modifier.height(22.dp))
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
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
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
                Spacer(Modifier.height(22.dp))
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
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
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
                Spacer(Modifier.height(12.dp))
                Text(
                    error!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Spacer(Modifier.height(28.dp))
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
        else -> e.message
    }
    else -> "无法连接服务器，请检查地址、网络和服务器状态"
}
