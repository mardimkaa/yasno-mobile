# ЯСНО Backend — API Reference

> **Фреймворк**: Ktor 2.x + Exposed ORM
> **База**: PostgreSQL 16
> **Авторизация**: JWT (HMAC256)
> **Базовый URL**: `http://localhost:8080`

---

## Аутентификация

Все защищённые эндпоинты требуют заголовок:

```
Authorization: Bearer <access_token>
```

Токены:
- **Access token** — 1 час (`jwt.accessTokenExpireMs`), содержит claims: `sub` (userId), `role`
- **Refresh token** — 30 дней (`jwt.refreshTokenExpireMs`), содержит claim: `type=refresh`

---

## Эндпоинты

### Health

| Метод | Путь | Auth | Описание |
|-------|------|------|----------|
| GET | `/health` | Нет | Проверка состояния сервера |

Ответ: `{"status": "ok", "version": "0.1.0"}`

---

### Auth — `/api/v1/auth`

| Метод | Путь | Auth | Описание |
|-------|------|------|----------|
| POST | `/api/v1/auth/login` | Нет | Вход по email/паролю |
| POST | `/api/v1/auth/register` | Нет | Регистрация |
| POST | `/api/v1/auth/google` | Нет | Вход через Google ID token |
| POST | `/api/v1/auth/refresh` | Нет | Обновление access token |
| POST | `/api/v1/auth/password/change` | Да | Смена пароля |
| POST | `/api/v1/auth/password/reset` | Нет | Запрос сброса пароля |
| POST | `/api/v1/auth/logout` | Да | Выход (инвалидация refresh tokens) |

#### POST `/api/v1/auth/login`

```json
// Request
{ "email": "user@example.com", "password": "password123" }

// Response 200
{
  "user": { "id": "uuid", "email": "...", "first_name": "...", "last_name": "...", "role": "student" },
  "access_token": "eyJ...",
  "refresh_token": "eyJ...",
  "expires_in": 3600000
}
```

Валидация: email >= 5 символов с `@`, password >= 6 символов.

#### POST `/api/v1/auth/register`

```json
// Request
{
  "email": "user@example.com",
  "password": "password123",
  "first_name": "Иван",
  "last_name": "Петров",
  "middle_name": "Сергеевич"  // опционально
}

// Response 201 — аналогично login
```

Валидация: email >= 5, password >= 8, firstName/lastName 2-50 символов.

#### POST `/api/v1/auth/google`

Backend проверяет Google ID token локальным `GoogleIdTokenVerifier`: подпись, `aud`, `iss` и срок действия. Список допустимых OAuth client IDs задается серверным env `GOOGLE_CLIENT_IDS` через запятую.

```json
// Request
{ "id_token": "eyJ..." }

// Response 200 — аналогично login/register
{
  "user": { "id": "uuid", "email": "...", "first_name": "...", "last_name": "...", "role": "student" },
  "access_token": "eyJ...",
  "refresh_token": "eyJ...",
  "expires_in": 3600000
}
```

Ошибки: `400` для пустого token, `401` для invalid/expired token, `403` для inactive user, `409` для небезопасной привязки или конфликта аккаунтов, `503` если `GOOGLE_CLIENT_IDS` не настроен.

#### POST `/api/v1/auth/refresh`

```json
// Request
{ "refresh_token": "eyJ..." }

// Response 200
{ "access_token": "eyJ...", "expires_in": 3600000 }
```

Старый refresh token удаляется (однократное использование).

---

### Users — `/api/v1/users`

Все эндпоинты требуют авторизацию.

| Метод | Путь | Описание |
|-------|------|----------|
| GET | `/api/v1/users/me` | Текущий пользователь |
| GET | `/api/v1/users/{id}` | Профиль по ID |
| PUT | `/api/v1/users/{id}` | Обновление профиля (включая `profile_image_url`) |
| GET | `/api/v1/users/me/applications` | Мои заявки на мероприятия |

> Загрузка/смена/удаление аватара выполняется в два шага:
> 1. `POST /api/v1/uploads/images` — клиент загружает сжатое изображение через общий
>    pipeline (multipart, SHA-256 dedup). В ответе приходит каноничный URL.
> 2. `PUT /api/v1/users/{id}` с полем `profile_image_url` — установить полученный URL,
>    либо передать пустую строку, чтобы очистить аватар.

#### PUT `/api/v1/users/{id}`

Доступ: свой профиль или роль `leader`.

```json
// Request (все поля опциональны)
{
  "first_name": "Иван",
  "last_name": "Петров",
  "middle_name": "Сергеевич",
  "profile_description": "Студент 3 курса",
  "social_links": [
    { "platform": "telegram", "url": "https://t.me/username" }
  ]
}
```

#### UserDto — формат ответа

```json
{
  "id": "uuid",
  "email": "user@example.com",
  "first_name": "Иван",
  "last_name": "Петров",
  "middle_name": "Сергеевич",
  "role": "student",
  "university_id": "uuid",
  "profile_description": "...",
  "profile_image_url": "https://...",
  "social_links": [{ "platform": "telegram", "url": "..." }],
  "is_active": true
}
```

---

### Events — `/api/v1/events`

Все эндпоинты требуют авторизацию.

| Метод | Путь | Описание |
|-------|------|----------|
| GET | `/api/v1/events` | Список мероприятий (с фильтрацией и пагинацией) |
| GET | `/api/v1/events/{id}` | Детали мероприятия |
| POST | `/api/v1/events` | Создание мероприятия |
| PUT | `/api/v1/events/{id}` | Обновление мероприятия |
| DELETE | `/api/v1/events/{id}` | Удаление мероприятия |
| POST | `/api/v1/uploads/images` | Загрузка изображения для баннера мероприятия |

#### GET `/api/v1/events`

Query-параметры:

| Параметр | Тип | По умолчанию | Описание |
|----------|-----|-------------|----------|
| `status` | string | — | Фильтр по статусу (PLANNED, IN_PROGRESS, COMPLETED, CANCELLED) |
| `category` | string | — | Фильтр по категории |
| `is_online` | boolean | — | Только онлайн/офлайн |
| `sno_id` | string | — | Фильтр по СНО |
| `q` | string | — | Полнотекстовый поиск по названию |
| `page` | int | 0 | Номер страницы |
| `size` | int | 20 | Размер страницы (макс. 100) |

Ответ:

```json
{
  "content": [{ "id": "...", "title": "...", ... }],
  "page": 0,
  "size": 20,
  "total_elements": 150,
  "total_pages": 8
}
```

#### POST `/api/v1/events`

```json
{
  "title": "Научная конференция",
  "description": "...",
  "start_date_time": "2026-04-01T10:00:00Z",
  "end_date_time": "2026-04-01T18:00:00Z",
  "location": "Ауд. 301",
  "is_online": false,
  "sno_id": "uuid",
  "category": "conference",
  "tags": ["наука", "физика"],
  "banner_image_url": "https://api.yasno.ru/uploads/images/banner.jpg",
  "event_type": "OPEN"
}
```

#### POST `/api/v1/uploads/images`

- `Content-Type`: `multipart/form-data`
- Поле формы: `file`
- Поддерживаемые форматы: `jpg`, `jpeg`, `png`, `webp`, `gif`
- Ограничение: до `10 МБ`, максимальная сторона изображения — `2560px`

```json
// Response 200
{
  "image_url": "/uploads/images/banner.jpg",
  "sha256": "...",
  "mime_type": "image/jpeg",
  "size_bytes": 123456,
  "width": 1600,
  "height": 900,
  "deduplicated": false
}
```

---

### Event Applications — `/api/v1/events/{eventId}/applications`

| Метод | Путь | Описание |
|-------|------|----------|
| POST | `/api/v1/events/{eventId}/applications` | Подать заявку |
| GET | `/api/v1/events/{eventId}/applications` | Все заявки на мероприятие |
| PUT | `/api/v1/applications/{id}/status` | Изменить статус заявки |

```json
// PUT /api/v1/applications/{id}/status
{ "status": "APPROVED" }  // PENDING | APPROVED | REJECTED
```

---

### SNO — `/api/v1/sno`

| Метод | Путь | Описание |
|-------|------|----------|
| GET | `/api/v1/sno` | Список всех СНО |
| GET | `/api/v1/sno/{id}` | Детали СНО |
| POST | `/api/v1/sno/{id}/membership` | Запрос на вступление |
| PUT | `/api/v1/sno/membership/{id}/status` | Одобрение/отклонение |

#### SnoDto

```json
{
  "id": "uuid",
  "full_name": "СНО Информатики",
  "description": "...",
  "university_id": "uuid",
  "head_id": "uuid",
  "profile_image_url": "https://...",
  "social_links": [{ "platform": "vk", "url": "..." }],
  "member_count": 42,
  "event_count": 15
}
```

---

### Notifications — `/api/v1/notifications`

| Метод | Путь | Описание |
|-------|------|----------|
| GET | `/api/v1/notifications` | Все уведомления текущего пользователя |
| PUT | `/api/v1/notifications/{id}/read` | Отметить как прочитанное |
| PUT | `/api/v1/notifications/read-all` | Отметить все как прочитанные |
| DELETE | `/api/v1/notifications/{id}` | Удалить уведомление |

#### NotificationDto

```json
{
  "id": "uuid",
  "user_id": "uuid",
  "type": "event_new",
  "title": "Новое мероприятие",
  "body": "Добавлена научная конференция",
  "payload": { "event_id": "uuid" },
  "is_read": false,
  "created_at": "2026-03-24T10:00:00Z"
}
```

Типы уведомлений: `event_new`, `application_status`, `membership_status`, `system`.

---

## Коды ошибок

| Код | Значение |
|-----|---------|
| 400 | Невалидные данные запроса |
| 401 | Не авторизован / токен истёк |
| 403 | Нет прав (TODO: не реализовано на большинстве эндпоинтов — см. CODE_REVIEW.md C2, H3-H5) |
| 404 | Ресурс не найден |
| 409 | Конфликт (email уже занят, повторная заявка) |
| 500 | Внутренняя ошибка сервера |

---

## Запуск

```bash
cd backend

# Через Docker (рекомендуется)
docker compose up -d

# Или локально (нужен PostgreSQL на localhost:5432)
export DATABASE_PASSWORD=your_password
export JWT_SECRET=your-secret-min-32-characters-long
./gradlew run
```

## Тестовые данные

Схема БД создается Flyway-миграциями при старте backend. Тестовые данные больше не применяются автоматически.

`src/main/resources/db/dev_seed.sql` сейчас намеренно пустой. Новые seed-данные нужно добавлять туда только после согласования фактического наполнения.

Для очистки локальной Docker-БД без удаления схемы и истории Flyway:

```bash
CONFIRM_CLEAR_DB=yes scripts/clear-db.sh
```

В PowerShell:

```powershell
.\scripts\Clear-YasnoDatabase.ps1 -Force
```

---

## Известные проблемы

См. [CODE_REVIEW.md](../CODE_REVIEW.md) и [SECURITY_SWEEP.md](../security/SECURITY_SWEEP.md) для полного списка. Ключевые:

- **C1**: SQL injection в поиске мероприятий (LIKE interpolation)
- **C2-C3**: Отсутствие авторизации на mutation-эндпоинтах (IDOR)
- **C4**: Hardcoded JWT secret в application.yaml
- **H1**: Refresh token принимается как access token
- **H2**: Неполная ротация refresh tokens

---

## SNO membership contract (current)

### Status enum

- `PENDING`
- `APPROVED`
- `REJECTED`

All membership statuses are normalized to uppercase in API responses.

### Membership endpoints

| Method | Path | Description |
|-------|------|-------------|
| GET | `/api/v1/users/me/memberships` | Current user SNO relations, including owner relation as `APPROVED` + `leader` |
| POST | `/api/v1/sno/{id}/membership` | Request membership in the selected SNO |
| DELETE | `/api/v1/sno/{id}/membership` | Leave SNO or withdraw the current membership request |
| GET | `/api/v1/sno/{id}/memberships?status=PENDING|APPROVED|REJECTED` | Owner-facing SNO roster and moderation queue |
| PUT | `/api/v1/sno/membership/{id}/status` | Approve or reject a membership request |

### Backend invariants

- A user cannot create a new SNO if they already own an SNO or have another active SNO relation.
- A user cannot create a new membership request if they already own an SNO or have another active SNO relation.
- Approval is rejected if the target user already has another active SNO relation.
- The owner cannot leave an SNO through the regular membership deletion route.

### Temporary scope decision

- SNO subscriptions are still stored locally in the Android app.
- Backend is currently the source of truth for memberships only.
