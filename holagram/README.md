# HolaGram — сервер входов

Виртуальные номера HolaGram и коды входа, которые доставляются через бота в официальном Telegram.

Важно: это авторизация **внутри HolaGram**, а не вход в Telegram. Номера — внутренние
идентификаторы аккаунтов HolaGram, коды генерирует этот сервер. Ничего не отправляется в
`auth.sendCode` Telegram, никакие реальные номера и чужие аккаунты не используются.

## Как работает вход

1. Пользователь открывает бота в Telegram и отправляет `/start`.
2. Бот выдаёт виртуальный номер HolaGram (`+7 999 000-00-01`), привязанный к этому Telegram-аккаунту.
3. Пользователь вводит номер в HolaGram → `POST /api/auth/request`.
4. Сервер генерирует 6-значный код и отправляет его ботом в личный чат.
5. Пользователь вводит код → `POST /api/auth/verify` → сервер отдаёт токен сессии.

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
случайно утечь в ответ клиенту. В демо-режиме на экране входа появляется кнопка «Создать
виртуальный номер», чтобы пройти цикл без Telegram; эндпоинт `/api/dev/account` закрыт, как
только сервер запущен с реальным токеном.

## Бот

1. @BotFather → `/newbot` → получить токен.
2. По желанию: `/setdescription`, `/setuserpic`, `/setcommands` (`start - получить номер`,
   `number - показать номер`).
3. Положить токен в `.env` как `BOT_TOKEN=...` и перезапустить сервер. Long polling, вебхук и
   публичный HTTPS-домен не нужны.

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
POST https://<host>/api/auth/request  {"number": "+7 999 000-00-01"}
POST https://<host>/api/auth/verify   {"number": "+7 999 000-00-01", "code": "123456"}
-> {"ok":true,"token":"...","account":{...}}
```

Собрать APK в этой среде нельзя: нужны Android SDK 36, NDK 27.2.12479018 и 22 сабмодуля
(TDLib, boringssl и др.). Код Android-клиента написан под существующий проект, но не собирался.

## Хостинг

Любой VPS или PaaS с Node 22+: `BOT_TOKEN` в переменных окружения, `DATA_FILE` на постоянном
диске, `PORT` из окружения платформы. За nginx/caddy — `HOST=127.0.0.1` и проксирование на порт.
Хранилище — один JSON-файл (`data/store.json`); для нескольких инстансов нужен внешний store.

## Что настроено по безопасности

- код живёт `CODE_TTL_SECONDS` (5 мин), 5 попыток ввода, потом аннулируется;
- пауза `CODE_COOLDOWN_SECONDS` между отправками и лимит `CODES_PER_HOUR` на номер;
- код хранится хешем, сравнивается за постоянное время;
- токены сессий — 32 случайных байта, срок `SESSION_TTL_DAYS`;
- `MOCK_BOT` запрещён при `NODE_ENV=production` — в демо-режиме коды отдаются клиенту.
