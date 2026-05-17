# SNO State Machine

## Базовые состояния

- `NONE`
- `SUBSCRIBER`
- `PENDING`
- `PENDING_AND_SUBSCRIBER`
- `MEMBER`
- `ADMIN`
- `OWNER`
- `BLOCKED_BY_OTHER_MEMBERSHIP`
- `BLOCKED_BY_OTHER_APPLICATION`

## Mermaid state diagram

```mermaid
stateDiagram-v2
    [*] --> NONE
    NONE --> SUBSCRIBER : subscribe
    SUBSCRIBER --> NONE : unsubscribe
    NONE --> PENDING : apply
    SUBSCRIBER --> PENDING_AND_SUBSCRIBER : apply
    PENDING --> NONE : withdraw / rejected
    PENDING_AND_SUBSCRIBER --> SUBSCRIBER : withdraw / rejected
    PENDING --> MEMBER : approved
    PENDING_AND_SUBSCRIBER --> MEMBER : approved
    MEMBER --> ADMIN : promote
    ADMIN --> MEMBER : demote
    MEMBER --> NONE : leave / excluded
    ADMIN --> NONE : leave / excluded
    OWNER --> ADMIN : transfer ownership
    ADMIN --> OWNER : receives ownership
    NONE --> BLOCKED_BY_OTHER_MEMBERSHIP : has another approved membership
    NONE --> BLOCKED_BY_OTHER_APPLICATION : has another pending application
```

## Матрица CTA

| State | Основное действие | Вторичное действие | Примечание |
|---|---|---|---|
| NONE | Вступить | Подписаться | Базовое внешнее состояние |
| SUBSCRIBER | Вступить | Отписаться | Подписка не дает членства |
| PENDING | Отозвать заявку | Подписаться | Ожидание решения владельца |
| PENDING_AND_SUBSCRIBER | Отозвать заявку | Отписаться | Комбинированное состояние |
| MEMBER | Выйти из СНО | — | Доступ к чату |
| ADMIN | Выйти из СНО | — | Есть административные права |
| OWNER | — | — | Нельзя выйти без передачи прав |
| BLOCKED_BY_OTHER_MEMBERSHIP | — | Подписаться / Отписаться | Вступление временно недоступно |
| BLOCKED_BY_OTHER_APPLICATION | — | Подписаться / Отписаться | Новая заявка временно недоступна |

## Правила вычисления состояния

1. Если есть одобренное членство текущего СНО, приоритет у роли.
2. Если есть pending-заявка текущего СНО, состояние — `PENDING` или `PENDING_AND_SUBSCRIBER`.
3. Если активного членства нет, но есть одобренное членство в другом СНО, состояние блокируется.
4. Если активного членства нет, но есть pending-заявка в другом СНО, состояние блокируется.
5. Если блокировки нет и есть только подписка, состояние — `SUBSCRIBER`.
