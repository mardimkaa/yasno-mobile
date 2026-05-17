# SNO Join/Error and Events Count Diagnosis - Manual Verification Checklist

## Environment Setup

- [ ] Local backend is running with a disposable test database
- [ ] Database migrations have been executed
- [ ] Test users have been created and can login
- [ ] Android app is built in debug mode
- [ ] Backend is accessible from the Android device/emulator

## API Endpoint Verification (Using curl or Postman)

### Authentication Tests
- [ ] No token: `POST /api/v1/sno/{id}/membership` returns **401**
- [ ] Invalid token: `POST /api/v1/sno/{id}/membership` returns **401** with "Требуется повторная авторизация"

### Success Scenarios
- [ ] Valid token, user not in SNO: `POST /api/v1/sno/{id}/membership` returns **201**
  - [ ] Response body contains membership details
  - [ ] `GET /api/v1/users/me/memberships` shows PENDING status for user
  - [ ] SNO detail shows updated membership state

- [ ] User already approved/member/owner: `POST /api/v1/sno/{id}/membership` returns **409**
  - [ ] Response includes error message: "Заявка уже создана или вы уже состоите в СНО"

### Error Scenarios
- [ ] Nonexistent SNO id: `POST /api/v1/sno/{id}/membership` returns **404**
  - [ ] Response includes error message: "СНО не найдено"

- [ ] Same user tries to join again: `POST /api/v1/sno/{id}/membership` returns **409**
  - [ ] Response includes readable conflict message

## Android UI Verification

### Pre-Join State
- [ ] User is logged in
- [ ] SNO detail screen displays SNO information correctly
- [ ] "Вступить" button is visible and enabled for non-members
- [ ] Events count is displayed from backend response

### Join Action Flow
- [ ] **Click "Вступить" button**
  - [ ] Button becomes disabled (loading state)
  - [ ] No error message is visible
  - [ ] Spinner/loading indicator appears

- [ ] **Success Case (201)**
  - [ ] Loading indicator disappears
  - [ ] Message "Заявка отправлена на рассмотрение" is shown
  - [ ] Membership state changes to PENDING
  - [ ] "Отозвать заявку" button is now visible
  - [ ] SNO detail is refreshed from backend (log shows "SNO detail refreshed after join: snoId=... success=true")

- [ ] **Conflict Error (409)**
  - [ ] Loading indicator disappears
  - [ ] Error message shows: "Заявка уже создана или вы уже состоите в СНО"
  - [ ] Membership state remains unchanged
  - [ ] Button state allows retry

- [ ] **Not Found Error (404)**
  - [ ] Loading indicator disappears
  - [ ] Error message shows: "СНО не найдено"
  - [ ] UI gracefully handles missing SNO

### Leave/Withdraw Action
- [ ] User in PENDING state: clicking "Отозвать заявку" shows confirmation
  - [ ] **Confirm:**
    - [ ] `DELETE /api/v1/sno/{id}/membership` returns **200/204**
    - [ ] Message shows: "Заявка отозвана"
    - [ ] State returns to NONE

- [ ] User in MEMBER state: clicking "Выйти из сообщества" shows confirmation
  - [ ] **Confirm:**
    - [ ] `DELETE /api/v1/sno/{id}/membership` returns **200/204**
    - [ ] Message shows: "Вы вышли из сообщества"
    - [ ] State returns to NONE

## Cache and Fallback Verification

### Fresh Data Path (Network Available)
- [ ] Open SNO detail: SNO data comes from API
  - [ ] Log entry: "SNO detail source=api snoId=... eventsCount=..."

- [ ] Perform join action
  - [ ] After successful join, SNO detail is refreshed
  - [ ] Log entry: "SNO detail refreshed after join: snoId=... success=true"

### Fallback Path (Network Unavailable)
- [ ] Temporarily disable network/use flight mode
- [ ] Open SNO detail that was previously viewed
  - [ ] SNO data loads from Room cache
  - [ ] Log entry: "SNO detail source=room-fallback snoId=... eventsCount=..."

- [ ] Perform join action with no network
  - [ ] Error message shows: "Не удалось связаться с сервером"
  - [ ] Membership state does not change

- [ ] Re-enable network and retry
  - [ ] Join action succeeds
  - [ ] SNO detail refreshes from API

## Events Count Verification

### List View
- [ ] SNO list shows events count from backend response
- [ ] Count is accurate (only APPROVED, VISIBLE events)
- [ ] Count persists in Room cache
- [ ] Count updates after SNO detail refresh

### Detail View
- [ ] SNO detail header shows events count
- [ ] Upcoming events section displays actual events
- [ ] Number of visible events matches events count
- [ ] After backend DB cleanup, count updates on next load

## Logging Verification

### Debug Logs
Enable Timber debug logs and verify:

- [ ] SNO API call logs include:
  - [ ] Endpoint path (e.g., "POST /api/v1/sno/{id}/membership")
  - [ ] SNO id
  - [ ] Current user id
  - [ ] HTTP status and message

- [ ] SNO detail source logs include:
  - [ ] Source (api or room-fallback)
  - [ ] SNO id
  - [ ] User id
  - [ ] Events count
  - [ ] Error details (if applicable)

- [ ] No sensitive data in logs:
  - [ ] ❌ No access tokens logged
  - [ ] ❌ No full network payloads logged
  - [ ] ❌ No passwords or personal data logged

## Error Message Mapping Verification

Verify Russian error messages are displayed correctly:

- [ ] 400: "Некорректный запрос" (or backend message)
- [ ] 401: "Требуется повторная авторизация"
- [ ] 403: "Недостаточно прав"
- [ ] 404: "СНО не найдено"
- [ ] 409: "Заявка уже создана или вы уже состоите в СНО" (or other 409 mappings)
- [ ] 500: "Внутренняя ошибка сервера"
- [ ] Network error: "Не удалось связаться с сервером"

## Test Scenarios Summary

| Scenario | Expected Result | Status |
|----------|-----------------|--------|
| Join with no token | 401 error message | ⬜ |
| Join successfully | Message "Заявка отправлена", PENDING state | ⬜ |
| Join again (conflict) | 409 conflict error message | ⬜ |
| Join non-existent SNO | 404 error message | ⬜ |
| Withdraw pending request | Message "Заявка отозвана", NONE state | ⬜ |
| Leave approved member | Message "Вы вышли", NONE state | ⬜ |
| SNO detail refreshes after join | Fresh data from API | ⬜ |
| Cache fallback on offline | Shows cached data, logs "room-fallback" | ⬜ |
| Events count updates | New count appears after refresh | ⬜ |

## Database Verification (Optional)

If direct database access is available:

```sql
-- Check SNO events count
SELECT sno_id, COUNT(*) as event_count 
FROM events 
WHERE sno_id = '{snoId}'
  AND approval_status = 'APPROVED'
  AND visibility = 'VISIBLE'
  AND deleted = false
GROUP BY sno_id;

-- Check user memberships
SELECT * FROM sno_memberships 
WHERE sno_id = '{snoId}' AND user_id = '{userId}';

-- Check current database name
SELECT DATABASE();
```

## Notes

- Tests should be performed on local/test database only, not VPS
- Keep test database disposable for clean state between test runs
- Document any failures with timestamps and exact error messages
- Verify both success and error paths
- Test with different user roles (MEMBER, ADMIN, OWNER, non-member)
