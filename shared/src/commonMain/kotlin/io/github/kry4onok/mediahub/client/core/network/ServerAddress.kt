package io.github.kry4onok.mediahub.client.core.network

/** An origin only: credentials, paths and query strings never become part of a session key. */
@ConsistentCopyVisibility
data class ServerAddress private constructor(
    val origin: String,
) {
    companion object {
        fun parse(input: String): ServerAddress {
            // Validate the original authority before URL parsers can supply a default host.
            val match =
                originPattern.matchEntire(input.trim())
                    ?: throw IllegalArgumentException(
                        "Укажите http:// или https://, имя сервера и необязательный порт, без пути и параметров",
                    )
            val scheme = match.groupValues[1].lowercase()
            val host = match.groupValues[2].lowercase()
            require(if (host.startsWith('[')) validIpv6(host.drop(1).dropLast(1)) else validHost(host)) {
                "Проверьте имя или IP-адрес сервера"
            }
            val portText = match.groupValues[3]
            val port = if (portText.isEmpty()) null else portText.toIntOrNull()
            require(portText.isEmpty() || port != null && port in 1..65535) { "Порт должен быть от 1 до 65535" }
            val defaultPort = if (scheme == "https") 443 else 80
            val suffix = if (port == null || port == defaultPort) "" else ":$port"
            return ServerAddress("$scheme://$host$suffix")
        }

        private val originPattern = Regex("""^(https?)://(\[[0-9a-f:.]+]|[a-z0-9.-]+)(?::([0-9]+))?/?$""", RegexOption.IGNORE_CASE)

        private fun validHost(host: String): Boolean {
            if (host.all { it.isDigit() || it == '.' }) return validIpv4(host)
            return host.length <= 253 &&
                host.removeSuffix(".").split('.').all { label ->
                    label.length in 1..63 &&
                        label.first().isLetterOrDigit() &&
                        label.last().isLetterOrDigit() &&
                        label.all { it.isLetterOrDigit() || it == '-' }
                }
        }

        private fun validIpv4(host: String): Boolean =
            host.split('.').let { parts ->
                parts.size == 4 && parts.all { it.isNotEmpty() && it.all(Char::isDigit) && it.toIntOrNull() in 0..255 }
            }

        private fun validIpv6(host: String): Boolean {
            if (host.count { it == ':' } < 2 || ":::" in host || host.split("::").size > 2) return false
            val groups = host.split(':').filter { it.isNotEmpty() }
            var units = 0
            for ((index, group) in groups.withIndex()) {
                if ('.' in group) {
                    if (index != groups.lastIndex || !validIpv4(group)) return false
                    units += 2
                } else {
                    if (group.length !in 1..4 || group.any { it !in "0123456789abcdef" }) return false
                    units++
                }
            }
            return if ("::" in host) units < 8 else units == 8 && !host.startsWith(':') && !host.endsWith(':')
        }
    }
}
