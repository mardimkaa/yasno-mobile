# Yasno SNO Join/Error And Events Count Diagnosis - Implementation Summary

## Overview

This implementation addresses the diagnostic plan for SNO (Student-led organization) join action, error handling, and events count visibility issues. The changes ensure:

1. **API-First Cache Policy**: SNO detail always attempts API first, falling back to Room cache only on network failure
2. **Fresh Data After Actions**: Join/leave/subscribe/unsubscribe actions refresh SNO detail with current backend state
3. **Better Error Messages**: Russian error messages map specific backend errors to user-friendly text
4. **Comprehensive Logging**: Debug logs track API calls, data sources, and user actions without exposing sensitive data
5. **Thorough Testing**: Unit tests verify all critical paths and error scenarios

## Files Changed

### 1. Error Message Enhancement
**File**: `app/src/main/java/ru/yasno/app/core/common/RepositoryErrors.kt`

**Changes**:
- Added more specific Russian error message mappings:
  - `"User already has another active SNO relation"` → `"Вы уже состоите в другом сообществе"`
  - `"Membership already exists"` → `"Вы уже состоите в этом сообществе"`
  - `"Requested membership status not found"` → `"Запрос на вступление не найден"`

**Rationale**: Provides clearer, more specific error messages for common membership conflict scenarios

### 2. Enhanced Logging in UseCase
**File**: `app/src/main/java/ru/yasno\app/domain/sno/SnoDetailUseCases.kt`

**Changes**:
- Added `import timber.log.Timber`
- Enhanced `JoinSnoUseCase.invoke()`:
  - Added logging after `getSno()` refresh with success/failure status
  - Added logging on join failure with error message
  - Format: `"SNO detail refreshed after join: snoId=... success=..."`

**Rationale**: Provides visibility into SNO data source (API vs cache) after join actions

### 3. New Unit Tests

#### A. SnoRepositoryImpl Tests
**File**: `app/src/test/java/ru/yasno/app/data/sno/SnoRepositoryImplTest.kt`

**Tests**:
- `getSno_callsApiFirst()`: Verifies API is called before cache
- `getSno_fallsbackToCacheOnNetworkError()`: Verifies fallback to Room on IOException
- `getSno_returnsErrorWhenApiFailsAndNoCacheAvailable()`: Verifies error handling
- `getSno_updatesCache()`: Verifies Room cache is updated after API call

**Coverage**: Validates the API-first cache policy

#### B. JoinSnoUseCase Tests
**File**: `app/src/test/java/ru/yasno/app/domain/sno/JoinSnoUseCaseTest.kt`

**Tests**:
- `invoke_callsJoinSnoAndRefreshesDetail()`: Verifies join and refresh flow
- `invoke_returnsSuccessWithUpdatedSnoAfterJoin()`: Verifies updated SNO data
- `invoke_fallsbackToOriginalSnoWhenRefreshFails()`: Verifies fallback behavior
- `invoke_returnsFailureWithErrorMessageOnJoinFailure()`: Verifies error handling
- `invoke_returnsDefaultErrorMessageWhenExceptionHasNoMessage()`: Verifies default messages

**Coverage**: Validates join action flow, refresh behavior, and error handling

#### C. SnoDetailViewModel Tests (Extended)
**File**: `app/src/test/java/ru/yasno/app/ui/screen/sno/SnoDetailViewModelTest.kt`

**New Tests**:
- `joinAction_showsErrorMessageOnConflict()`: Tests 409 conflict scenario
- `joinAction_clears_actionMessage_before_starting()`: Tests message clearing

**New Fake Repository**: `FakeSnoDetailSnoRepositoryWithJoinError`
- Supports join operation failures with custom error messages
- Enables testing error scenarios in ViewModel

**Coverage**: Validates ViewModel error handling and message management

## Architecture Decisions

### Cache Policy
```
getSno(snoId) {
  try {
    return api.getSno(snoId)  // API first
  } catch (IOException) {
    return cachedValue  // Fallback on network error only
  }
}
```

**Rationale**: 
- Ensures UI shows latest data when network is available
- Gracefully degrades to cached data on network failure
- Prevents stale data display when backend is reachable

### Post-Action Refresh
```
joinSno(snoId) {
  repository.joinSno(snoId)
  return repository.getSno(snoId)  // Refresh with new state
}
```

**Rationale**:
- Ensures UI reflects immediate state change
- Handles backend-side state updates (e.g., automatic approval)
- Syncs membership state with backend relations

### Error Message Mapping
- Maps HTTP status codes to Russian messages
- Extracts backend error messages when available
- Provides fallback messages for unknown errors
- Never logs sensitive data (tokens, passwords)

## Testing Strategy

### Unit Test Coverage
1. **Repository Tests**: Cache policy, API calls, fallback behavior
2. **UseCase Tests**: Action flow, data refresh, error handling
3. **ViewModel Tests**: UI state, error messages, action sequences

### Manual Testing
- API endpoint behavior verification
- End-to-end flow validation
- Cache fallback scenarios
- Error message display
- Log content verification

See `MANUAL_VERIFICATION_CHECKLIST.md` for detailed test scenarios.

## Logging Details

### When Enabled (Debug Mode)
```
SNO API call endpoint=POST /api/v1/sno/{id}/membership snoId={snoId} userId={userId}
SNO detail source=api snoId={snoId} userId={userId} eventsCount={count}
SNO detail refreshed after join: snoId={snoId} success=true
```

### What's NOT Logged (Security)
- ❌ Access tokens
- ❌ Refresh tokens
- ❌ Passwords
- ❌ Full network payloads
- ❌ Personal data beyond user ID

## Verification Checklist

Before considering this implementation complete:

- [ ] Unit tests compile and pass
- [ ] API-first behavior verified with network available
- [ ] Cache fallback verified with network unavailable
- [ ] Error messages display correctly in Russian
- [ ] Join action shows fresh data after success
- [ ] Join conflict (409) shows correct error message
- [ ] Leave/withdraw actions work correctly
- [ ] Debug logs contain expected information
- [ ] No sensitive data in logs
- [ ] Manual test scenarios pass (see MANUAL_VERIFICATION_CHECKLIST.md)

## Code Quality Notes

- All code follows existing project patterns (MVVM, Kotlin idioms, error handling)
- Coroutines use `viewModelScope` and proper dispatchers
- No blocking calls or `GlobalScope` usage
- State management through `StateFlow` and sealed results
- Error messages in Russian for user-facing text
- Comments only where WHY is non-obvious

## Future Enhancements (Out of Scope)

- [ ] Real-time membership state updates via websockets
- [ ] Offline queue for membership actions
- [ ] Analytics for SNO join funnel
- [ ] A/B testing for join button placement/text
- [ ] Notification for membership approval/rejection
