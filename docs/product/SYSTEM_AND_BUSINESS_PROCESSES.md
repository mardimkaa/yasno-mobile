# System And Business Processes

## Системный процесс: расчет relation-state

```mermaid
flowchart TD
    A[Загрузить relation snapshot] --> B{Есть approved membership?}
    B -->|Да| C[OWNER / ADMIN / MEMBER]
    B -->|Нет| D{Есть pending membership?}
    D -->|Да| E[PENDING или PENDING_AND_SUBSCRIBER]
    D -->|Нет| F{Есть approved membership elsewhere?}
    F -->|Да| G[BLOCKED_BY_OTHER_MEMBERSHIP]
    F -->|Нет| H{Есть pending application elsewhere?}
    H -->|Да| I[BLOCKED_BY_OTHER_APPLICATION]
    H -->|Нет| J{Есть подписка?}
    J -->|Да| K[SUBSCRIBER]
    J -->|Нет| L[NONE]
```

## Системный процесс: отзыв доступа к чату

```mermaid
flowchart TD
    A[Выход / исключение / потеря роли] --> B[Обновить membership state]
    B --> C[Пересчитать relation-state]
    C --> D{Осталось approved membership?}
    D -->|Нет| E[Закрыть доступ к чату]
    D -->|Да| F[Сохранить доступ]
```

## Системный процесс: cache-first загрузка данных

```mermaid
flowchart TD
    A[Запрос списка или карточки] --> B{Есть свежий локальный кеш?}
    B -->|Да| C[Вернуть данные из Room]
    B -->|Нет| D[Запросить backend]
    D --> E[Обновить Room]
    E --> F[Вернуть актуальные данные]
```

## Системный процесс: загрузка баннера мероприятия

```mermaid
sequenceDiagram
    participant U as Пользователь
    participant A as Android App
    participant B as Backend

    U->>A: Выбрать изображение
    A->>B: multipart upload /api/v1/uploads/images
    B-->>A: image_url
    A->>B: POST /api/v1/events c banner_image_url
    B-->>A: EventDto с banner_image_url
```

## Бизнес-процесс владельца

- Управление жизненным циклом состава:
  - просмотреть заявки;
  - принять решение;
  - назначить администратора;
  - снять администратора;
  - исключить участника;
  - передать владение.

## Бизнес-процесс участника

- Просматривать профиль СНО
- Получать приоритет контента своего СНО
- Участвовать в чате
- Выходить из СНО

## Бизнес-процесс подписчика

- Следить за публичным контентом СНО
- Подавать заявку на вступление, если не нарушены глобальные ограничения
- Отписываться без влияния на членские статусы
