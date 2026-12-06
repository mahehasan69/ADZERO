# ADZERO Cloudflare Accounts

This directory contains the Cloudflare Workers authentication API for ADZERO.

## Resources

- Worker: adzero-auth
- D1 database: adzero-accounts
- Worker entry point: src/index.js
- D1 schema: schema.sql
- Wrangler configuration: wrangler.toml

## API

- GET /health — health check
- GET /v1/config — public sign-in configuration
- POST /v1/auth/register — email/password registration
- POST /v1/auth/login — email/password login
- POST /v1/auth/google — Google ID-token login
- GET /v1/auth/me — validate current bearer session
- POST /v1/auth/logout — revoke current session
- GET and PUT /v1/account/settings — authenticated settings storage API

## Security model

- Passwords are stored as PBKDF2-HMAC-SHA-256 hashes with per-user random salts (310,000 iterations), never plaintext.
- Session tokens are random, stored only as SHA-256 hashes in D1, and expire after 30 days.
- Android stores the session token encrypted with an AES-GCM key held in Android Keystore.
- Authentication attempts are rate-limited per source IP and route.
- Google ID tokens are verified with Google's token-info endpoint and configured OAuth audience.
- Browsing history, DNS candidate hostnames, screenshots, and VPN traffic are not sent to this service.
- Local DNS protection does not depend on signing in or Cloudflare availability.

## Google Sign-In activation

Google Sign-In is disabled until a Google OAuth Web application client ID is configured. Create that client in Google Cloud Console, then set the same client ID as a Worker secret named GOOGLE_CLIENT_ID. The Android app fetches the public client ID from /v1/config for Credential Manager. Never put a Google client secret in the Android app.

## Current limitations

- Email/password registration does not yet send verification or password-reset email. Treat this as early access until verification and recovery are added.
- Google Sign-In is not active until the OAuth client ID is configured.
- Settings endpoints exist, but Android preference synchronization is not yet wired up.
- Account deletion and email change are not implemented.
- Configure production monitoring, abuse controls, and a privacy policy before public release.

## Deploy

The Worker and D1 database were provisioned in the connected Cloudflare account. For local deployment, run: npx wrangler d1 execute adzero-accounts --remote --file=schema.sql; npx wrangler secret put GOOGLE_CLIENT_ID; npx wrangler deploy.
