/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu.util

import android.content.Context
import com.github.zly2006.zhihu.account.androidZhihuAccountStore
import com.github.zly2006.zhihu.data.Person
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.platform.androidSettingsStore
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.security.MessageDigest

/** 仅用发起事件的登录会话生成上游统计标识。关闭时不读取账号，切号时取消未完成的请求。 */
fun telemetry(context: Context, usage: String) {
    require(usage in listOf("start", "login")) {
        "Usage must be either 'start' or 'login', but was '$usage'."
    }
    val app = context.applicationContext
    val settings = androidSettingsStore(app)
    if (!settings.getBoolean("allowTelemetry", true)) return

    val store = androidZhihuAccountStore(app)
    val owner = store.client
    store.engine.launch(Dispatchers.IO) {
        try {
            owner.withCurrentOwnerOperation {
                val session = owner.load()
                if (!session.login) return@withCurrentOwnerOperation
                val profile = session.self ?: return@withCurrentOwnerOperation
                val self = ZhihuJson.decodeJson<Person>(profile)
                val hash = MessageDigest
                    .getInstance("MD5")
                    .apply {
                        update(self.userType.toByteArray())
                        self.urlToken?.let { update(it.toByteArray()) }
                    }.digest(self.id.toByteArray())
                    .toHexString()
                val versionName = runCatching {
                    app.packageManager.getPackageInfo(app.packageName, 0).versionName
                }.getOrNull() ?: "unknown"
                if (!settings.getBoolean("allowTelemetry", true)) return@withCurrentOwnerOperation
                owner.httpClient(useCookies = false).post("https://redenmc.com/api/zhihu/usage?client_hash=$hash&usage=$usage") {
                    contentType(ContentType.Application.Json)
                    header(HttpHeaders.UserAgent, "Zhihu++/$versionName")
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // 统计失败不影响启动和登录，也不记录带有账号标识的请求地址。
        }
    }
}

val Context.clipboardManager
    get() = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
