# Public Internet Access

## Canonical host

- Primary public API host: `https://api.yasno.ru/`
- Primary health endpoint: `https://api.yasno.ru/health`
- Primary reset-password host: `https://api.yasno.ru/reset-password?...`

## Recommended mode: Cloudflare Named Tunnel

This is the default stable mode for local Docker hosting. It avoids LAN IP drift, Wi-Fi changes and router-specific manual reconfiguration.

### Required external prerequisites

1. `api.yasno.ru` must be routed through a Cloudflare-managed zone.
2. A Cloudflare named tunnel must already be created.
3. The tunnel must have a public hostname route:
   - `api.yasno.ru -> http://api:8080`
4. The named tunnel token must be available as:
   - `CLOUDFLARE_TUNNEL_TOKEN` in `backend/.env`, or
   - process environment variable.

Without those steps, the local Docker stack can start, but the public hostname will not become reachable.

### Local runtime configuration

Use `backend/.env.example` as the baseline and set:

```properties
PUBLIC_API_HOST=api.yasno.ru
RESET_PASSWORD_BASE_URL=https://api.yasno.ru
CORS_ALLOWED_HOSTS=api.yasno.ru
CLOUDFLARE_TUNNEL_TOKEN=<cloudflare tunnel token>
ANDROID_ASSETLINKS_RELEASE_PACKAGE=ru.yasno.app
ANDROID_ASSETLINKS_RELEASE_SHA256=<comma-separated release fingerprints>
ANDROID_ASSETLINKS_DEBUG_PACKAGE=ru.yasno.app.debug
ANDROID_ASSETLINKS_DEBUG_SHA256=<comma-separated debug fingerprints>
```

### Start named tunnel stack

```powershell
.\backend\scripts\Start-YasnoNamedTunnel.ps1
```

What the script does:

1. reads `backend/.env` and process environment;
2. starts `postgres` and `api`;
3. starts `named-tunnel` from `docker-compose.named-tunnel.yml`;
4. checks `https://api.yasno.ru/health`;
5. only after a successful public health check syncs Android `local.properties` to `https://api.yasno.ru/`.

The tunnel containers are configured with `--protocol http2` instead of the default QUIC. This is intentional: on the current host network QUIC produced repeated `timeout: no recent network activity` errors, which surfaced on the client side as unstable `502/530` edge failures.

### Switch Android API modes manually

```powershell
.\backend\scripts\Set-YasnoApiBaseUrlMode.ps1 -Mode public
.\backend\scripts\Set-YasnoApiBaseUrlMode.ps1 -Mode emulator
.\backend\scripts\Set-YasnoApiBaseUrlMode.ps1 -Mode usb
.\backend\scripts\Set-YasnoApiBaseUrlMode.ps1 -Mode lan
.\backend\scripts\Set-YasnoApiBaseUrlMode.ps1 -Mode custom -CustomUrl https://example.com/
```

`public` is the default and should be used for day-to-day work on physical devices.

## App Links / assetlinks.json

The backend now serves `/.well-known/assetlinks.json`.

The response is generated from env/config values:

- `ANDROID_ASSETLINKS_RELEASE_PACKAGE`
- `ANDROID_ASSETLINKS_RELEASE_SHA256`
- `ANDROID_ASSETLINKS_DEBUG_PACKAGE`
- `ANDROID_ASSETLINKS_DEBUG_SHA256`

If those fingerprint lists are empty, the endpoint returns an empty array and Android App Links will not verify on `api.yasno.ru`.

## Alternative mode: direct public stack via Caddy

If Cloudflare named tunnel is not available, there is still a direct public deployment option:

```powershell
docker compose -f docker-compose.public.yml up -d --build
```

This mode requires:

1. public DNS `A` record for `api.yasno.ru`;
2. router/NAT forwarding for `80` and `443`;
3. firewall allow rules for `80` and `443`;
4. stable public IP or DDNS.

## Emergency fallback: Quick Tunnel

If named tunnel is not configured yet and public access is needed immediately:

```powershell
.\backend\scripts\Start-YasnoQuickTunnel.ps1
.\backend\scripts\Start-YasnoQuickTunnel.ps1 -SyncAndroid
```

Important limits:

- quick tunnel URL changes after restart;
- it is for temporary debug/testing only;
- it must not be treated as the stable mobile base URL;
- `-SyncAndroid` is convenient for temporary recovery, but it still requires a new app build because `API_BASE_URL` is compiled into the debug app.
- the fallback tunnel also uses `--protocol http2` to reduce edge timeouts on restrictive networks.
