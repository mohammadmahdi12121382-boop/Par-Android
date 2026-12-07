package app.par.engine

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder

/** یک کانفیگ (لینک اشتراکی) که به خروجی Xray تبدیل شده. */
data class ProxyNode(
    val name: String,
    val proto: String,
    val host: String,
    val port: Int,
    val link: String,
    val outbound: JSONObject
) {
    val key: String get() = link.substringBefore('#')
}

/** vmess:// vless:// trojan:// ss:// → خروجی Xray. هر چیز نامعتبر یا پشتیبانی‌نشده null می‌شه. */
object ProxyParser {
    private val UUID = Regex("^[0-9a-fA-F]{8}-([0-9a-fA-F]{4}-){3}[0-9a-fA-F]{12}$")
    private val SS_METHODS = setOf(
        "aes-128-gcm", "aes-256-gcm", "chacha20-ietf-poly1305", "chacha20-poly1305",
        "2022-blake3-aes-128-gcm", "2022-blake3-aes-256-gcm", "2022-blake3-chacha20-poly1305"
    )

    fun b64(s: String): String {
        var t = s.trim().replace('-', '+').replace('_', '/')
        while (t.length % 4 != 0) t += "="
        return String(Base64.decode(t, Base64.DEFAULT), Charsets.UTF_8)
    }

    private fun dec(s: String) = try { URLDecoder.decode(s, "UTF-8") } catch (e: Exception) { s }

    private fun query(q: String): Map<String, String> =
        q.split('&').mapNotNull {
            val i = it.indexOf('=')
            if (i < 0) null else dec(it.substring(0, i)) to dec(it.substring(i + 1))
        }.toMap()

    private fun hostPort(hp: String): Pair<String, Int>? {
        val i = hp.lastIndexOf(':')
        if (i <= 0) return null
        var h = hp.substring(0, i)
        if (h.startsWith("[") && h.endsWith("]")) h = h.substring(1, h.length - 1)
        val p = hp.substring(i + 1).trim().toIntOrNull() ?: return null
        if (p !in 1..65535 || h.isBlank()) return null
        return h to p
    }

    fun parseList(text: String): List<ProxyNode> {
        var body = text.trim()
        if (body.isEmpty()) return emptyList()
        if (!body.contains("://")) {
            body = try { b64(body.replace("\n", "").replace("\r", "")) } catch (e: Exception) { body }
        }
        val seen = HashSet<String>()
        val out = ArrayList<ProxyNode>()
        for (line in body.lineSequence()) {
            val l = line.trim()
            if (l.isEmpty()) continue
            val n = parse(l) ?: continue
            if (seen.add(n.key)) out.add(n)
        }
        return out
    }

    fun parse(link: String): ProxyNode? = try {
        when {
            link.startsWith("vmess://") -> vmess(link)
            link.startsWith("vless://") -> vless(link)
            link.startsWith("trojan://") -> trojan(link)
            link.startsWith("ss://") -> ss(link)
            link.startsWith("warp://") -> warp(link)
            else -> null
        }
    } catch (e: Exception) {
        null
    }

    // ───── تنظیمات انتقال (tcp / ws / grpc / httpupgrade / h2) و امنیت (tls / reality) ─────
    private fun stream(net: String, sec: String, q: Map<String, String>, addr: String): JSONObject? {
        val network = when (net) {
            "", "tcp" -> "tcp"
            "ws" -> "ws"
            "grpc" -> "grpc"
            "httpupgrade" -> "httpupgrade"
            "h2", "http" -> "http"
            else -> return null
        }
        if (network == "tcp" && (q["headerType"] ?: q["type"]) == "http") return null
        val s = JSONObject().put("network", network)
        val host = q["host"] ?: ""
        val path = q["path"] ?: ""
        when (network) {
            "ws" -> s.put("wsSettings", JSONObject().put("path", path.ifEmpty { "/" }).apply {
                if (host.isNotEmpty()) put("headers", JSONObject().put("Host", host))
            })
            "grpc" -> s.put("grpcSettings", JSONObject().put("serviceName", q["serviceName"] ?: path))
            "httpupgrade" -> s.put("httpupgradeSettings", JSONObject().put("path", path.ifEmpty { "/" }).apply {
                if (host.isNotEmpty()) put("host", host)
            })
            "http" -> s.put("httpSettings", JSONObject().put("path", path.ifEmpty { "/" }).apply {
                if (host.isNotEmpty()) put("host", JSONArray().put(host))
            })
        }
        when (sec) {
            "tls" -> {
                s.put("security", "tls")
                s.put("tlsSettings", JSONObject()
                    .put("serverName", (q["sni"] ?: "").ifEmpty { host.ifEmpty { addr } })
                    .put("fingerprint", (q["fp"] ?: "").ifEmpty { "chrome" })
                    .put("allowInsecure", q["allowInsecure"] == "1" || q["insecure"] == "1")
                    .apply {
                        val alpn = q["alpn"]
                        if (!alpn.isNullOrEmpty()) put("alpn", JSONArray(alpn.split(',')))
                    })
            }
            "reality" -> {
                val pbk = q["pbk"]
                if (pbk.isNullOrEmpty()) return null
                s.put("security", "reality")
                s.put("realitySettings", JSONObject()
                    .put("serverName", q["sni"] ?: "")
                    .put("fingerprint", (q["fp"] ?: "").ifEmpty { "chrome" })
                    .put("publicKey", pbk)
                    .put("shortId", q["sid"] ?: "")
                    .put("spiderX", q["spx"] ?: ""))
            }
            "", "none" -> {}
            else -> return null
        }
        return s
    }

    private fun vmess(link: String): ProxyNode? {
        val j = JSONObject(b64(link.removePrefix("vmess://").substringBefore('#')))
        val host = j.optString("add")
        val port = j.optString("port").toIntOrNull() ?: return null
        val id = j.optString("id")
        if (host.isBlank() || port !in 1..65535 || !UUID.matches(id)) return null
        val path = j.optString("path")
        val q = mapOf(
            "host" to j.optString("host"), "path" to path, "sni" to j.optString("sni"),
            "fp" to j.optString("fp"), "alpn" to j.optString("alpn"),
            "serviceName" to path, "type" to j.optString("type")
        )
        val sec = if (j.optString("tls") == "tls") "tls" else ""
        val st = stream(j.optString("net", "tcp"), sec, q, host) ?: return null
        val user = JSONObject().put("id", id)
            .put("alterId", j.optString("aid", "0").toIntOrNull() ?: 0)
            .put("security", j.optString("scy", "auto").ifEmpty { "auto" })
        val out = JSONObject().put("protocol", "vmess")
            .put("settings", JSONObject().put("vnext", JSONArray().put(
                JSONObject().put("address", host).put("port", port).put("users", JSONArray().put(user))
            )))
            .put("streamSettings", st)
        return ProxyNode(j.optString("ps", "$host:$port"), "vmess", host, port, link, out)
    }

    private fun vless(link: String): ProxyNode? {
        val rest = link.removePrefix("vless://")
        val name = dec(rest.substringAfter('#', ""))
        val noFrag = rest.substringBefore('#')
        val main = noFrag.substringBefore('?')
        val q = query(noFrag.substringAfter('?', ""))
        val at = main.lastIndexOf('@')
        if (at < 0) return null
        val id = dec(main.substring(0, at))
        if (!UUID.matches(id)) return null
        val (host, port) = hostPort(main.substring(at + 1)) ?: return null
        val st = stream(q["type"] ?: "tcp", q["security"] ?: "", q, host) ?: return null
        val user = JSONObject().put("id", id).put("encryption", (q["encryption"] ?: "none").ifEmpty { "none" })
        q["flow"]?.takeIf { it.isNotEmpty() }?.let { user.put("flow", it) }
        val out = JSONObject().put("protocol", "vless")
            .put("settings", JSONObject().put("vnext", JSONArray().put(
                JSONObject().put("address", host).put("port", port).put("users", JSONArray().put(user))
            )))
            .put("streamSettings", st)
        return ProxyNode(name.ifEmpty { "$host:$port" }, "vless", host, port, link, out)
    }

    private fun trojan(link: String): ProxyNode? {
        val rest = link.removePrefix("trojan://")
        val name = dec(rest.substringAfter('#', ""))
        val noFrag = rest.substringBefore('#')
        val main = noFrag.substringBefore('?')
        val q = query(noFrag.substringAfter('?', ""))
        val at = main.lastIndexOf('@')
        if (at < 0) return null
        val pass = dec(main.substring(0, at))
        if (pass.isEmpty()) return null
        val (host, port) = hostPort(main.substring(at + 1)) ?: return null
        val st = stream(q["type"] ?: "tcp", q["security"] ?: "tls", q, host) ?: return null
        val out = JSONObject().put("protocol", "trojan")
            .put("settings", JSONObject().put("servers", JSONArray().put(
                JSONObject().put("address", host).put("port", port).put("password", pass)
            )))
            .put("streamSettings", st)
        return ProxyNode(name.ifEmpty { "$host:$port" }, "trojan", host, port, link, out)
    }

    private fun warp(link: String): ProxyNode? {
        val rest = link.removePrefix("warp://")
        val name = dec(rest.substringAfter('#', ""))
        val noFrag = rest.substringBefore('#')
        val main = noFrag.substringBefore('?')
        val q = query(noFrag.substringAfter('?', ""))
        val at = main.lastIndexOf('@')
        if (at < 0) return null
        val priv = dec(main.substring(0, at))
        val (host, port) = hostPort(main.substring(at + 1)) ?: return null
        val pub = q["pub"] ?: return null
        val addr = JSONArray()
        q["a4"]?.takeIf { it.isNotEmpty() }?.let { addr.put("$it/32") }
        q["a6"]?.takeIf { it.isNotEmpty() }?.let { addr.put("$it/128") }
        if (addr.length() == 0) return null
        val st = JSONObject().put("secretKey", priv).put("address", addr).put("mtu", 1280)
            .put("peers", JSONArray().put(
                JSONObject().put("publicKey", pub)
                    .put("allowedIPs", JSONArray().put("0.0.0.0/0").put("::/0"))
                    .put("endpoint", "$host:$port")
            ))
        val res = (q["res"] ?: "").split(',').mapNotNull { it.trim().toIntOrNull() }
        if (res.size == 3) st.put("reserved", JSONArray(res))
        val out = JSONObject().put("protocol", "wireguard").put("settings", st)
        return ProxyNode(name.ifEmpty { "WARP $host:$port" }, "warp", host, port, link, out)
    }

    private fun ss(link: String): ProxyNode? {
        val rest = link.removePrefix("ss://")
        if (rest.contains("plugin=")) return null
        val name = dec(rest.substringAfter('#', ""))
        val main = rest.substringBefore('#').substringBefore('?')
        val ui: String
        val hp: String
        if (main.contains('@')) {
            val at = main.lastIndexOf('@')
            ui = main.substring(0, at).let { if (it.contains(':')) dec(it) else b64(it) }
            hp = main.substring(at + 1)
        } else {
            val d = b64(main)
            val at = d.lastIndexOf('@')
            if (at < 0) return null
            ui = d.substring(0, at)
            hp = d.substring(at + 1)
        }
        val c = ui.indexOf(':')
        if (c < 0) return null
        val method = ui.substring(0, c).lowercase()
        val pass = ui.substring(c + 1)
        if (method !in SS_METHODS || pass.isEmpty()) return null
        val (host, port) = hostPort(hp) ?: return null
        val out = JSONObject().put("protocol", "shadowsocks")
            .put("settings", JSONObject().put("servers", JSONArray().put(
                JSONObject().put("address", host).put("port", port).put("method", method).put("password", pass)
            )))
        return ProxyNode(name.ifEmpty { "$host:$port" }, "ss", host, port, link, out)
    }
}

/** ساخت فایل تنظیمات Xray */
object XrayConfig {

    /** یک خروجی؛ ورودی SOCKS محلی (برای VPN). */
    /** تکه‌تکه کردن ClientHello در TLS (دور زدن فیلتر SNI): هر خروجی از یک freedom مخصوص رد می‌شه. */
    private fun fragmentOut(): JSONObject = JSONObject().put("protocol", "freedom").put("tag", "frag")
        .put("settings", JSONObject().put("fragment",
            JSONObject().put("packets", "tlshello").put("length", "100-200").put("interval", "10-20")))

    private fun fragged(o: JSONObject): JSONObject {
        val proto = o.optString("protocol")
        if (proto == "wireguard" || proto == "freedom") return o
        val ss = o.optJSONObject("streamSettings") ?: JSONObject().also { o.put("streamSettings", it) }
        val so = ss.optJSONObject("sockopt") ?: JSONObject().also { ss.put("sockopt", it) }
        so.put("dialerProxy", "frag")
        return o
    }

    private fun isTor(o: JSONObject): Boolean = try {
        o.optString("protocol") == "socks" &&
            o.getJSONObject("settings").getJSONArray("servers").getJSONObject(0).optInt("port").let { it == TorRunner.SOCKS || AetherRunner.isAetherPort(it) }
    } catch (e: Exception) { false }

    fun single(outbound: JSONObject, port: Int, fragment: Boolean = false): String {
        if (isTor(outbound)) return torSingle(outbound, port)
        val proxy = JSONObject(outbound.toString()).put("tag", "proxy").let { if (fragment) fragged(it) else it }
        return JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            // DNS برنامه‌ها از داخل خود Xray و با DoH (TCP) از مسیر کانفیگ می‌ره؛ خیلی از سرورها UDP رو نمی‌گذرونن
            // و بدون این، تست یوتیوب جواب می‌داد ولی برنامه‌ها هیچ سایتی رو باز نمی‌کردن.
            .put("dns", JSONObject().put("servers", JSONArray().put("https://1.1.1.1/dns-query").put("https://8.8.8.8/dns-query")).put("queryStrategy", "UseIPv4"))
            .put("inbounds", JSONArray().put(
                JSONObject().put("tag", "socks-in").put("listen", "127.0.0.1").put("port", port)
                    .put("protocol", "socks")
                    .put("settings", JSONObject().put("auth", "noauth").put("udp", true).put("ip", "127.0.0.1"))
                    .put("sniffing", JSONObject().put("enabled", true)
                        .put("destOverride", JSONArray().put("http").put("tls")))
            ))
            .put("outbounds", JSONArray().put(proxy)
                .put(JSONObject().put("protocol", "freedom").put("tag", "direct"))
                .put(JSONObject().put("protocol", "dns").put("tag", "dns-out"))
                .apply { if (fragment) put(fragmentOut()) })
            .put("routing", JSONObject().put("domainStrategy", "AsIs").put("rules", JSONArray()
                .put(JSONObject().put("type", "field").put("network", "udp").put("port", "53").put("outboundTag", "dns-out"))))
            .toString()
    }

    /** تور فقط TCP رو می‌شناسه: DNS رو خود Xray با DoH از داخل تور می‌پرسه و بقیه‌ی UDP بسته می‌شه. */
    private fun torSingle(outbound: JSONObject, port: Int): String {
        val proxy = JSONObject(outbound.toString()).put("tag", "proxy")
        return JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            .put("dns", JSONObject().put("servers", JSONArray().put("https://1.1.1.1/dns-query")).put("queryStrategy", "UseIPv4"))
            .put("inbounds", JSONArray().put(
                JSONObject().put("tag", "socks-in").put("listen", "127.0.0.1").put("port", port)
                    .put("protocol", "socks")
                    .put("settings", JSONObject().put("auth", "noauth").put("udp", true).put("ip", "127.0.0.1"))
                    .put("sniffing", JSONObject().put("enabled", true)
                        .put("destOverride", JSONArray().put("http").put("tls")))
            ))
            .put("outbounds", JSONArray().put(proxy)
                .put(JSONObject().put("protocol", "dns").put("tag", "dns-out"))
                .put(JSONObject().put("protocol", "blackhole").put("tag", "block")))
            .put("routing", JSONObject().put("domainStrategy", "AsIs").put("rules", JSONArray()
                .put(JSONObject().put("type", "field").put("network", "udp").put("port", "53").put("outboundTag", "dns-out"))
                .put(JSONObject().put("type", "field").put("network", "udp").put("outboundTag", "block"))))
            .toString()
    }

    /** چند کانفیگ هم‌زمان برای تست: هر کدوم یک پورت SOCKS خودش رو داره. */
    fun test(nodes: List<ProxyNode>, basePort: Int, fragment: Boolean = false): String {
        val inbounds = JSONArray()
        val outbounds = JSONArray()
        val rules = JSONArray()
        nodes.forEachIndexed { i, n ->
            inbounds.put(
                JSONObject().put("tag", "in$i").put("listen", "127.0.0.1").put("port", basePort + i)
                    .put("protocol", "socks").put("settings", JSONObject().put("auth", "noauth").put("udp", false))
            )
            outbounds.put(JSONObject(n.outbound.toString()).put("tag", "out$i").let { if (fragment) fragged(it) else it })
            rules.put(JSONObject().put("type", "field").put("inboundTag", JSONArray().put("in$i")).put("outboundTag", "out$i"))
        }
        outbounds.put(JSONObject().put("protocol", "freedom").put("tag", "direct"))
        if (fragment) outbounds.put(fragmentOut())
        return JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            .put("inbounds", inbounds)
            .put("outbounds", outbounds)
            .put("routing", JSONObject().put("domainStrategy", "AsIs").put("rules", rules))
            .toString()
    }
}


/** مودم‌ها (مخابرات و...) گاهی DNS رو دستکاری می‌کنن؛ آدرس سرور رو خودمون از DNS عمومی می‌گیریم. */
object HostResolver {
    private val cache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val IPV4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

    fun isIp(h: String) = IPV4.matches(h) || h.contains(':')

    fun resolve(host: String): String? {
        cache[host]?.let { return it }
        for (srv in listOf("1.1.1.1", "8.8.8.8", "9.9.9.9", "208.67.222.222")) {
            val ip = DnsBench.resolveA(srv, host, 1500) ?: continue
            if (ip.startsWith("10.") || ip.startsWith("127.") || ip == "0.0.0.0") continue
            cache[host] = ip
            return ip
        }
        return null
    }
}

/** همون کانفیگ ولی آدرس سرور به IP تبدیل شده (SNI و Host سر جاشون می‌مونن). اگه نشد، همون خودش. */
fun ProxyNode.resolved(): ProxyNode {
    return try {
        val o = JSONObject(outbound.toString())
        val st = o.getJSONObject("settings")
        val holder = (st.optJSONArray("vnext") ?: st.getJSONArray("servers")).getJSONObject(0)
        val host = holder.getString("address")
        if (HostResolver.isIp(host)) return this
        val ip = HostResolver.resolve(host) ?: return this
        holder.put("address", ip)
        val ss = o.optJSONObject("streamSettings")
        if (ss != null) {
            ss.optJSONObject("tlsSettings")?.let { if (it.optString("serverName").isBlank()) it.put("serverName", host) }
            ss.optJSONObject("realitySettings")?.let { if (it.optString("serverName").isBlank()) it.put("serverName", host) }
            ss.optJSONObject("wsSettings")?.let {
                val h = it.optJSONObject("headers") ?: JSONObject().also { n -> it.put("headers", n) }
                if (h.optString("Host").isBlank()) h.put("Host", host)
            }
            ss.optJSONObject("httpupgradeSettings")?.let { if (it.optString("host").isBlank()) it.put("host", host) }
        }
        copy(outbound = o)
    } catch (e: Exception) {
        this
    }
}
