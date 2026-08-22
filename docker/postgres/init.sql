CREATE TABLE IF NOT EXISTS users (
    user_id UUID PRIMARY KEY,
    -- Постоянный UUID пользователя.

    tag TEXT NOT NULL UNIQUE,
    -- Уникальный публичный тег пользователя.

    public_key BYTEA NOT NULL,
    -- Ed25519 public key (32 raw bytes).

    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
    -- Время регистрации пользователя.
);


CREATE TABLE IF NOT EXISTS messages_queue (
    message_id UUID PRIMARY KEY,
    -- UUID сообщения на сервере.

    from_user_id UUID NOT NULL,
    -- UUID отправителя.

    to_user_id UUID NOT NULL,
    -- UUID получателя.

    chat_id UUID NOT NULL,
    -- UUID чата.

    nonce BYTEA NOT NULL,
    -- Одноразовый параметр шифрования.

    ciphertext BYTEA NOT NULL,
    -- Зашифрованное содержимое сообщения.

    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- Время создания сообщения на сервере.

    delivered_at TIMESTAMPTZ
    -- Время подтверждения доставки.
);


CREATE INDEX IF NOT EXISTS messages_queue_recipient_idx
    ON messages_queue(to_user_id, delivered_at, created_at);