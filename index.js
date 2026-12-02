const TAG_PATTERN = /^[A-Za-z0-9._-]{1,32}$/;
const ALLOWED_RANK_TYPES = new Set(["day", "week", "month", "all"]);

let schemaReadyPromise = null;

function jsonResponse(payload, status = 200) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
    },
  });
}

function clampInt(value, min, max, fallback = 0) {
  const num = Number(value);
  if (!Number.isFinite(num)) return fallback;
  const intVal = Math.trunc(num);
  return Math.min(max, Math.max(min, intVal));
}

function isValidHttpUrl(url) {
  if (typeof url !== "string") return false;
  const trimmed = url.trim();
  if (!trimmed) return false;
  try {
    const parsed = new URL(trimmed);
    return parsed.protocol === "https:" || parsed.protocol === "http:";
  } catch {
    return false;
  }
}

async function ensureSchema(db) {
  if (!db) return;
  if (schemaReadyPromise) {
    await schemaReadyPromise;
    return;
  }

  schemaReadyPromise = (async () => {
    await db
      .prepare(
        `CREATE TABLE IF NOT EXISTS users (
          uid TEXT PRIMARY KEY,
          email TEXT NOT NULL,
          display_name TEXT,
          avatar_url TEXT,
          points INTEGER NOT NULL DEFAULT 0,
          read_minutes INTEGER NOT NULL DEFAULT 0,
          books_read INTEGER NOT NULL DEFAULT 0,
          created_at TEXT DEFAULT (datetime('now')),
          updated_at TEXT DEFAULT (datetime('now'))
        )`
      )
      .run();

    await db
      .prepare(
        `CREATE TABLE IF NOT EXISTS stories (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          title TEXT NOT NULL,
          author TEXT,
          cover_url TEXT,
          file_url TEXT NOT NULL,
          total_views INTEGER NOT NULL DEFAULT 0,
          created_at TEXT DEFAULT (datetime('now'))
        )`
      )
      .run();

    await db
      .prepare(
        `CREATE TABLE IF NOT EXISTS story_views (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          story_id INTEGER NOT NULL,
          uid TEXT,
          view_date TEXT NOT NULL,
          created_at TEXT DEFAULT (datetime('now'))
        )`
      )
      .run();

    await db
      .prepare(
        `CREATE TABLE IF NOT EXISTS download_stats (
          tag TEXT PRIMARY KEY,
          count INTEGER NOT NULL DEFAULT 0,
          updated_at TEXT NOT NULL
        )`
      )
      .run();

    // Ensure existing D1 users table has read_minutes and books_read columns
    const { results: columns } = await db.prepare("PRAGMA table_info(users)").all();
    const colNames = new Set((columns || []).map((col) => String(col.name || "").toLowerCase()));

    if (!colNames.has("read_minutes")) {
      await db.prepare("ALTER TABLE users ADD COLUMN read_minutes INTEGER DEFAULT 0").run().catch(() => {});
    }
    if (!colNames.has("books_read")) {
      await db.prepare("ALTER TABLE users ADD COLUMN books_read INTEGER DEFAULT 0").run().catch(() => {});
    }
  })().catch((err) => {
    schemaReadyPromise = null;
    throw err;
  });

  await schemaReadyPromise;
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const path = url.pathname;

    if (path === "/api/health" && request.method === "GET") {
      let dbReady = false;
      if (env.DB) {
        try {
          await ensureSchema(env.DB);
          await env.DB.prepare("SELECT 1").first();
          dbReady = true;
        } catch {
          dbReady = false;
        }
      }
      return jsonResponse({
        ok: true,
        worker: "app-1",
        databaseConfigured: Boolean(env.DB),
        databaseReady: dbReady,
      });
    }

    if (path === "/api/stories/new" && request.method === "GET") {
      if (!env.DB) {
        return jsonResponse({ success: false, error: "D1 database binding DB is not configured" }, 503);
      }
      try {
        await ensureSchema(env.DB);
        const limit = clampInt(url.searchParams.get("limit"), 1, 100, 20);
        const { results } = await env.DB.prepare(
          `SELECT
             id,
             title,
             author,
             cover_url,
             file_url,
             COALESCE(total_views, 0) AS total_views,
             0 AS period_views
           FROM stories
           ORDER BY id DESC
           LIMIT ?1`
        )
          .bind(limit)
          .all();
        return jsonResponse({ success: true, data: results || [] });
      } catch {
        return jsonResponse({ success: false, error: "Failed to load new stories" }, 500);
      }
    }

    if (path === "/api/stories/rank" && request.method === "GET") {
      if (!env.DB) {
        return jsonResponse({ success: false, error: "D1 database binding DB is not configured" }, 503);
      }
      try {
        await ensureSchema(env.DB);
        const rawType = (url.searchParams.get("type") || "week").trim().toLowerCase();
        const type = ALLOWED_RANK_TYPES.has(rawType) ? rawType : "week";
        const limit = clampInt(url.searchParams.get("limit"), 1, 100, 30);

        let results = [];
        if (type === "all") {
          const queryRes = await env.DB.prepare(
            `SELECT
               id,
               title,
               author,
               cover_url,
               file_url,
               COALESCE(total_views, 0) AS total_views,
               COALESCE(total_views, 0) AS period_views
             FROM stories
             ORDER BY total_views DESC, id DESC
             LIMIT ?1`
          )
            .bind(limit)
            .all();
          results = queryRes.results || [];
        } else {
          const offsetModifier =
            type === "day" ? "0 days" : type === "month" ? "-29 days" : "-6 days";
          const queryRes = await env.DB.prepare(
            `SELECT
               s.id,
               s.title,
               s.author,
               s.cover_url,
               s.file_url,
               COALESCE(s.total_views, 0) AS total_views,
               COUNT(sv.id) AS period_views
             FROM stories s
             LEFT JOIN story_views sv
               ON sv.story_id = s.id
               AND sv.view_date >= date('now', ?1)
             GROUP BY s.id
             ORDER BY period_views DESC, s.total_views DESC, s.id DESC
             LIMIT ?2`
          )
            .bind(offsetModifier, limit)
            .all();
          results = queryRes.results || [];
        }

        return jsonResponse({ success: true, data: results });
      } catch {
        return jsonResponse({ success: false, error: "Failed to load story rankings" }, 500);
      }
    }

    if (path === "/api/users/rank" && request.method === "GET") {
      if (!env.DB) {
        return jsonResponse({ success: false, error: "D1 database binding DB is not configured" }, 503);
      }
      try {
        await ensureSchema(env.DB);
        const limit = clampInt(url.searchParams.get("limit"), 1, 100, 50);
        const { results } = await env.DB.prepare(
          `SELECT
             uid,
             display_name,
             avatar_url,
             COALESCE(points, 0) AS points,
             COALESCE(read_minutes, 0) AS read_minutes,
             COALESCE(books_read, 0) AS books_read
           FROM users
           ORDER BY points DESC, read_minutes DESC, books_read DESC, updated_at DESC
           LIMIT ?1`
        )
          .bind(limit)
          .all();

        return jsonResponse({ success: true, data: results || [] });
      } catch {
        return jsonResponse({ success: false, error: "Failed to load user rankings" }, 500);
      }
    }

    if (path === "/api/stats/summary" && request.method === "GET") {
      if (!env.DB) {
        return jsonResponse({ success: false, error: "D1 database binding DB is not configured" }, 503);
      }
      try {
        await ensureSchema(env.DB);
        const storyStats = await env.DB.prepare(
          `SELECT
             COUNT(*) AS total_stories,
             COALESCE(SUM(total_views), 0) AS total_views
           FROM stories`
        ).first();
        const userStats = await env.DB.prepare(
          `SELECT
             COUNT(*) AS total_readers,
             COALESCE(SUM(read_minutes), 0) AS total_read_minutes,
             COALESCE(SUM(books_read), 0) AS total_books_read
           FROM users`
        ).first();
        const dlStats = await env.DB.prepare(
          `SELECT COALESCE(SUM(count), 0) AS total_downloads FROM download_stats`
        ).first();

        return jsonResponse({
          success: true,
          data: {
            total_stories: Number(storyStats?.total_stories) || 0,
            total_views: Number(storyStats?.total_views) || 0,
            total_readers: Number(userStats?.total_readers) || 0,
            total_read_minutes: Number(userStats?.total_read_minutes) || 0,
            total_books_read: Number(userStats?.total_books_read) || 0,
            total_downloads: Number(dlStats?.total_downloads) || 0,
          },
        });
      } catch {
        return jsonResponse({ success: false, error: "Failed to load summary stats" }, 500);
      }
    }

    if (path === "/api/users/me" && request.method === "GET") {
      if (!env.DB) {
        return jsonResponse({ success: false, error: "D1 database binding DB is not configured" }, 503);
      }
      try {
        const uid = (url.searchParams.get("uid") || "").trim().slice(0, 128);
        if (!uid) {
          return jsonResponse({ success: false, error: "uid is required" }, 400);
        }
        await ensureSchema(env.DB);
        const user = await env.DB.prepare(
          `SELECT
             uid,
             display_name,
             avatar_url,
             COALESCE(points, 0) AS points,
             COALESCE(read_minutes, 0) AS read_minutes,
             COALESCE(books_read, 0) AS books_read
           FROM users
           WHERE uid = ?1`
        )
          .bind(uid)
          .first();
        return jsonResponse({ success: true, data: user || null });
      } catch {
        return jsonResponse({ success: false, error: "Failed to load user profile" }, 500);
      }
    }

    if (path === "/api/users/sync" && request.method === "POST") {
      if (!env.DB) {
        return jsonResponse({ success: false, error: "D1 database binding DB is not configured" }, 503);
      }
      try {
        const body = await request.json().catch(() => null);
        const uid = typeof body?.uid === "string" ? body.uid.trim().slice(0, 128) : "";
        const email = typeof body?.email === "string" ? body.email.trim().slice(0, 255) : "";
        const displayName =
          typeof body?.display_name === "string" ? body.display_name.trim().slice(0, 120) : null;
        const rawAvatar = typeof body?.avatar_url === "string" ? body.avatar_url.trim().slice(0, 512) : null;
        const avatarUrl = rawAvatar && isValidHttpUrl(rawAvatar) ? rawAvatar : null;

        if (!uid || !email) {
          return jsonResponse({ success: false, error: "uid and email are required" }, 400);
        }

        await ensureSchema(env.DB);
        await env.DB.prepare(
          `INSERT INTO users (uid, email, display_name, avatar_url, points, read_minutes, books_read, created_at, updated_at)
           VALUES (?1, ?2, ?3, ?4, 0, 0, 0, datetime('now'), datetime('now'))
           ON CONFLICT(uid) DO UPDATE SET
             email = excluded.email,
             display_name = COALESCE(excluded.display_name, users.display_name),
             avatar_url = COALESCE(excluded.avatar_url, users.avatar_url),
             updated_at = datetime('now')`
        )
          .bind(uid, email, displayName, avatarUrl)
          .run();

        const user = await env.DB.prepare(
          `SELECT
             uid,
             email,
             display_name,
             avatar_url,
             COALESCE(points, 0) AS points,
             COALESCE(read_minutes, 0) AS read_minutes,
             COALESCE(books_read, 0) AS books_read
           FROM users
           WHERE uid = ?1`
        )
          .bind(uid)
          .first();

        return jsonResponse({ success: true, data: user });
      } catch {
        return jsonResponse({ success: false, error: "Failed to sync user" }, 500);
      }
    }

    if (path === "/api/stories/view" && request.method === "POST") {
      if (!env.DB) {
        return jsonResponse({ success: false, error: "D1 database binding DB is not configured" }, 503);
      }
      try {
        const body = await request.json().catch(() => null);
        const storyId = clampInt(body?.story_id, 1, 1_000_000_000, 0);
        const uid =
          typeof body?.uid === "string" && body.uid.trim().length > 0
            ? body.uid.trim().slice(0, 128)
            : null;

        if (storyId <= 0) {
          return jsonResponse({ success: false, error: "Invalid story_id" }, 400);
        }

        await ensureSchema(env.DB);
        const today = new Date().toISOString().slice(0, 10);

        await env.DB.prepare(
          `INSERT INTO story_views (story_id, uid, view_date, created_at)
           VALUES (?1, ?2, ?3, datetime('now'))`
        )
          .bind(storyId, uid, today)
          .run();

        await env.DB.prepare(
          `UPDATE stories
           SET total_views = COALESCE(total_views, 0) + 1
           WHERE id = ?1`
        )
          .bind(storyId)
          .run();

        if (uid) {
          await env.DB.prepare(
            `UPDATE users
             SET points = COALESCE(points, 0) + 1,
                 updated_at = datetime('now')
             WHERE uid = ?1`
          )
            .bind(uid)
            .run();
        }

        return jsonResponse({ success: true });
      } catch {
        return jsonResponse({ success: false, error: "Failed to record story view" }, 500);
      }
    }

    if (path === "/api/users/reading-stats" && request.method === "POST") {
      if (!env.DB) {
        return jsonResponse({ success: false, error: "D1 database binding DB is not configured" }, 503);
      }
      try {
        const body = await request.json().catch(() => null);
        const uid = typeof body?.uid === "string" ? body.uid.trim().slice(0, 128) : "";
        const readMinutesDelta = clampInt(body?.read_minutes_delta, 0, 1440, 0);
        const booksReadDelta = clampInt(body?.books_read_delta, 0, 5, 0);

        if (!uid) {
          return jsonResponse({ success: false, error: "uid is required" }, 400);
        }
        if (readMinutesDelta === 0 && booksReadDelta === 0) {
          return jsonResponse({ success: true, unchanged: true });
        }

        await ensureSchema(env.DB);
        await env.DB.prepare(
          `UPDATE users
           SET read_minutes = COALESCE(read_minutes, 0) + ?1,
               books_read = COALESCE(books_read, 0) + ?2,
               updated_at = datetime('now')
           WHERE uid = ?3`
        )
          .bind(readMinutesDelta, booksReadDelta, uid)
          .run();

        const updated = await env.DB.prepare(
          `SELECT
             uid,
             COALESCE(points, 0) AS points,
             COALESCE(read_minutes, 0) AS read_minutes,
             COALESCE(books_read, 0) AS books_read
           FROM users
           WHERE uid = ?1`
        )
          .bind(uid)
          .first();

        return jsonResponse({ success: true, data: updated || null });
      } catch {
        return jsonResponse({ success: false, error: "Failed to update reading stats" }, 500);
      }
    }

    if (path === "/api/downloads") {
      if (!env.DB) {
        return jsonResponse({ error: "D1 database binding DB is not configured" }, 503);
      }

      if (request.method === "GET") {
        try {
          await ensureSchema(env.DB);
          const { results } = await env.DB.prepare(
            "SELECT tag, count, updated_at FROM download_stats ORDER BY updated_at DESC LIMIT 10"
          ).all();
          const totalDownloads = (results || []).reduce(
            (sum, row) => sum + (Number(row.count) || 0),
            0
          );
          return jsonResponse({
            totalDownloads,
            releases: results || [],
          });
        } catch {
          return jsonResponse({ error: "Failed to query download stats" }, 500);
        }
      }

      if (request.method === "POST") {
        try {
          const body = await request.json().catch(() => ({}));
          const rawTag = typeof body?.tag === "string" ? body.tag.trim() : "latest";
          if (!TAG_PATTERN.test(rawTag)) {
            return jsonResponse({ error: "Invalid release tag" }, 400);
          }

          await ensureSchema(env.DB);
          const now = new Date().toISOString();
          await env.DB.prepare(
            `INSERT INTO download_stats (tag, count, updated_at)
             VALUES (?1, 1, ?2)
             ON CONFLICT(tag) DO UPDATE SET
               count = download_stats.count + 1,
               updated_at = excluded.updated_at`
          )
            .bind(rawTag, now)
            .run();

          const updated = await env.DB.prepare(
            "SELECT tag, count, updated_at FROM download_stats WHERE tag = ?1"
          )
            .bind(rawTag)
            .first();

          return jsonResponse({ ok: true, release: updated });
        } catch {
          return jsonResponse({ error: "Failed to record download" }, 500);
        }
      }

      return jsonResponse({ error: "Method not allowed" }, 405);
    }

    if (env.ASSETS) {
      const assetResponse = await env.ASSETS.fetch(request);
      if (assetResponse.status !== 404 || request.method !== "GET" || path.startsWith("/api/")) {
        return assetResponse;
      }
      return env.ASSETS.fetch(new Request(new URL("/", request.url), request));
    }

    return new Response("Thư Viện Portal is running.", {
      status: 200,
      headers: { "Content-Type": "text/plain; charset=utf-8" },
    });
  },
};
