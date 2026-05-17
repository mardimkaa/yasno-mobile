# ЯСНО — Data Model

> **Источники**: `ddl.sql`, `erd.mmd`, `json_schemas.json`, `pii_security_matrix.md`

## Обзор

13 таблиц PostgreSQL: 6 основных + 4 junction + 3 lookup.

```
┌─────────┐     ┌──────────────┐     ┌────────┐
│  users  │────▶│sno_memberships│◀────│  sno   │
└────┬────┘     └──────────────┘     └───┬────┘
     │                                    │
     │          ┌────────────┐           │
     ├─────────▶│   events   │◀──────────┘
     │          └─────┬──────┘
     │                │
     │          ┌─────▼──────────┐
     ├─────────▶│event_applications│
     │          └────────────────┘
     │
     ├─────────▶ user_social_links
     ├─────────▶ notifications
     └─────────▶ audit_log
```

Полная ER-диаграмма: [`erd.mmd`](erd.mmd) (Mermaid).

---

## Таблицы

### Основные

| Таблица | Описание | PII | Кол-во индексов |
|---------|----------|-----|-----------------|
| `users` | Пользователи (студенты, руководители СНО) | email, ФИО, дата рождения, fcm_token | 8 |
| `sno` | Студенческие научные общества | — | 3 |
| `events` | Мероприятия | — | 6 |
| `event_applications` | Заявки на участие | contact_info | 3 |
| `notifications` | Push-уведомления | — | 3 |
| `audit_log` | Аудит действий | ip_address | 3 |

### Junction (связи many-to-many)

| Таблица | Связь |
|---------|-------|
| `sno_memberships` | users ↔ sno |
| `event_tags` | events ↔ tags |
| `user_social_links` | users → social links |
| `sno_social_links` | sno → social links |

### Lookup (справочники)

| Таблица | Значения |
|---------|----------|
| `roles` | student, member, leader |
| `event_categories` | seminar, conference, workshop, hackathon, lecture, other |
| `tags` | произвольные теги мероприятий |

---

## Ключевые поля и ограничения

### users

```sql
id              UUID PRIMARY KEY
firebase_uid    VARCHAR UNIQUE          -- мост к Firebase Auth
email           TEXT (AES-256-GCM)      -- PII, зашифровано на уровне приложения
first_name      VARCHAR(100)            -- PII
last_name       VARCHAR(100)            -- PII
middle_name     VARCHAR(100)            -- nullable
role_id         INT → roles(id)
university_id   UUID → universities(id)
fcm_token       TEXT                    -- PII, ротируется при logout
is_active       BOOLEAN DEFAULT true
created_at      TIMESTAMPTZ
updated_at      TIMESTAMPTZ             -- auto-trigger
```

### events

```sql
id                  UUID PRIMARY KEY
title               VARCHAR(300)
description         TEXT
start_date_time     TIMESTAMPTZ         -- CHECK: end > start
end_date_time       TIMESTAMPTZ
location            VARCHAR(500)
is_online           BOOLEAN DEFAULT false
online_link         VARCHAR(500)        -- CHECK: required if is_online
organizer_id        UUID → users(id)
sno_id              UUID → sno(id)
category_id         INT → event_categories(id)
event_type          VARCHAR(20)         -- OPEN | CLOSED | INTERNAL
status              VARCHAR(20)         -- PLANNED | IN_PROGRESS | COMPLETED | CANCELLED
approval_status     VARCHAR(20)         -- PENDING | APPROVED | REJECTED
registration_deadline TIMESTAMPTZ       -- CHECK: <= start_date_time
is_archived         BOOLEAN DEFAULT false
banner_image_url    VARCHAR(500)
```

### event_applications

```sql
id          UUID PRIMARY KEY
user_id     UUID → users(id)
event_id    UUID → events(id)
contact_info TEXT (AES-256-GCM)         -- PII
status      VARCHAR(20)                 -- PENDING | APPROVED | REJECTED
reviewed_by UUID → users(id)
UNIQUE(user_id, event_id)               -- один пользователь — одна заявка
```

### sno_memberships

```sql
id          UUID PRIMARY KEY
sno_id      UUID → sno(id)
user_id     UUID → users(id)
position    VARCHAR(20)                 -- chairman | deputy | secretary | member
status      VARCHAR(20)                 -- pending | approved | rejected
joined_at   TIMESTAMPTZ                 -- заполняется при approved
UNIQUE(sno_id, user_id)
```

---

## PII и шифрование

Подробная матрица: [`pii_security_matrix.md`](pii_security_matrix.md).

| Поле | Тип PII | Шифрование | Срок хранения |
|------|---------|-----------|---------------|
| users.email | Контакт | AES-256-GCM + TDE | Время жизни аккаунта |
| users.first_name, last_name | Идентификация | TDE | Время жизни аккаунта |
| users.date_of_birth | Идентификация | AES-256-GCM + TDE | Время жизни аккаунта |
| users.fcm_token | Устройство | TDE | Ротация при logout |
| event_applications.contact_info | Контакт | AES-256-GCM | Мероприятие + 1 год |
| audit_log.ip_address | Сеть | TDE | 90 дней → анонимизация |

---

## Backend vs DDL

В текущем бэкенде (Ktor + Exposed, `Tables.kt`) используется упрощённая схема из **7 таблиц** (без junction-таблиц для тегов и social links — они хранятся как JSON-поля). Полная нормализованная схема из 13 таблиц описана в `ddl.sql` и является целевой для production.

| Аспект | Backend (Tables.kt) | Target (ddl.sql) |
|--------|---------------------|-------------------|
| Теги мероприятий | JSON-массив в events.tags | Нормализованная `event_tags` |
| Social links | JSON-массив в users/sno | Нормализованные `user_social_links`, `sno_social_links` |
| Роли | Строка в users.role | FK → `roles` lookup table |
| Категории | Строка в events.category | FK → `event_categories` lookup table |
| PII-шифрование | Plaintext | AES-256-GCM на уровне приложения |
| Audit log | Отсутствует | Полная таблица `audit_log` |

---

## Firestore → PostgreSQL миграция

Подробный runbook: [`../migration/RUNBOOK.md`](../migration/RUNBOOK.md).

| Firestore Collection | PostgreSQL Table(s) | Ключевые изменения |
|---------------------|--------------------|--------------------|
| `users/{uid}` | `users` + `user_social_links` + `sno_memberships` | Нормализация массивов, шифрование PII |
| `events/{auto}` | `events` + `event_tags` | Нормализация тегов, удаление `organizerName` |
| `applications/{auto}` | `event_applications` | Удаление `userName`, rename `timestamp` → `created_at` |
| `sno/{auto}` | `sno` + `sno_social_links` | Удаление computed counts |
