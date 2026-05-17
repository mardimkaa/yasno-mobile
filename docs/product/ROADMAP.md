# Roadmap

## Current backend sync point

- Backend now owns SNO membership invariants and owner roster/moderation discovery.
- Backend now guards event creation by SNO content-management permissions.
- Event capacity is connected across backend schema/API and Android API/mappers.
- Event categories are normalized to fixed format codes across backend and Android: `conference`, `webinar`, `round_table`, `workshop`, `other`.
- University list/create is connected across backend schema/API and Android Create SNO flow.
- Create SNO now navigates to the created SNO profile and syncs owner relation locally.
- Create SNO now attaches the creator user to the selected university and refreshes current user state.
- Owner queue and composition management are connected in Android for approve/reject decisions.
- Advanced owner actions are connected: promote/demote admin, remove member and transfer ownership.
- Android keeps SNO subscriptions locally until a dedicated backend subscription model is introduced, but profile now displays local subscriptions separately from memberships.
- Profile edit now persists only backend-supported `profile_description`; education fields are read-only backend data and are not fake-saved.
- Root Android test/build verification passes after launcher fallback resource cleanup.
- Stage 2A social-event slice is connected: personal profile event blocks, public user profile route, ordered event responsibles, responsibility invites and contextual Event -> SNO/User navigation.
- Stage 2B social-event expansion is connected: personal wall publishing, SNO wall publishing, mixed User/SNO wall read-model routes, public profile wall, event edit for accepted responsibles/owner/admin, richer Home feed, unread badges, cursor/status-paginated target-aware notifications including moderation cases, compact and full-screen paginated activity history for Event/SNO/User, reactive moderation and optimistic version conflicts for posts/events/responsibles/moderation cases.
- Text-only Chat MVP is connected: root `Сообщения`, backend chat list/message routes and SNO member/owner access checks. Remaining chat work is access revoke UX, realtime/push/read receipts, moderation and attachments.
- The next backend-dependent product step is either comments/reactions, wall load-more UI, backend subscriptions, or expanding chat beyond MVP.

## Этап 0. Документационный фундамент

- Поднять комплект `.md`-документов
- Зафиксировать сущности, роли, state machine и экранную карту
- Назначить документацию обязательной частью Definition of Done
- Вести `IMPLEMENTATION_AUDIT.md`, `API_CONTRACTS.md`, `CTA_REGISTRY.md` и `DECISIONS_CHANGELOG.md`

## Этап 1. Фундамент сущностей и инвариантов

- Университет
- СНО
- Подписка
- Заявка
- Членство
- Роли

Зависимость:
- Без этого нельзя переходить к профилю СНО и membership workflow.

## Этап 2. Базовый контур СНО

- Выбор/создание университета
- Создание СНО
- Профиль СНО как state-driven экран

## Этап 3. Membership workflow

- Подписка / отписка
- Подача заявки
- Отзыв заявки
- Очередь заявок: реализовано
- Одобрение / отклонение: реализовано
- Выход из СНО
- Назначение / снятие администратора: реализовано
- Передача владения: реализовано
- Исключение участника: реализовано

## Этап 4. Контентный / социально-событийный контур

- Публикации
- Мероприятия СНО
- Создание публикации
- Создание мероприятия
- Прикрепление изображения к мероприятию через upload API
- Сохранение и отображение вместимости мероприятия
- Фиксированные категории мероприятий как форматы событий
- Локальный cache-first слой для событий и СНО
- Stage 2A: несколько ответственных мероприятия, приглашение со-ответственного, порядок вклада, личный раздел мероприятий и публичный профиль пользователя: реализовано
- Stage 2B: публикации, личный composer публикаций, mixed стены User/SNO через `WallItem`, редактирование мероприятий для owner/admin/accepted responsible, richer feed с pagination, unread badges, cursor/status-paginated уведомления с target navigation включая moderation cases, compact/full-screen paginated activity history User/SNO/Event, reactive moderation и conflict contracts: реализовано как рабочий вертикальный срез
- Осталось вне Stage 2B: comments/reactions/media posts, wall load-more UI, moderation dashboard, push delivery

## Этап 5. Discovery

- Главная лента
- Приоритет `Мое СНО -> Подписки -> Рекомендации`
- Экран мероприятий
- Карта мероприятий
- Фильтры

## Этап 6. Чат СНО

- Вход в чат: реализовано через root tab `Сообщения` и auto-open при одном доступном чате
- Доступ по ролям: реализовано для владельца и approved members
- Text-only сообщения: реализованы list/page/send
- Потеря доступа при выходе/исключении: частично покрыта backend access check; отдельный revoke UX не реализован
- Не реализовано: unread/read receipts, realtime, push, attachments, moderation внутри чата

## Правило этапности

- Новый экран вводится только тогда, когда за ним стоит законченный пользовательский сценарий.
- Новый CTA вводится только тогда, когда у него есть валидный конечный результат.
