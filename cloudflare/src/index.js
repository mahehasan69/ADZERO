const JSON_HEADERS = { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" };
const SESSION_DAYS = 30;
const PBKDF2_ITERATIONS = 100000; // Cloudflare Workers enforces a 100,000-iteration PBKDF2 ceiling.

function json(data, status = 200) {
  return new Response(JSON.stringify(data), { status, headers: JSON_HEADERS });
}
function normalizeEmail(value) {
  return typeof value === "string" ? value.trim().toLowerCase() : "";
}
function validEmail(email) {
  return email.length <= 254 && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email);
}
function b64url(bytes) {
  let binary = "";
  for (const b of new Uint8Array(bytes)) binary += String.fromCharCode(b);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}
function fromB64url(value) {
  const normalized = value.replace(/-/g, "+").replace(/_/g, "/");
  const binary = atob(normalized + "=".repeat((4 - normalized.length % 4) % 4));
  return Uint8Array.from(binary, c => c.charCodeAt(0));
}
async function randomToken() {
  return b64url(crypto.getRandomValues(new Uint8Array(32)));
}
async function sha256(value) {
  return b64url(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value)));
}
async function derivePassword(password, salt) {
  const material = await crypto.subtle.importKey("raw", new TextEncoder().encode(password), "PBKDF2", false, ["deriveBits"]);
  const bits = await crypto.subtle.deriveBits({ name: "PBKDF2", hash: "SHA-256", salt, iterations: PBKDF2_ITERATIONS }, material, 256);
  return b64url(bits);
}
async function createSession(env, user, request) {
  const token = await randomToken();
  const tokenHash = await sha256(token);
  const expires = new Date(Date.now() + SESSION_DAYS * 86400000).toISOString();
  await env.DB.prepare("INSERT INTO sessions (token_hash, user_id, expires_at, created_at) VALUES (?, ?, ?, ?)")
    .bind(tokenHash, user.id, expires, new Date().toISOString()).run();
  return { token, expiresAt: expires, user: publicUser(user) };
}
function publicUser(user) {
  return { id: user.id, email: user.email, displayName: user.display_name || user.email.split("@")[0], provider: user.provider };
}
async function readBody(request) {
  const length = Number(request.headers.get("content-length") || 0);
  if (length > 12000) throw new Error("Request too large");
  return await request.json();
}
async function rateLimit(env, key, limit = 12) {
  const now = Date.now();
  const windowStart = Math.floor(now / 60000) * 60000;
  await env.DB.prepare("INSERT INTO auth_rate_limits (rate_key, window_start, hits) VALUES (?, ?, 1) ON CONFLICT(rate_key, window_start) DO UPDATE SET hits = hits + 1")
    .bind(key, windowStart).run();
  const row = await env.DB.prepare("SELECT hits FROM auth_rate_limits WHERE rate_key = ? AND window_start = ?")
    .bind(key, windowStart).first();
  return (row?.hits || 0) <= limit;
}
async function getUserFromRequest(request, env) {
  const auth = request.headers.get("authorization") || "";
  if (!auth.startsWith("Bearer ")) return null;
  const hash = await sha256(auth.slice(7));
  return await env.DB.prepare("SELECT u.id, u.email, u.display_name, u.provider FROM sessions s JOIN users u ON u.id = s.user_id WHERE s.token_hash = ? AND s.expires_at > ?")
    .bind(hash, new Date().toISOString()).first();
}

async function sendPasswordResetEmail(env, email, token) {
  if (!env.RESEND_API_KEY) throw new Error("Password recovery email provider is not configured");
  const resetUrl = "https://mahehasan69.github.io/ADZERO/reset-password.html?token=" + encodeURIComponent(token);
  const from = env.RESEND_FROM || "ADZERO <no-reply@mail.wonderlin.online>";
  const safeEmail = email.replace(/[&<>"']/g, c => ({ "&":"&amp;", "<":"&lt;", ">":"&gt;", '"':"&quot;", "'":"&#39;" }[c]));
  const html = `<!doctype html><html><body style="margin:0;background:#080d13;color:#edf7f7;font-family:Arial,sans-serif;padding:32px 16px"><div style="max-width:520px;margin:auto;background:#111b26;border:1px solid #263746;border-radius:18px;padding:28px"><div style="text-align:center;margin:0 0 24px"><img src="https://raw.githubusercontent.com/mahehasan69/ADZERO/main/app/src/main/assets/adzero-icon.svg" width="76" height="76" alt="ADZERO app logo" style="display:block;width:76px;height:76px;margin:0 auto 12px;border:0;border-radius:18px"><div style="font-size:22px;font-weight:800;letter-spacing:4px;color:#55e5d2">ADZERO</div></div><h2>Password reset</h2><p>We received a request to reset the password for ${safeEmail}.</p><p><a href="${resetUrl}" style="display:inline-block;background:#55e5d2;color:#071311;text-decoration:none;font-weight:bold;padding:13px 20px;border-radius:10px">Reset password</a></p><p style="color:#91a6b5;font-size:13px">This link expires in 15 minutes and can be used only once. If you did not request this, you can ignore this email.</p><p style="color:#91a6b5;font-size:12px;word-break:break-all">${resetUrl}</p></div></body></html>`;
  const response = await fetch("https://api.resend.com/emails", {
    method: "POST",
    headers: { "authorization": "Bearer " + env.RESEND_API_KEY, "content-type": "application/json" },
    body: JSON.stringify({
      from,
      to: [email],
      subject: "Reset your ADZERO password",
      html,
      text: "Reset your ADZERO password using this link (expires in 15 minutes): " + resetUrl + "\\nIf you did not request this, ignore this email."
    })
  });
  if (!response.ok) {
    console.error("ADZERO recovery email delivery failed", { status: response.status });
    throw new Error("Password recovery email delivery failed");
  }
}

async function route(request, env) {
  const url = new URL(request.url);
  if (request.method === "GET" && url.pathname === "/health") return json({ ok: true, service: "adzero-auth", version: "1.0.0" });
  if (request.method === "GET" && url.pathname === "/v1/config") {
    return json({ googleSignInEnabled: Boolean(env.GOOGLE_CLIENT_ID), googleWebClientId: env.GOOGLE_CLIENT_ID || "" });
  }
  if (request.method === "POST" && url.pathname === "/v1/auth/register") {
    const body = await readBody(request);
    const email = normalizeEmail(body.email);
    const password = typeof body.password === "string" ? body.password : "";
    const displayName = typeof body.displayName === "string" ? body.displayName.trim().slice(0, 80) : "";
    if (!validEmail(email)) return json({ error: "Enter a valid email address." }, 400);
    if (password.length < 10 || password.length > 128) return json({ error: "Password must be 10–128 characters." }, 400);
    if (!await rateLimit(env, "register:" + (request.headers.get("cf-connecting-ip") || "unknown"))) return json({ error: "Too many attempts. Try again in a minute." }, 429);
    const existing = await env.DB.prepare("SELECT id FROM users WHERE email = ?").bind(email).first();
    if (existing) return json({ error: "An account with this email already exists." }, 409);
    const id = crypto.randomUUID();
    const salt = crypto.getRandomValues(new Uint8Array(16));
    const hash = await derivePassword(password, salt);
    const now = new Date().toISOString();
    await env.DB.prepare("INSERT INTO users (id, email, display_name, password_hash, password_salt, provider, created_at) VALUES (?, ?, ?, ?, ?, 'email', ?)")
      .bind(id, email, displayName || email.split("@")[0], hash, b64url(salt), now).run();
    const user = { id, email, display_name: displayName, provider: "email" };
    return json(await createSession(env, user, request), 201);
  }

  if (request.method === "POST" && url.pathname === "/v1/auth/password/forgot") {
    const body = await readBody(request);
    const email = normalizeEmail(body.email);
    if (!validEmail(email)) return json({ error: "Enter a valid email address." }, 400);
    const ip = request.headers.get("cf-connecting-ip") || "unknown";
    if (!await rateLimit(env, "forgot-ip:" + ip, 5)) return json({ error: "Too many requests. Try again later." }, 429);
    if (!await rateLimit(env, "forgot-email:" + await sha256(email), 3)) return json({ error: "Too many requests. Try again later." }, 429);
    if (!env.RESEND_API_KEY) return json({ error: "Password recovery is temporarily unavailable." }, 503);
    const user = await env.DB.prepare("SELECT id, email FROM users WHERE email = ? AND password_hash IS NOT NULL AND password_salt IS NOT NULL").bind(email).first();
    if (user) {
      const token = await randomToken();
      const tokenHash = await sha256(token);
      const now = Date.now();
      const expires = new Date(now + 15 * 60 * 1000).toISOString();
      await env.DB.prepare("DELETE FROM password_reset_tokens WHERE user_id = ?").bind(user.id).run();
      await env.DB.prepare("INSERT INTO password_reset_tokens (token_hash, user_id, expires_at, created_at) VALUES (?, ?, ?, ?)")
        .bind(tokenHash, user.id, expires, new Date(now).toISOString()).run();
      try {
        await sendPasswordResetEmail(env, user.email, token);
      } catch (error) {
        await env.DB.prepare("DELETE FROM password_reset_tokens WHERE token_hash = ?").bind(tokenHash).run();
        return json({ error: "Password recovery email could not be sent right now. Please try again later." }, 503);
      }
    }
    return json({ ok: true, message: "If an account supports password recovery, a reset link will be sent shortly." });
  }
  if (request.method === "POST" && url.pathname === "/v1/auth/password/reset") {
    const body = await readBody(request);
    const token = typeof body.token === "string" ? body.token : "";
    const password = typeof body.password === "string" ? body.password : "";
    if (token.length < 40 || token.length > 100) return json({ error: "This reset link is invalid or expired. Request a new one." }, 400);
    if (password.length < 10 || password.length > 128) return json({ error: "Password must be 10–128 characters." }, 400);
    if (!await rateLimit(env, "reset:" + (request.headers.get("cf-connecting-ip") || "unknown"), 8)) return json({ error: "Too many attempts. Try again later." }, 429);
    const tokenHash = await sha256(token);
    const reset = await env.DB.prepare("SELECT user_id FROM password_reset_tokens WHERE token_hash = ? AND expires_at > ?")
      .bind(tokenHash, new Date().toISOString()).first();
    if (!reset) return json({ error: "This reset link is invalid or expired. Request a new one." }, 400);
    const salt = crypto.getRandomValues(new Uint8Array(16));
    const passwordHash = await derivePassword(password, salt);
    const now = new Date().toISOString();
    const results = await env.DB.batch([
      env.DB.prepare("UPDATE users SET password_hash = ?, password_salt = ?, updated_at = ? WHERE id = ? AND EXISTS (SELECT 1 FROM password_reset_tokens WHERE token_hash = ? AND expires_at > ?)")
        .bind(passwordHash, b64url(salt), now, reset.user_id, tokenHash, now),
      env.DB.prepare("DELETE FROM sessions WHERE user_id = ? AND EXISTS (SELECT 1 FROM users WHERE id = ? AND password_hash = ? AND password_salt = ?)")
        .bind(reset.user_id, reset.user_id, passwordHash, b64url(salt)),
      env.DB.prepare("DELETE FROM password_reset_tokens WHERE token_hash = ? AND EXISTS (SELECT 1 FROM users WHERE id = ? AND password_hash = ? AND password_salt = ?)")
        .bind(tokenHash, reset.user_id, passwordHash, b64url(salt))
    ]);
    if (!results[0]?.meta?.changes) return json({ error: "This reset link is invalid or expired. Request a new one." }, 400);
    return json({ ok: true, message: "Your password has been changed. Sign in again with your new password." });
  }

  if (request.method === "POST" && url.pathname === "/v1/auth/login") {
    const body = await readBody(request);
    const email = normalizeEmail(body.email);
    const password = typeof body.password === "string" ? body.password : "";
    if (!validEmail(email) || !password || password.length > 128) return json({ error: "Email or password is incorrect." }, 401);
    if (!await rateLimit(env, "login:" + (request.headers.get("cf-connecting-ip") || "unknown"))) return json({ error: "Too many attempts. Try again in a minute." }, 429);
    const user = await env.DB.prepare("SELECT id, email, display_name, password_hash, password_salt, provider FROM users WHERE email = ?").bind(email).first();
    if (!user || !user.password_hash || !user.password_salt) return json({ error: "Email or password is incorrect." }, 401);
    const actual = await derivePassword(password, fromB64url(user.password_salt));
    if (actual !== user.password_hash) return json({ error: "Email or password is incorrect." }, 401);
    return json(await createSession(env, user, request));
  }
  if (request.method === "POST" && url.pathname === "/v1/auth/google") {
    if (!env.GOOGLE_CLIENT_ID) return json({ error: "Google Sign-In is not configured yet." }, 503);
    const body = await readBody(request);
    const credential = typeof body.idToken === "string" ? body.idToken : "";
    if (!credential || credential.length > 10000) return json({ error: "Missing Google credential." }, 400);
    if (!await rateLimit(env, "google:" + (request.headers.get("cf-connecting-ip") || "unknown"))) return json({ error: "Too many attempts. Try again in a minute." }, 429);
    const verify = await fetch("https://oauth2.googleapis.com/tokeninfo?id_token=" + encodeURIComponent(credential));
    if (!verify.ok) return json({ error: "Google credential could not be verified." }, 401);
    const claims = await verify.json();
    if (claims.aud !== env.GOOGLE_CLIENT_ID || claims.iss !== "https://accounts.google.com" || claims.email_verified !== "true" || !validEmail(claims.email || "")) {
      return json({ error: "Google credential is invalid for this application." }, 401);
    }
    const email = normalizeEmail(claims.email);
    let user = await env.DB.prepare("SELECT id, email, display_name, provider FROM users WHERE email = ?").bind(email).first();
    if (!user) {
      const id = crypto.randomUUID();
      await env.DB.prepare("INSERT INTO users (id, email, display_name, provider, google_sub, created_at) VALUES (?, ?, ?, 'google', ?, ?)")
        .bind(id, email, String(claims.name || claims.given_name || email.split("@")[0]).slice(0, 80), claims.sub, new Date().toISOString()).run();
      user = { id, email, display_name: claims.name || claims.given_name || "", provider: "google" };
    } else if (!user.google_sub) {
      await env.DB.prepare("UPDATE users SET google_sub = ?, updated_at = ? WHERE id = ?")
        .bind(claims.sub, new Date().toISOString(), user.id).run();
      user.provider = "email+google";
    }
    return json(await createSession(env, user, request));
  }
  if (request.method === "GET" && url.pathname === "/v1/auth/me") {
    const user = await getUserFromRequest(request, env);
    return user ? json({ user: publicUser(user) }) : json({ error: "Session expired. Please sign in again." }, 401);
  }
  if (request.method === "POST" && url.pathname === "/v1/auth/logout") {
    const auth = request.headers.get("authorization") || "";
    if (auth.startsWith("Bearer ")) {
      await env.DB.prepare("DELETE FROM sessions WHERE token_hash = ?").bind(await sha256(auth.slice(7))).run();
    }
    return json({ ok: true });
  }
  if (request.method === "GET" && url.pathname === "/v1/account/settings") {
    const user = await getUserFromRequest(request, env);
    if (!user) return json({ error: "Authentication required." }, 401);
    const row = await env.DB.prepare("SELECT settings_json, updated_at FROM user_settings WHERE user_id = ?").bind(user.id).first();
    return json({ settings: row?.settings_json ? JSON.parse(row.settings_json) : {}, updatedAt: row?.updated_at || null });
  }
  if (request.method === "PUT" && url.pathname === "/v1/account/settings") {
    const user = await getUserFromRequest(request, env);
    if (!user) return json({ error: "Authentication required." }, 401);
    const body = await readBody(request);
    const settings = body.settings;
    if (!settings || typeof settings !== "object" || Array.isArray(settings) || JSON.stringify(settings).length > 16000) return json({ error: "Invalid settings payload." }, 400);
    const now = new Date().toISOString();
    await env.DB.prepare("INSERT INTO user_settings (user_id, settings_json, updated_at) VALUES (?, ?, ?) ON CONFLICT(user_id) DO UPDATE SET settings_json = excluded.settings_json, updated_at = excluded.updated_at")
      .bind(user.id, JSON.stringify(settings), now).run();
    return json({ ok: true, updatedAt: now });
  }
  return json({ error: "Not found." }, 404);
}
export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: { "access-control-allow-origin": "*", "access-control-allow-methods": "GET,POST,PUT,OPTIONS", "access-control-allow-headers": "authorization,content-type", "access-control-max-age": "86400" } });
    try {
      const response = await route(request, env);
      const headers = new Headers(response.headers);
      headers.set("access-control-allow-origin", "*");
      headers.set("vary", "Origin");
      return new Response(response.body, { status: response.status, headers });
    } catch (error) {
      // Keep CORS headers on failures so browser clients can read the real HTTP status.
      console.error("ADZERO auth request failed", {
        path: new URL(request.url).pathname,
        name: error?.name || "Error",
        message: error?.message || "Unknown error"
      });
      return new Response(JSON.stringify({ error: "The request could not be completed." }), {
        status: 500,
        headers: {
          ...JSON_HEADERS,
          "access-control-allow-origin": "*",
          "vary": "Origin"
        }
      });
    }
  }
};
