package hev.htproxy

/**
 * پل بین تونل VPN و پروکسی SOCKS (کتابخانه‌ی hev-socks5-tunnel).
 * اسم پکیج و کلاس باید دقیقاً همین باشه چون توی کد C ثبت شده.
 */
class TProxyService {
    companion object {
        init {
            try {
                System.loadLibrary("hev-socks5-tunnel")
            } catch (_: Throwable) {
            }
        }

        @JvmStatic
        @Suppress("FunctionName")
        external fun TProxyStartService(configPath: String, fd: Int)

        @JvmStatic
        @Suppress("FunctionName")
        external fun TProxyStopService()

        @JvmStatic
        @Suppress("FunctionName")
        external fun TProxyGetStats(): LongArray?
    }
}
