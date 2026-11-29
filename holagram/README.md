# HolaGram — сервер входов

Виртуальные номера HolaGram и коды входа, которые доставляются через бота в официальном Telegram.

Важно: это авторизация **внутри HolaGram**, а не вход в Telegram. Номера — внутренние
идентификаторы аккаунтов HolaGram, коды генерирует этот сервер. Ничего не отправляется в
`auth.sendCode` Telegram, никакие реальные номера и чужие аккаунты не используются.

## Как работает вход

1. Пользователь открывает бота в Telegram и отправляет `/start`.
2. Нажимает кнопку «Получить номер» — бот выдаёт **случайный** виртуальный номер HolaGram
   (случайная страна из списка: `+1 415 555 0123`, `+44 20 7946 0958`, `+81 90 1234 5678` …),
   привязанный к этому Telegram-аккаунту.
3. Пользователь вводит номер в HolaGram → `POST /api/auth/request`.
4. Сервер генерирует 6-значный код и отправляет его ботом в личный чат.
5. Пользователь вводит код → `POST /api/auth/verify` → сервер отдаёт токен сессии.

Правила номеров:

- номер случайный, страну выбрать нельзя;
- один Telegram-аккаунт — один номер, второй номер через кнопку не выдаётся (бот покажет текущий);
- номер привязан к Telegram-аккаунту, а не к устройству: на новом телефоне войдите тем же номером;
- номера существуют только внутри HolaGram, реальные звонки и SMS не используются.

Бот может писать только тем, кто сам нажал `/start` — это ограничение Telegram, обойти его нельзя.

## Запуск

Нужен Node.js 22+ (зависимостей нет).

```bash
cd holagram
cp .env.example .env        # вписать BOT_TOKEN из @BotFather
npm start                   # http://localhost:3000
```

Демо без бота (код печатается в консоль и показывается на экране входа):

```bash
npm run dev
```

`MOCK_BOT=1` включается только явно: без `BOT_TOKEN` сервер не стартует, чтобы коды не могли
случайно утечь в ответ клиенту. В демо-режиме номер создаётся запросом
`curl -X POST localhost:3000/api/dev/account`, а вместо кода в Telegram в ответе
`/api/auth/request` приходит `devCode`. Эндпоинт `/api/dev/account` закрыт, как только сервер
запущен с реальным токеном.

## Бот

1. @BotFather → `/newbot` → получить токен.
2. По желанию: `/setdescription`, `/setuserpic`, `/setcommands` (`start - получить номер`,
   `number - показать номер`).
3. Положить токен в `.env` как `BOT_TOKEN=...` и перезапустить сервер. Long polling, вебхук и
   публичный HTTPS-домен не нужны.

## Владелец

Telegram ID владельца задаётся в `OWNER_TG_ID` (по умолчанию `6025818386`). Остальным эти
команды недоступны — бот просто покажет обычную справку.

| Команда | Что делает |
| --- | --- |
| `/new` | выдать себе новый случайный номер (создаёт аккаунт, если его ещё нет); старый номер освобождается |
| `/set +1 415 555 0123` | перенести конкретный номер на свой аккаунт: номер отвязывается от прежнего владельца (ему бот пришлёт уведомление), при необходимости создаётся новый |

После `/new` и `/set` бот присылает номер с кнопкой «Скопировать номер». Прежний владелец
номера остаётся с аккаунтом без номера и может получить новый через `/start` → «Получить номер».

## API

| Метод | Путь | Тело | Ответ |
| --- | --- | --- | --- |
| `GET` | `/api/health` | — | `{ok, app, mock}` |
| `POST` | `/api/auth/request` | `{number}` | `{ok, numberPretty, expiresIn, resendAfter}` или `429 {error, retryAfter}` |
| `POST` | `/api/auth/verify` | `{number, code}` | `{ok, token, account}` |
| `GET` | `/api/me` | `Authorization: Bearer <token>` | `{ok, account}` |
| `POST` | `/api/auth/logout` | `Authorization: Bearer <token>` | `{ok}` |

Ошибки: `NUMBER_NOT_FOUND`, `TOO_SOON`, `RATE_LIMITED`, `CODE_INVALID`, `CODE_EXPIRED`,
`TOO_MANY_ATTEMPTS`, `DELIVERY_FAILED`. Тексты для пользователя приходят в `message`.

Номер принимается в любом виде (`+1 415 555 0123`, `14155550123`, `8 999 …`): сервер оставляет
только цифры, поэтому форматирование в клиенте не важно.

## Android-клиент

Вход в проекте заменён на HolaGram: `LaunchActivity.getClientNotActivatedFragment()` открывает
`org.telegram.ui.HolaGramLoginActivity` вместо `IntroActivity`/`LoginActivity`.

| Файл | Что делает |
| --- | --- |
| `TMessagesProj/.../ui/HolaGramLoginActivity.java` | экран номера → кода → «вы вошли» |
| `TMessagesProj/.../messenger/HolaGramAuth.java` | запросы к серверу и хранение токена |
| `TMessagesProj/.../ui/LaunchActivity.java` | точка входа, где логин Telegram заменён на HolaGram |

Адрес сервера — константа `HolaGramAuth.API_BASE` (`http://10.0.2.2:3000` — хост машины из
эмулятора). Для телефона укажите свой домен, например `https://hola.example.com`; cleartext HTTP
в манифесте уже разрешён, но для реального хостинга нужен HTTPS.

Токен сессии лежит в `SharedPreferences("holagram")` (`token`, `number`, `numberPretty`), поэтому
вход сохраняется между запусками; «Выйти из аккаунта» чистит его и вызывает `/api/auth/logout`.
Пока у HolaGram нет своего мессенджера (TDLib-авторизации), после входа показывается экран
«Вы вошли в HolaGram» с номером, а не список чатов телеграма.

Запросы к серверу:

```kotlin
POST https://<host>/api/auth/request  {"number": "+1 415 555 0123"}
POST https://<host>/api/auth/verify   {"number": "+1 415 555 0123", "code": "123456"}
-> {"ok":true,"token":"...","account":{...}}
```

Собрать APK в этой среде нельзя: нужны Android SDK 36, NDK 27.2.12479018 и 22 сабмодуля
(TDLib, boringssl и др.). Код Android-клиента написан под существующий проект, но не собирался.

### Сборка APK в GitHub Actions

Вместо VPS APK собирает workflow `.github/workflows/build-apk.yml` — через `Dockerfile` из корня
репозитория (тот же образ: JDK 17, SDK 36, NDK 27.2.12479018, CMake 3.22.1).

1. Actions → **Build HolaGram APK** → **Run workflow** (или пуш тега `v*`).
2. Внизу прогона, в разделе **Artifacts**, скачать `holagram-apk-<sha>`.
3. В архиве два APK и AAB:
   - `HolaGram-<версия>-<versionCode>-standalone.apk` — для телефона (без Google Services);
   - `HolaGram-<версия>-<versionCode>-huawei.apk` — для AppGallery;
   - `HolaGram-<версия>-<versionCode>.aab` — бандл для магазина.

   Всё подписано тестовым `TMessagesProj/config/release.keystore` из репозитория. Для публикации
   замените кистор и пароли в `gradle.properties` на свои. В `Dockerfile` результаты Huawei
   (`app-huawei.apk`) и standalone (`app.apk`) кладутся в разные подпапки
   (`build/outputs/apk/huawei`, `.../standalone`), а workflow переименовывает их в
   `...-huawei.apk` и `...-standalone.apk`, чтобы файлы не путались.

Полная afat-сборка (4 ABI + TDLib) идёт долго и может не уложиться в лимит job в 6 часов; если так
случится — запускайте workflow на теге и смотрите лог шага **Build APK**.

## Хостинг

Любой VPS или PaaS с Node 22+: `BOT_TOKEN` и `OWNER_TG_ID` в переменных окружения, `DATA_FILE`
на постоянном диске, `PORT` из окружения платформы. За nginx/caddy — `HOST=127.0.0.1` и
проксирование на порт.
Хранилище — один JSON-файл (`data/store.json`); для нескольких инстансов нужен внешний store.

## Что настроено по безопасности

- код живёт `CODE_TTL_SECONDS` (5 мин), 5 попыток ввода, потом аннулируется;
- пауза `CODE_COOLDOWN_SECONDS` между отправками и лимит `CODES_PER_HOUR` на номер;
- код хранится хешем, сравнивается за постоянное время;
- токены сессий — 32 случайных байта, срок `SESSION_TTL_DAYS`;
- `MOCK_BOT` запрещён при `NODE_ENV=production` — в демо-режиме коды отдаются клиенту.
