package com.example.dns

enum class DnsProviderType(
    val title: String,
    val subtitle: String
) {
    SYSTEM(
        title = "System Default",
        subtitle = "Use device network DNS settings"
    ),
    GOOGLE(
        title = "Google DNS",
        subtitle = "8.8.8.8 • https://dns.google/dns-query"
    ),
    CLOUDFLARE(
        title = "Cloudflare DNS",
        subtitle = "1.1.1.1 • https://cloudflare-dns.com/dns-query"
    ),
    CUSTOM(
        title = "Custom DNS",
        subtitle = "Use your own DoH URL or DNS IP server"
    )
}

enum class CustomDnsProtocol(val label: String) {
    DOH("DoH (HTTPS)"),
    PLAIN_IP("DNS (IP:53)")
}

data class CustomDnsServer(
    val id: String,
    val name: String,
    val endpoint: String,
    val protocol: CustomDnsProtocol
)

data class DnsSettingsState(
    val selectedProvider: DnsProviderType = DnsProviderType.SYSTEM,
    val customServers: List<CustomDnsServer> = emptyList(),
    val activeCustomServerId: String? = null,
    val dnsQueriesResolved: Int = 0,
    val dnsBlockedCount: Int = 0,
    val lastResolvedHost: String? = null,
    val lastTestStatus: String? = null,
    val isTesting: Boolean = false
) {
    val isCustomDnsActiveInWebView: Boolean
        get() = when (selectedProvider) {
            DnsProviderType.SYSTEM -> false
            DnsProviderType.GOOGLE, DnsProviderType.CLOUDFLARE -> true
            DnsProviderType.CUSTOM -> activeCustomServer != null
        }

    val activeCustomServer: CustomDnsServer?
        get() = customServers.firstOrNull { it.id == activeCustomServerId } ?: customServers.firstOrNull()

    val activeProviderLabel: String
        get() = when (selectedProvider) {
            DnsProviderType.SYSTEM -> "System Default"
            DnsProviderType.GOOGLE -> "Google DNS (DoH)"
            DnsProviderType.CLOUDFLARE -> "Cloudflare 1.1.1.1 (DoH)"
            DnsProviderType.CUSTOM -> activeCustomServer?.let { "Custom • ${it.name}" } ?: "Custom DNS (Not configured)"
        }
}
