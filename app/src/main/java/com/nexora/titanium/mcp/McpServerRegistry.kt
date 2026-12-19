package com.nexora.titanium.mcp

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.UUID

enum class McpTransport { STREAMABLE_HTTP, SSE_LEGACY }

data class McpServerConfig(
    val id: String,
    val name: String,
    val endpoint: String,
    val transport: McpTransport,
    val enabled: Boolean = true,
    val credentialAlias: String? = null
)

/**
 * Stores endpoint metadata only. Auth tokens belong in CredentialVault, never in URLs.
 * This registry does not execute tools; a protocol client and explicit tool approvals
 * are required before a server can be used.
 */
class McpServerRegistry(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("nexora_mcp_registry", Context.MODE_PRIVATE)

    @Synchronized
    fun getAll(): List<McpServerConfig> {
        val raw = prefs.getString("servers", null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    add(
                        McpServerConfig(
                            id = item.getString("id"),
                            name = item.getString("name"),
                            endpoint = item.getString("endpoint"),
                            transport = McpTransport.valueOf(item.getString("transport")),
                            enabled = item.optBoolean("enabled", true),
                            credentialAlias = item.optString("credentialAlias").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun add(
        name: String,
        endpoint: String,
        transport: McpTransport,
        credentialAlias: String? = null,
        allowLocalHttpForDevelopment: Boolean = false
    ): McpServerConfig {
        require(name.isNotBlank()) { "MCP server name is required." }
        val uri = URI(endpoint)
        val secure = uri.scheme.equals("https", ignoreCase = true)
        val localDev = allowLocalHttpForDevelopment &&
            uri.scheme.equals("http", ignoreCase = true) &&
            (uri.host == "localhost" || uri.host == "127.0.0.1")
        require(secure || localDev) { "Use HTTPS. HTTP is allowed only for localhost development." }
        require(uri.host != null && uri.userInfo == null) { "Endpoint must be a valid URL without embedded credentials." }
        require(getAll().none { it.endpoint == endpoint }) { "This MCP endpoint is already registered." }

        val config = McpServerConfig(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            endpoint = endpoint,
            transport = transport,
            credentialAlias = credentialAlias
        )
        save(getAll() + config)
        return config
    }

    @Synchronized
    fun remove(id: String) = save(getAll().filterNot { it.id == id })

    @Synchronized
    fun setEnabled(id: String, enabled: Boolean) {
        val all = getAll()
        require(all.any { it.id == id }) { "MCP server not found." }
        save(all.map { if (it.id == id) it.copy(enabled = enabled) else it })
    }

    private fun save(servers: List<McpServerConfig>) {
        val array = JSONArray()
        servers.forEach {
            array.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("endpoint", it.endpoint)
                    .put("transport", it.transport.name)
                    .put("enabled", it.enabled)
                    .put("credentialAlias", it.credentialAlias ?: "")
            )
        }
        prefs.edit().putString("servers", array.toString()).apply()
    }
}
