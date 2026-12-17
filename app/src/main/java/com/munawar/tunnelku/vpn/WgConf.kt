package com.munawar.tunnelku.vpn

import com.wireguard.config.Config
import java.io.BufferedReader
import java.io.StringReader

data class ServerInfo(val endpoint: String, val address: String, val dns: String)

/** Utilitas konfigurasi .conf WireGuard: validasi (Config.parse) + info tampilan. */
object WgConf {

    private val friendlyRe = Regex("(?im)^\\s*#\\s*friendly_name\\s*=\\s*(.+?)\\s*$")
    private val endpointRe = Regex("(?im)^\\s*Endpoint\\s*=\\s*(.+?)\\s*$")
    private val addressRe = Regex("(?im)^\\s*Address\\s*=\\s*(.+?)\\s*$")
    private val dnsRe = Regex("(?im)^\\s*DNS\\s*=\\s*(.+?)\\s*$")

    private fun normalize(text: String): String =
        text.replace("\r\n", "\n").replace('\r', '\n').trim() + "\n"

    /** Melempar BadConfigException bila tidak valid. */
    fun buildConfig(text: String): Config =
        Config.parse(BufferedReader(StringReader(normalize(text))))

    /** null = valid; selain itu pesan error berbahasa Indonesia. */
    fun validate(text: String): String? {
        if (text.isBlank()) return "Konfigurasi kosong."
        val lower = text.lowercase()
        if (!lower.contains("[interface]")) return "Bagian [Interface] tidak ditemukan."
        if (!lower.contains("[peer]")) return "Bagian [Peer] tidak ditemukan."
        if (!lower.contains("privatekey")) return "PrivateKey pada [Interface] tidak ditemukan."
        return try {
            val config = buildConfig(text)
            if (config.peers.isEmpty()) "Konfigurasi tidak memiliki Peer." else null
        } catch (e: Throwable) {
            "Format konfigurasi tidak valid: " + humanize(e)
        }
    }

    private fun humanize(e: Throwable): String {
        val raw = (e.message ?: "").trim()
        val lower = raw.lowercase()
        return when {
            lower.contains("privatekey") || lower.contains("private key") -> "PrivateKey tidak valid."
            lower.contains("publickey") || lower.contains("public key") -> "PublicKey tidak valid."
            lower.contains("endpoint") -> "Endpoint tidak valid (contoh: host:port)."
            lower.contains("address") -> "Address tidak valid (contoh: 10.0.0.2/32)."
            lower.contains("dns") -> "DNS tidak valid."
            raw.isEmpty() -> "struktur konfigurasi tidak dikenali."
            else -> raw
        }
    }

    fun friendlyName(text: String): String? =
        friendlyRe.find(text)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }

    fun serverInfo(text: String): ServerInfo = ServerInfo(
        endpoint = endpointRe.find(text)?.groupValues?.getOrNull(1)?.trim() ?: "-",
        address = addressRe.find(text)?.groupValues?.getOrNull(1)?.trim() ?: "-",
        dns = dnsRe.find(text)?.groupValues?.getOrNull(1)?.trim() ?: "-"
    )

    fun nameFromFileName(fileName: String): String =
        fileName.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { "Tunnel" }
}
