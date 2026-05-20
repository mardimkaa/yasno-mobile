# SERVER_CONNECTIVITY_HISTORY

## 2026-04-22 11:26 MSK — Актуализация LAN endpoint для debug Android

- Причина: debug-клиент и debug `network_security_config.xml` всё ещё ссылались на старый LAN IP `192.168.1.35`, а текущий Wi‑Fi IPv4 хоста — `192.168.0.236`.
- Android:
  - `local.properties` переключён на `YASNO_API_BASE_URL=http://192.168.0.236:8081/`;
  - debug-only `network_security_config.xml` теперь разрешает cleartext HTTP к `10.0.2.2`, `127.0.0.1` и `192.168.0.236`;
  - Gradle build config разделён так, что локальные HTTP/LAN URL применяются только к debug, а staging/release остаются на `https://api.yasno.ru/`;
  - staging/release security config не расширялся под LAN.
- Backend / firewall / сеть:
  - `http://localhost:8080/health -> 200`;
  - активный Wi‑Fi профиль `cnrpm.internal`, категория `Private`;
  - portproxy активен: `0.0.0.0:8081 -> 127.0.0.1:8080`;
  - firewall rules для `8080`/`8081` присутствуют.
- Итоговый debug LAN URL: `http://192.168.0.236:8081/`
- Команды проверки:
  - `Invoke-WebRequest http://localhost:8080/health`
  - `netsh interface portproxy show v4tov4`
  - открыть `http://192.168.0.236:8081/health` с телефона в той же Wi‑Fi сети
- Результат: Android debug-конфигурация синхронизирована с текущим LAN IP. Проверка LAN URL с самого Windows-хоста возвращает socket access denied для `192.168.0.236:8080/8081`, поэтому финальный smoke должен выполняться с физического телефона.
- Rollback notes: для эмулятора вернуть `YASNO_API_BASE_URL=http://10.0.2.2:8080/`; для USB reverse — `http://127.0.0.1:8080/`.

## 2026-04-19 16:00 MSK — Current LAN physical-device endpoint

- Причина: debug-клиент был настроен на устаревший LAN IP `http://192.168.1.35:8080/`, который на текущей сети не отвечает.
- Android:
  - `local.properties` переключен на `YASNO_API_BASE_URL=http://172.20.10.8:8081/`;
  - добавлен debug-only `network_security_config.xml`, разрешающий cleartext HTTP к `172.20.10.8` и `10.0.2.2`; основной `main` security config оставлен строгим.
  - пересобран `:app:assembleDebug`, BuildConfig содержит `http://172.20.10.8:8081/`.
- Backend / firewall / сеть:
  - локальный backend отвечает на `http://localhost:8080/health`;
  - Docker-публикация `172.20.10.8:8080` не принимает TCP на текущем Wi-Fi интерфейсе;
  - добавлен Windows firewall allow rule для `8080` и `8081`;
  - добавлен `netsh interface portproxy`: `172.20.10.8:8081 -> 127.0.0.1:8080`.
- Cloudflare:
  - named tunnel контейнер подключился к Cloudflare edge и получил config для `api.yasno.ru -> http://localhost:8080`;
  - `api.yasno.ru` всё ещё `NXDOMAIN`, пока домен `yasno.ru` не делегирован на Cloudflare nameservers `asa.ns.cloudflare.com` и `newt.ns.cloudflare.com` у регистратора.
  - quick tunnel URL из логов `https://gnu-correlation-listing-examination.trycloudflare.com` на момент проверки не отвечает.
- Проверки:
  - `curl http://localhost:8080/health -> 200`;
  - `curl http://10.33.0.2:8080/health -> 200`;
  - `curl http://172.20.10.8:8081/health -> 000` с самого хоста, несмотря на активный portproxy listener. Требуется внешняя проверка с телефона в той же Wi-Fi сети: `http://172.20.10.8:8081/health`.
- Rollback notes: после включения Cloudflare NS и успешного `https://api.yasno.ru/health` переключить `YASNO_API_BASE_URL` на `https://api.yasno.ru/` и убрать LAN-only debug dependency.

## 2026-04-14 11:40 MSK — Диагностика 502/530 и безопасный cutover public host

- Причина: при регистрации и авторизации с физического устройства начали всплывать `502` и `530`; по факту это не ошибки backend auth-логики, а сбои внешнего публичного контура доступа.
- Android:
  - auth transport errors теперь показывают код и краткую расшифровку, например `Ошибка 502: шлюз не получил ответ от сервера` и `Ошибка 530: публичный канал сервера недоступен`.
- Backend:
  - auth routes не менялись; подтверждено, что сами коды `502/530` рождаются не в Ktor-роутах.
- Docker / tunnel:
  - `Start-YasnoNamedTunnel.ps1` больше не переключает Android на `api.yasno.ru` до успешного публичного health-check;
  - `Start-YasnoQuickTunnel.ps1` получил `-SyncAndroid` для временного восстановления debug-конфигурации после смены quick tunnel URL.
  - `docker-compose.tunnel.yml` и `docker-compose.named-tunnel.yml` переведены на `cloudflared --protocol http2`, потому что на текущей сети дефолтный QUIC давал повторяющиеся `timeout: no recent network activity`.
- DNS / firewall / сеть:
  - `api.yasno.ru` по состоянию на момент проверки всё ещё не резолвится публично (`NXDOMAIN`);
  - `CLOUDFLARE_TUNNEL_TOKEN` не найден ни в `backend/.env`, ни в переменных окружения текущего процесса.
- Итоговый публичный URL: целевой `https://api.yasno.ru/`, фактически пока не поднят.
- Команды проверки:
  - `nslookup api.yasno.ru`
  - `Get-ChildItem Env: | Where-Object { $_.Name -match 'CLOUDFLARE|TUNNEL|PUBLIC_API_HOST' }`
  - `if (Test-Path backend\.env) { Get-Content -Raw backend\.env } else { 'NO_BACKEND_ENV' }`
- Результат: пользователь получил понятную расшифровку edge-ошибок в auth UI; безопасный cutover на `api.yasno.ru` подготовлен кодом и скриптами, но сам стабильный внешний контур всё ещё блокируется отсутствием DNS route и named tunnel token.
- Rollback notes: до появления Cloudflare token и публичного route оставаться на quick tunnel как временном fallback; для смены host использовать `Start-YasnoQuickTunnel.ps1 -SyncAndroid`, а не ручное редактирование.

## 2026-04-14 10:40 MSK — Перезапуск quick tunnel через HTTP/2 и синхронизация Android

- Причина: действующий quick tunnel на дефолтном QUIC регулярно терял соединение с edge (`timeout: no recent network activity`), что провоцировало нестабильные `502/530` на клиенте.
- Android:
  - `local.properties` автоматически синхронизирован на новый quick tunnel host `https://school-lemon-nearly-called.trycloudflare.com/`;
  - после синхронизации пересобран `:app:assembleDebug`, чтобы debug-клиент использовал новый host.
- Backend:
  - backend auth-контракт не менялся; `yasno-api` был пересоздан вместе с quick tunnel overlay.
- Docker / tunnel:
  - quick tunnel перезапущен через обновлённый compose со значением `cloudflared --protocol http2`;
  - новый public fallback URL: `https://school-lemon-nearly-called.trycloudflare.com/`.
- DNS / firewall / сеть:
  - это всё ещё временный публичный URL без стабильного DNS имени;
  - проверка `wget -qO- https://school-lemon-nearly-called.trycloudflare.com/health` из контейнера `yasno-api` вернула `{"status":"ok","version":"0.1.0"}`.
- Итоговый публичный URL: временный `https://school-lemon-nearly-called.trycloudflare.com/`
- Команды проверки:
  - `.\backend\scripts\Start-YasnoQuickTunnel.ps1 -SyncAndroid`
  - `docker exec yasno-api sh -lc "wget -qO- https://school-lemon-nearly-called.trycloudflare.com/health"`
  - `.\gradlew.bat :app:assembleDebug --no-daemon`
- Результат: текущий рабочий debug-host обновлён без ручной правки `local.properties`; fallback tunnel и APK приведены к одному live URL.
- Rollback notes: при следующем рестарте quick tunnel host снова изменится; до появления named tunnel использовать только `Start-YasnoQuickTunnel.ps1 -SyncAndroid` как временную процедуру восстановления.

## 2026-04-14 10:15 MSK — Переключение Android на текущий quick tunnel

- Причина: текущий `YASNO_API_BASE_URL` указывал на устаревший quick tunnel host `turning-conditional-proprietary-within.trycloudflare.com`, который больше не резолвится; приложение из-за этого показывало ошибку связи с сервером.
- Android:
  - `local.properties` переключён на актуальный public host `https://webmaster-halloween-grade-elephant.trycloudflare.com/`.
- Backend:
  - backend не менялся; `yasno-api` остался healthy.
- Docker / tunnel:
  - по логам `yasno-quick-tunnel` поднят новый quick tunnel `https://webmaster-halloween-grade-elephant.trycloudflare.com/`;
  - старый quick tunnel URL больше не актуален.
- DNS / firewall / сеть:
  - проблема была не в локальном LAN и не в backend runtime, а в устаревшем публичном hostname клиента.
- Итоговый публичный URL: `https://webmaster-halloween-grade-elephant.trycloudflare.com/`
- Команды проверки:
  - `docker compose -f backend/docker-compose.yml -f backend/docker-compose.tunnel.yml logs quick-tunnel | Select-String 'trycloudflare.com'`
  - `docker exec yasno-api sh -lc "wget -qO- https://webmaster-halloween-grade-elephant.trycloudflare.com/health"`
- Результат: актуальный quick tunnel подтверждён, `/health` отвечает `{"status":"ok","version":"0.1.0"}`, Android-конфигурация переведена на текущий host.
- Rollback notes: при следующем рестарте quick tunnel снова сменит host; для стабильного URL нужен named tunnel или `api.yasno.ru`.

Этот файл — журнал изменений подключения между Android-приложением, Docker backend и публичным интернет-контуром.

Правило ведения:

- журнал append-only;
- новые записи добавляются сверху;
- каждая запись фиксирует фактическое изменение, проверку и откатный контекст;
- сюда заносятся изменения Android base URL, backend env, Docker compose, tunnel, DNS, firewall, App Links и reset links.

---

## Шаблон новой записи

### YYYY-MM-DD HH:MM MSK — Краткое название изменения

- Причина:
- Android:
- Backend:
- Docker / tunnel:
- DNS / firewall / сеть:
- Итоговый публичный URL:
- Команды проверки:
- Результат:
- Rollback notes:

---

## 2026-04-13 19:05 MSK — Временный откат Android на живой quick tunnel

- Причина: debug-клиент был переведён на `https://api.yasno.ru/`, но этот домен ещё не существует в DNS, из-за чего приложение стабильно показывало "Не удалось связаться с сервером".
- Android:
  - `local.properties` возвращён на текущий живой quick tunnel URL `https://turning-conditional-proprietary-within.trycloudflare.com/`.
- Backend:
  - backend не менялся; `yasno-api` оставался healthy.
- Docker / tunnel:
  - использован уже поднятый `yasno-quick-tunnel`.
- DNS / firewall / сеть:
  - подтверждено, что `api.yasno.ru` не резолвится публично;
  - проблема была в DNS/host-конфигурации клиента, а не в backend runtime.
- Итоговый публичный URL: временный `https://turning-conditional-proprietary-within.trycloudflare.com/`
- Команды проверки:
  - `nslookup api.yasno.ru`
  - `docker compose -f docker-compose.yml -f docker-compose.tunnel.yml logs quick-tunnel --tail 200`
  - пересборка `:app:assembleDebug`
- Результат: debug-конфигурация снова указывает на существующий публичный host; для фактического исправления на устройстве требуется установка новой debug-сборки.
- Rollback notes: после появления Cloudflare token и DNS route для `api.yasno.ru` вернуть `YASNO_API_BASE_URL` на канонический host.

## 2026-04-13 18:40 MSK — Подготовка named tunnel и канонического хоста `api.yasno.ru`

## 2026-04-13 18:40 MSK — Подготовка named tunnel и канонического хоста `api.yasno.ru`

- Причина: убрать зависимость от LAN IP и временного `trycloudflare` URL.
- Android:
  - канонический `YASNO_API_BASE_URL` переведён на `https://api.yasno.ru/`;
  - deep links расширены под `api.yasno.ru`, при этом `yasno.ru` оставлен как legacy host;
  - manifest подготовлен под HTTPS App Links для `api.yasno.ru`.
- Backend:
  - `PUBLIC_API_HOST`, `RESET_PASSWORD_BASE_URL` и `CORS_ALLOWED_HOSTS` стандартизированы под `api.yasno.ru`;
  - добавлен `/.well-known/assetlinks.json` из env/config.
- Docker / tunnel:
  - добавлен `docker-compose.named-tunnel.yml`;
  - добавлен `Start-YasnoNamedTunnel.ps1`;
  - добавлен `Set-YasnoApiBaseUrlMode.ps1`.
- DNS / firewall / сеть:
  - named tunnel требует внешнего Cloudflare route для `api.yasno.ru`;
  - без него локальный стек стартует, но публичный host не поднимется.
- Итоговый публичный URL: целевой `https://api.yasno.ru/`
- Команды проверки:
  - `.\backend\scripts\Start-YasnoNamedTunnel.ps1`
  - `Invoke-WebRequest https://api.yasno.ru/health`
- Результат: локальная часть подготовлена; фактический внешний запуск упирается в отсутствие Cloudflare token и DNS route.
- Rollback notes: для временного доступа можно вернуться к `Start-YasnoQuickTunnel.ps1`.

## 2026-04-13 17:55 MSK — Временный доступ через Cloudflare Quick Tunnel

- Причина: нужен был публичный URL без настройки роутера и DNS.
- Android:
  - `local.properties` временно переводился на `https://turning-conditional-proprietary-within.trycloudflare.com/`
- Backend:
  - `RESET_PASSWORD_BASE_URL` временно настраивался на quick tunnel host.
- Docker / tunnel:
  - поднят `yasno-quick-tunnel` через `docker-compose.tunnel.yml`.
- DNS / firewall / сеть:
  - внешний DNS не требовался;
  - URL менялся при рестарте tunnel.
- Итоговый публичный URL: временный `https://turning-conditional-proprietary-within.trycloudflare.com/`
- Команды проверки:
  - `docker compose -f docker-compose.yml -f docker-compose.tunnel.yml up -d quick-tunnel`
  - `docker compose -f docker-compose.yml -f docker-compose.tunnel.yml logs quick-tunnel --tail 200`
- Результат: временный публичный доступ работал, но URL был нестабильным.
- Rollback notes: перевести Android обратно на LAN IP или на канонический `api.yasno.ru`.

## 2026-04-13 17:20 MSK — Исправление конфигурации физического устройства и сетевой диагностики

- Причина: приложение пыталось ходить на emulator-only host и не могло подключиться с телефона.
- Android:
  - `YASNO_API_BASE_URL` переключался с `10.0.2.2` на текущий LAN IP хоста.
- Backend:
  - подтверждено, что `yasno-api` слушает `0.0.0.0:8080`.
- Docker / tunnel:
  - контейнеры `yasno-api` и `yasno-postgres` были healthy.
- DNS / firewall / сеть:
  - обнаружено, что текущий Wi‑Fi профиль Windows был `Public`;
  - были добавлены inbound rules на `80`, `443`, `8080`.
- Итоговый публичный URL: отсутствовал, использовался LAN host.
- Команды проверки:
  - `Invoke-WebRequest http://localhost:8080/health`
  - `netsh advfirewall show currentprofile`
  - `netsh advfirewall firewall show rule name="YASNO Direct API 8080"`
- Результат: Docker/backend были исправны, но LAN-доступ оставался зависимым от сети и не решал задачу стабильного внешнего подключения.
- Rollback notes: не применять LAN IP как постоянный base URL.

## 2026-04-13 17:05 MSK — Исправление серверной ошибки refresh token

- Причина: `login/register` периодически падали из-за коллизии refresh token в БД.
- Android:
  - пользовательская ошибка выглядела как нестабильное подключение и auth failure.
- Backend:
  - в refresh JWT добавлен уникальный `jti`, чтобы убрать `duplicate key value violates unique constraint refresh_tokens_token_key`.
- Docker / tunnel:
  - backend image пересобирался и перезапускался.
- DNS / firewall / сеть: без изменений.
- Итоговый публичный URL: не применимо.
- Команды проверки:
  - `docker compose up -d --build api`
  - ручные запросы `register/login`
- Результат: auth перестал падать по причине серверной коллизии токенов.
- Rollback notes: откат не требуется; изменение серверное и безопасное.
