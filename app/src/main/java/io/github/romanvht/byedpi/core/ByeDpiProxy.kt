package io.github.romanvht.byedpi.core

/**
 * JNI-обёртка над libbyedpi.so (движок ByeByeDPI / ciadpi).
 *
 * Имя пакета и класса ДОЛЖНЫ оставаться такими же: нативная библиотека
 * экспортирует функции Java_io_github_romanvht_byedpi_core_ByeDpiProxy_*.
 *
 * Важно: jniStartProxy можно вызвать только один раз за жизнь процесса,
 * поэтому сервис работает в отдельном процессе ":native", который
 * завершается при отключении.
 */
class ByeDpiProxy {
    companion object {
        init {
            System.loadLibrary("byedpi")
        }
    }

    /** Блокирует поток, пока прокси работает. Первый аргумент — имя программы. */
    fun startProxy(args: Array<String>): Int = jniStartProxy(args)

    fun stopProxy(): Int = jniStopProxy()

    private external fun jniStartProxy(args: Array<String>): Int
    private external fun jniStopProxy(): Int
}
