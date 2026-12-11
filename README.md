# Rination VPN

Чёрно-зелёный интерфейс Rination VPN + рабочий режим ByeByeDPI (VPN mode):
кнопка питания запрашивает разрешение Android на VPN, запускает движок ByeDPI
(локальный SOCKS5 127.0.0.1:1080) и tun2socks (hev-socks5-tunnel) поверх TUN-интерфейса.
Шестерёнка открывает настройку аргументов обхода DPI.

Как и в самом ByeByeDPI, это НЕ шифрующий VPN: трафик не шифруется, IP-адрес не скрывается —
меняется только то, как соединения «выглядят» для DPI провайдера.

## Как устроено
- `RinationVpnService` — VpnService в отдельном процессе `:native` (движок ByeDPI нельзя запускать
  дважды в одном процессе, поэтому после отключения процесс завершается).
- `io.github.romanvht.byedpi.core.*` — JNI-обёртки; имена пакета и классов нельзя менять,
  они зашиты в `libbyedpi.so`.
- `app/src/main/jniLibs/arm64-v8a/` — `libbyedpi.so` и `libhev-socks5-tunnel.so` из релиза
  ByeByeDPI v1.8.3 (только arm64-v8a).

## Сборка APK
Автоматически: загрузите проект в репозиторий GitHub — в разделе Actions → Build APK
скачайте артефакт `RinationVPN-apk`.

Локально: Android Studio (JDK 17, SDK 35) → Build → Build APK(s), либо `gradle assembleRelease`.

APK подписан ключом `app/rination.jks` (пароль в `app/build.gradle.kts`); для публичного
распространения замените его на свой.

## Лицензия
ByeByeDPI распространяется под GPL-3.0, ByeDPI и hev-socks5-tunnel — под MIT.
При распространении приложения учитывайте условия GPL-3.0.
