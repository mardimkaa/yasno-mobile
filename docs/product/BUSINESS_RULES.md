# Business Rules

## Backend implementation status

- Membership statuses are normalized to uppercase enum values: `PENDING`, `APPROVED`, `REJECTED`.
- Backend blocks creation of a new SNO when the user already owns an SNO or has another active SNO relation.
- Backend blocks a new membership request when the user already has another active SNO relation.
- Backend exposes an owner-facing roster endpoint: `GET /api/v1/sno/{id}/memberships`.
- Android uses the owner-facing roster/status endpoints for composition, pending applications, approve and reject decisions.
- Android uses backend role, removal and ownership endpoints for advanced owner actions.
- Backend exposes a university catalog endpoint and idempotent university creation for Create SNO.
- Backend rejects SNO creation when `university_id` is missing or unknown.
- Backend attaches the SNO creator to the selected university during SNO creation.
- Backend allows event creation only for the target SNO owner or approved content-manager roles.
- Backend rejects event registration when `max_participants > 0` and the event is full.
- Backend stores event categories as fixed canonical format codes and rejects unknown non-blank values.
- Backend stores ordered event responsibles and responsibility invites.
- Android separates personal profile events into responsible planned/completed and registered events.
- Backend stores text posts, feed projections, activity entries, audit entries and moderation cases.
- Backend exposes mixed User/SNO wall read-models as `WallItem` cursor pages over posts, events and significant activity.
- Android exposes SNO wall publishing, mixed User/SNO walls, richer Home feed, unread notification badges, paginated notification inbox filters, post/event moderation actions, moderation case detail actions and compact/full-screen activity history for Event/SNO/User contexts.
- Notifications carry target information for contextual navigation and are listed through cursor pagination with `all`, `unread` and `read` filters.
- SNO subscriptions remain local-only in the Android app for now and are not yet synchronized by backend.

## Инварианты

- У СНО всегда один владелец.
- Один пользователь может создать только одно СНО.
- Нельзя иметь два одновременных членства в СНО.
- Нельзя иметь две одновременные pending-заявки в разные СНО.
- Нельзя быть владельцем более одного СНО.
- Подписка не открывает доступ к чату и управлению.
- Владелец не может выйти из СНО до передачи прав.
- Только владелец СНО видит `Управление участниками` в профиле СНО.
- Назначение администратора доступно только для approved non-owner участника.
- Снятие администратора переводит approved non-owner администратора обратно в участники.
- Исключение approved non-owner участника или администратора удаляет membership и возвращает пользователя в состояние `Не связан`.
- Передача владения доступна только approved non-owner участнику или администратору того же СНО.
- После передачи владения новый владелец становится `snos.head_id`, а прежний владелец остается approved admin.
- После передачи владения Android закрывает owner-management экран, потому что текущий пользователь больше не владелец.
- У мероприятия всегда должен быть минимум один ответственный.
- Основной ответственный определяется записью `contribution_order = 0`.
- Порядок ответственных хранится как вклад и меняется только полной атомарной перестановкой списка.
- Со-ответственный появляется только после принятия приглашения.
- Изменяемый социальный контент имеет `version`; stale update/hide/restore/reorder операции отклоняются конфликтом версии.
- Activity history хранится как append-only история фактов и не является inbox-уведомлением пользователя.

## Контентные правила

- СНО создается только с `university_id` из справочника университетов.
- Если университета нет в списке, пользователь выбирает `Другое / не найдено в списке`, вводит название, backend создает или возвращает существующий университет.
- Создатель СНО считается прикрепленным к выбранному университету; после создания `users.university_id` должен совпадать с `snos.university_id`.

- Публикации и мероприятия создают только владелец и администраторы.
- Текущий role-gate создания мероприятий не расширяется: approved member без content-management роли не получает право создать мероприятие.
- Публикации на стене СНО создают только текущие content managers этого СНО; approved member без admin/owner/global роли не получает право публиковать от лица СНО.
- Личные публикации хранятся от лица автора; текущий пользователь создает их из собственного профиля, чужие публичные профили остаются read-only.
- Приглашать со-ответственных могут основной ответственный, владелец СНО и администратор СНО.
- Принять или отклонить приглашение может только приглашенный пользователь.
- Редактировать мероприятие могут владелец/администратор СНО и accepted responsibles.
- Участие в мероприятии как посетитель (`event_applications`) не смешивается с ответственностью за мероприятие.
- Вместимость мероприятия хранится в `max_participants`; значение `0` означает, что лимит не задан.
- Категории мероприятий нормализованы как форматы событий: `conference`, `webinar`, `round_table`, `workshop`, `other`.
- UI показывает локализованные названия категорий, но фильтры, DTO и cache сравнивают canonical code, а не display string.
- Лента ранжируется по правилу:
  - контент собственного СНО;
  - контент подписок;
  - рекомендации.
- Рекомендации не могут поднимать чужой контент выше собственного СНО пользователя.
- Реализованный 2B feed является read-model над posts/events/activity и использует cursor pagination; скрытые и soft-deleted элементы не должны отображаться в ленте.
- Реализованные 2B стены User/SNO являются mixed read-model над posts/events/activity; внешний клиент должен использовать `/users/{id}/wall` и `/sno/{id}/wall`, а legacy `/posts` endpoints остаются compatibility API.
- Модерация в 2B reactive-only: пользователь может пожаловаться, уполномоченный пользователь может скрыть, восстановить или закрыть кейс без действия.
- Event wall/feed visibility moderation остается правом owner/admin content managers; accepted responsible не получает право модерировать стену СНО.
- Activity history отображается в контекстах пользователя, СНО и мероприятия; audit/conflict события не смешиваются с публичной активностью.
- Premoderation, comments moderation, reactions moderation и media moderation не входят в текущий слой.

## Правила видимости действий

- Если сценарий не завершен, соответствующая кнопка в UI не отображается.
- CTA должны быть согласованы со state machine, а не с локальными nullable-флагами.
- Если действие недоступно из-за глобального ограничения, пользователь видит объяснение, а не активную кнопку.
