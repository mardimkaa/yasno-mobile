# PII & Security Matrix — ЯСНО Data Model

> Source: Дипл.docx §2.2.1–§2.2.6, §3.2–§3.4, obilka.MOV

## PII Fields Inventory

| Table | Column | PII Type | Encryption | Retention | Notes |
|-------|--------|----------|------------|-----------|-------|
| `users` | `email` | Contact | AES-256-GCM + TDE | Account lifetime | GDPR Art.6(1)(b) |
| `users` | `first_name` | Identity | TDE | Account lifetime | |
| `users` | `last_name` | Identity | TDE | Account lifetime | |
| `users` | `middle_name` | Identity | TDE | Account lifetime | |
| `users` | `gender` | Sensitive | TDE | Account lifetime | GDPR Art.9 special category |
| `users` | `date_of_birth` | Identity | AES-256-GCM + TDE | Account lifetime | Age verification; encrypt app-level |
| `users` | `scientific_supervisor` | Identity | TDE | Account lifetime | Third-party name |
| `users` | `fcm_token` | Device | TDE | Rotate per session | Never log; invalidate on logout |
| `user_social_links` | `url` | Contact | TDE | Account lifetime | May contain personal profile URLs |
| `event_applications` | `contact_info` | Contact | AES-256-GCM | Event +1 year | Phone/email for event organizer |
| `audit_log` | `ip_address` | Network | TDE | 90 days (then anonymize) | GDPR recital 49 |

## Encryption Strategy

```
┌─────────────────────────────────────────────────┐
│  Application Layer (Ktor Backend)                │
│  ─────────────────────────────────────────────  │
│  AES-256-GCM envelope encryption for:           │
│    • email (before indexing: store HMAC for      │
│      lookup, encrypted value for display)        │
│    • date_of_birth                               │
│    • contact_info in applications                │
│  Key management: GCP KMS / AWS KMS              │
├─────────────────────────────────────────────────┤
│  Database Layer (PostgreSQL)                     │
│  ─────────────────────────────────────────────  │
│  TDE (Transparent Data Encryption) for all      │
│  data at rest. pgcrypto for column-level where   │
│  application-level encryption is not feasible.   │
├─────────────────────────────────────────────────┤
│  Transport Layer                                 │
│  ─────────────────────────────────────────────  │
│  TLS 1.3 mandatory for all connections.          │
│  Certificate pinning on Android client.          │
└─────────────────────────────────────────────────┘
```

## Diploma Security Issues (Deprecated Patterns)

| # | Issue | Diploma Reference | Severity | Remediation |
|---|-------|-------------------|----------|-------------|
| 1 | **Password in Firestore** — `userMap` in §3.3 stores email but no password. However, edit profile screen (obilka.MOV frame_028) shows password field as editable text | §3.3, obilka.MOV | CRITICAL | Remove password field from profile edit. Use Firebase Auth `updatePassword()` with re-authentication flow |
| 2 | **No Firestore Security Rules shown** — diploma mentions rules but never shows them | §3.2 | HIGH | Define granular rules: `match /users/{uid} { allow write: if request.auth.uid == uid; }` |
| 3 | **Client-side role check only** — admin panel accessible if `checkAdminRole` Cloud Function is bypassed | §3.4 | HIGH | Enforce role checks in Firestore Rules AND backend middleware, not just Cloud Function |
| 4 | **HashMap for data** — untyped, no validation | §3.2, §3.3 | MEDIUM | Use `@Keep data class` with Firestore `toObject<T>()` |
| 5 | **Log.d with sensitive data** — `Log.d("AuthDebug", ...)` may leak auth state | §3.3, §3.4 | MEDIUM | Use Timber; strip logs in release build via R8/ProGuard |
| 6 | **No rate limiting** — registration/login endpoints have no throttling | All auth code | MEDIUM | Add Firebase App Check + server-side rate limits |
| 7 | **organizerName denormalized** — stale if user renames | §2.2.5 | LOW | Remove; use JOIN |
| 8 | **userName in applications denormalized** — same staleness risk | §3.3 | LOW | Remove; use JOIN |

## Firestore → PostgreSQL Migration Map

| Firestore Collection | Firestore Doc Structure | PostgreSQL Table(s) | Key Changes |
|---------------------|------------------------|-------------------|-------------|
| `users/{uid}` | Flat document with `sno: ""` | `users` + `user_social_links` + `sno_memberships` | Split array fields into junction tables; remove `sno` string → FK via membership |
| `events/{auto}` | Flat with `tags: [...]`, `organizerName` | `events` + `event_tags` | Normalize tags; drop `organizerName`; change date strings to TIMESTAMPTZ |
| `applications/{auto}` | Flat with `userName`, `timestamp` | `event_applications` | Drop `userName`; rename `timestamp` → `created_at` |
| `sno/{auto}` | Flat with `numberOfMembers`, `numberOfEvents` | `sno` + `sno_social_links` | Drop computed counts; normalize social links |
| *(not in diploma)* | — | `notifications` | New table for persistent notification history |
| *(not in diploma)* | — | `audit_log` | New table for compliance |

## Entity Count Summary

| Entity | Tables | Junction Tables | Lookups |
|--------|--------|-----------------|---------|
| Users | 1 (`users`) | 1 (`user_social_links`) | 1 (`roles`) |
| SNO | 1 (`sno`) | 2 (`sno_social_links`, `sno_memberships`) | — |
| Events | 1 (`events`) | 1 (`event_tags`) | 2 (`event_categories`, `tags`) |
| Applications | 1 (`event_applications`) | — | — |
| Notifications | 1 (`notifications`) | — | — |
| Audit | 1 (`audit_log`) | — | — |
| **Total** | **6 core** | **4 junction** | **3 lookup** = **13 tables** |
