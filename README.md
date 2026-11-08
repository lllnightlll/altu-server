# altu-server

Сервер очереди зашифрованных сообщений. Клиенты сами шифруют содержимое: сервер хранит только ciphertext, nonce и метаданные, а личность подтверждается подписью Ed25519 — без пароля.

Стек: Kotlin, Ktor, PostgreSQL, Exposed, HikariCP.

## Как это устроено

```text
клиент                         altu-server                      PostgreSQL
  │  POST /register               │                                │
  │  userId + tag + publicKey ──► │  сохранить пользователя     ──►│ users
  │                                │                                │
  │  POST /send + подпись       ──►│  проверить подпись, в очередь──►│ messages_queue
  │                                │                                │
  │  GET /messages/{userId}     ◄──│  pending для получателя     ◄──│
  │  PATCH /receivedMessages    ──►│  delivered_at = now()       ──►│
  │                                │                                │
  │                         каждый час :00                         │
  │                                │  удалить delivered          ──►│
```

Непрочитанные сообщения лежат в очереди, пока получатель их не заберёт и не подтвердит. В начале каждого часа удаляются только строки с уже проставленным `delivered_at`.

## Требования

- JDK 24
- Docker (для PostgreSQL 16)

## Запуск

Создайте `.env` в корне проекта. Файл не коммитится.

```env
POSTGRES_HOST=
POSTGRES_PORT=
POSTGRES_DB=
POSTGRES_USER=
POSTGRES_PASSWORD=
POSTGRES_POOL_SIZE=
PORT=
```

```bash
docker compose up -d
./gradlew run
```

Проверка: `GET http://localhost:<port>/health` → `ok; users=N`.

Схема создаётся из `docker/postgres/init.sql` только при первом создании тома. Если локальный PostgreSQL уже слушает `port`, поставьте в `.env` другой `POSTGRES_PORT` и пересоздайте контейнер: `docker compose up -d --force-recreate`.

## Авторизация

При регистрации клиент отдаёт **публичный** ключ Ed25519 (32 raw-байта, Base64). Приватный ключ остаётся на устройстве.

`POST /send`, `GET /messages/{userId}` и `PATCH /receivedMessages` требуют заголовки:

| Заголовок | Значение |
|---|---|
| `X-Timestamp` | Unix-время в миллисекундах. Допустимый сдвиг — 5 минут |
| `X-Signature` | Base64 подписи Ed25519, 64 байта |

Подписывается UTF-8 строка `{timestamp}\n{payload}`:

| Запрос | payload |
|---|---|
| `POST /send` | точное тело запроса |
| `PATCH /receivedMessages` | точное тело запроса |
| `GET /messages/{userId}` | `GET /messages/{userId}` |

Сервер берёт публичный ключ из БД и проверяет подпись. Неверная или просроченная подпись — `401`.

## API

Тела запросов — JSON. Ответы об ошибках — текст.

### `POST /register`

Регистрация без подписи. Клиент сам выбирает `userId`.

```json
{
  "userId": "550e8400-e29b-41d4-a716-446655440000",
  "tag": "alice",
  "publicKey": "<base64, 32 байта>"
}
```

`200` — пользователь создан. `409` — такой `userId` или `tag` уже есть. `400` — пустое тело, битый JSON, пустой tag или ключ не той длины.

### `POST /send`

Кладёт сообщение в очередь. Подпись должна принадлежать `fromUserId`.

```json
{
  "fromUserId": "…",
  "toUserId": "…",
  "chatId": "…",
  "nonce": "<base64>",
  "ciphertext": "<base64>"
}
```

`200` — `message queued: <messageId>`. Оба пользователя должны существовать.

### `GET /messages/{userId}`

Недоставленные сообщения получателя, не больше 100, по времени создания. Подпись — ключом этого `userId`.

```json
[
  {
    "messageId": "…",
    "fromUserId": "…",
    "toUserId": "…",
    "chatId": "…",
    "nonce": "<base64>",
    "ciphertext": "<base64>",
    "createdAt": "2026-08-25T00:00:00Z"
  }
]
```

### `PATCH /receivedMessages`

Подтверждение доставки. Помечаются только сообщения этого получателя, у которых `delivered_at` ещё пустой.

```json
{
  "userId": "…",
  "messageIds": ["…", "…"]
}
```

Пустой список — `200`: клиент может вызывать ack после каждого poll, даже если новых сообщений не было. Чужой, неизвестный или уже подтверждённый id — `400`.

## Данные

| Таблица | Что хранит |
|---|---|
| `users` | `user_id`, уникальный `tag`, `public_key`, `created_at` |
| `messages_queue` | отправитель, получатель, чат, `nonce`, `ciphertext`, `created_at`, `delivered_at` |

`nonce` и `ciphertext` — `BYTEA`. В HTTP они ходят как Base64.

## Структура

```text
src/main/kotlin/com/example/
  Application.kt          HTTP и проверка подписи
  auth/Ed25519.kt         проверка Ed25519 и свежесть timestamp
  config/                 .env и настройки пула
  database/               Exposed-таблицы, модели, репозитории
  jobs/                   почасовая очистка доставленных сообщений
docker/postgres/init.sql  схема при первом старте Postgres
```
