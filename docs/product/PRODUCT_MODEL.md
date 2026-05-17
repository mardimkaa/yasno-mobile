# Product Model

## Implementation note

- `SnoSubscription` remains Android-local for the current release slice and is shown in Profile separately from memberships.
- Backend source of truth currently covers `SnoMembership` only.
- Subscription persistence can move to backend only after a dedicated resource, API contract, and migration plan are introduced.
- `University` is implemented for Create SNO as a backend/mobile entity.
- `Publication` and `SnoChat` are target model entities and are not implemented as backend/mobile entities yet.
- Event capacity is implemented as `max_participants`; event category is implemented as fixed format codes; event geodata is still target-only.

## Базовые сущности

- `University` — каталог университетов, доступный всем потокам создания СНО
- `Sno` — студенческое научное общество, привязанное к одному университету
- `User` — глобальная учетная запись
- `SnoSubscription` — легкая контентная связь пользователя с СНО
- `SnoMembership` — тяжелая связь пользователя с СНО через заявку и членство
- `Publication` — контент СНО
- `Event` — мероприятие СНО
- `EventCategory` — фиксированный формат мероприятия: conference, webinar, round_table, workshop, other
- `SnoChat` — внутренний чат состава СНО

## Продуктовые контуры связи пользователя с СНО

- Контентный контур:
  - не подписан
  - подписан
- Членский контур:
  - не связан
  - заявка подана
  - участник
  - администратор
  - владелец

## Диаграмма сущностей

```mermaid
erDiagram
    UNIVERSITY ||--o{ SNO : contains
    USER ||--o{ SNO_SUBSCRIPTION : follows
    USER ||--o{ SNO_MEMBERSHIP : joins
    SNO ||--o{ SNO_SUBSCRIPTION : has
    SNO ||--o{ SNO_MEMBERSHIP : has
    SNO ||--o{ PUBLICATION : publishes
    SNO ||--o{ EVENT : organizes
    SNO ||--|| SNO_CHAT : owns

    UNIVERSITY {
        string id
        string name
        string city
        string status
    }

    SNO {
        string id
        string universityId
        string name
        string description
        string category
        string ownerUserId
    }

    USER {
        string id
        string fullName
        string email
    }

    SNO_SUBSCRIPTION {
        string userId
        string snoId
        string status
    }

    SNO_MEMBERSHIP {
        string userId
        string snoId
        string status
        string role
    }

    PUBLICATION {
        string id
        string snoId
        string authorUserId
        string status
    }

    EVENT {
        string id
        string snoId
        string authorUserId
        string category
        string format
    }

    SNO_CHAT {
        string id
        string snoId
        string accessPolicy
    }
```

## UML class diagram

```mermaid
classDiagram
    class University {
      +id: String
      +name: String
      +city: String
      +status: UniversityStatus
    }

    class Sno {
      +id: String
      +name: String
      +description: String
      +category: String
      +universityId: String
      +ownerUserId: String
    }

    class SnoRelation {
      +userId: String
      +snoId: String
      +membershipStatus: SnoMembershipStatus?
      +role: SnoRole?
      +isSubscribed: Boolean
    }

    class Publication {
      +id: String
      +snoId: String
      +authorUserId: String
      +title: String
      +body: String
    }

    class Event {
      +id: String
      +snoId: String
      +authorUserId: String
      +title: String
      +format: EventFormat
      +category: String
    }

    University "1" --> "many" Sno
    Sno "1" --> "many" Publication
    Sno "1" --> "many" Event
    Sno "1" --> "many" SnoRelation
```

## Границы ответственности

- Университет — справочник, а не роль и не владение.
- Подписка — контент и уведомления, без прав управления.
- Членство — роли, доступы, чат и внутренние сценарии.
- Публикации и мероприятия являются производными сущностями СНО и не существуют вне него.
