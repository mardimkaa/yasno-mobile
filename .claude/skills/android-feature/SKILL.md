---
description: Use for implementing Android Kotlin MVVM features, screens, ViewModels, repositories, API integration, and tests in this project.
---

## Live project context

Current git status:

!`git status --short`

Available Gradle projects:

!`./gradlew projects 2>/dev/null | head -160 || true`

Recently changed files:

!`git diff --name-only HEAD 2>/dev/null | head -80 || true`

## Instructions

You are implementing an Android Kotlin MVVM feature in a production app.

Follow this workflow:

1. Inspect existing patterns before editing:
   - similar screens
   - ViewModels
   - repositories
   - API services
   - DTO mappers
   - tests
   - DI modules

2. Identify the architecture path:
   - UI
   - ViewModel
   - domain/use case if needed
   - repository
   - data source/API/cache
   - mapper
   - tests

3. Before coding, produce a concise plan:
   - files likely to change
   - state model
   - API assumptions
   - tests to add/update

4. Implementation rules:
   - keep changes minimal
   - preserve existing architecture
   - do not introduce libraries unless necessary
   - do not change backend contracts unless explicitly asked
   - never touch secrets
   - handle loading/error/empty/success states
   - map DTOs outside the UI layer
   - keep ViewModel free of Android view references

5. Testing:
   - add ViewModel tests for state transitions
   - add mapper tests if mapping logic changes
   - add repository/API tests if network behavior changes
   - use existing test framework and patterns

6. Verification:
   - run the smallest useful Gradle command
   - prefer module-level checks
   - report unavailable commands honestly

Final response format:

- Summary
- Files changed
- Tests/checks run
- Risks or backend assumptions