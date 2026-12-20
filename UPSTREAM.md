# Откуда собран FlowVeil

FlowVeil — форк двух открытых клиентов. Здесь записано, какие версии исходных проектов сейчас в сборке.
Раз в неделю `.github/workflows/upstream-watch.yml` сравнивает таблицу с последними релизами и открывает issue «Вышла версия X, у нас Y».
Когда обновили компонент — поменяйте строку здесь.

| Проект | У нас | Где используется |
|---|---|---|
| `2dust/v2rayNG` | `2.3.9` | основа Android-приложения (`android/`) |
| `2dust/v2rayN` | `7.25.2` | основа Windows-приложения (`windows/`) |
| `2dust/AndroidLibXrayLite` | `v26.12.11` | ядро Xray для Android (`libv2ray.aar`, последняя стабильная версия 26.x при сборке) |
| `heiher/hev-socks5-tunnel` | `64cc609f945253b0e9ebc56317d544268f3c68c1` | туннель Android (коммит в `build.yml`) |
| `XTLS/Xray-core` | `latest` | ядро Xray для Windows (`build.yml` берёт последний релиз) |
| `SagerNet/sing-box` | `v1.14.10` | TUN на Windows, Hysteria 2 и TUIC на Android (последняя стабильная версия 1.14.x при сборке) |

Точные версии Android-ядер выводятся в шаге Download Android engines. Сборка сверяет SHA-256 загрузок с данными релиза. На телефон ядра попадают с обновлением приложения.
