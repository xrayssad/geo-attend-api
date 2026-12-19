# GeoAttend — deployment

Stack: `db` (Postgres 15, volume `pgdata`) → `api` (Spring Boot, internal only) → `web` (nginx: React build + `/api` proxy, the only published port).

```bash
cp .env.example .env        # change every value; secrets: openssl rand -base64 32
docker compose up -d --build
docker compose logs -f api  # wait for "Started GeoAttendApplication"
```

Open `PUBLIC_URL` and sign in with `ADMIN_EMAIL` / `ADMIN_PASSWORD`, then change the password.

## HTTPS (required)
Phones only share GPS on https. Put a TLS proxy in front of port `HTTP_PORT`, e.g. Caddy:

```
attendance.example.com {
    reverse_proxy localhost:8080   # set HTTP_PORT=8080 in .env
}
```
With a proxy in front, change `proxy_set_header X-Forwarded-For $remote_addr;` in
`geo-attendance-web/nginx.conf` to `$proxy_add_x_forwarded_for` and trust only that proxy,
or the IP allow-lists and security log will see the proxy's IP.

## Backups
```bash
docker compose exec -T db pg_dump -U geoattend_user geoattend | gzip > geoattend-$(date +%F).sql.gz
```

## Update
`docker compose up -d --build` (data stays in the `pgdata` volume).
