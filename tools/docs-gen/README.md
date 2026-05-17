# Document generation tools

This directory contains npm-based scripts for generating supplementary
documentation artifacts (in particular, the Chapter 3 of the thesis).

## Files

- `generate_chapter3.js` — node script that generates the Chapter 3
  document section using the `docx` npm package.
- `package.json` / `package-lock.json` — npm dependency manifest
  (single dependency: `docx`).
- `node_modules/` — installed node dependencies (excluded from git via
  `.gitignore`).

## Status

**LOCAL_TOOLING / DOC_GENERATION.** Not part of the Android `:app` or
backend `:yasno-api` runtime. Not referenced by Gradle, CI, Docker,
Room/Flyway, Hilt DI, Retrofit, Ktor routes, navigation, WorkManager,
WebSocket, OAuth, notification flow or image upload flow.

Removing this directory will not affect production builds, tests or
deployment. It is kept inside the repository only to make Chapter 3
regeneration reproducible.

## Usage

```bash
cd tools/docs-gen
npm install
node generate_chapter3.js
```
