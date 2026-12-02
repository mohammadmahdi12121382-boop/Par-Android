package hev.htproxy

/**
 * پل بین تونل VPN و پروکسی SOCKS (کتابخانه‌ی hev-socks5-tunnel).
 * اسم پکیج و کلاس و امضای تابع‌ها باید دقیقاً با کد C یکی باشه (RegisterNatives).
 */
class TProxyService {
    companion object {
        @JvmField
        var loaded = false

        init {
            try {
                System.loadLibrary("hev-socks5-tunnel")
                loaded = true
            } catch (_: Throwable) {
            }
        }

        @JvmStatic
        @Suppress("FunctionName")
        external fun TProxyStartService(configPath: String, fd: Int): Boolean

        @JvmStatic
        @Suppress("FunctionName")
        external fun TProxyStopService(): Boolean

        @JvmStatic
        @Suppress("FunctionName")
        external fun TProxyIsRunning(): Boolean

        @JvmStatic
        @Suppress("FunctionName")
        external fun TProxyGetStats(): LongArray?
    }
}
