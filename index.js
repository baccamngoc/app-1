const TAG_PATTERN = /^[A-Za-z0-9._-]{1,32}$/;

function jsonResponse(payload, status = 200) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
    },
  });
}

async function ensureSchema(db) {
  await db
    .prepare(
      "CREATE TABLE IF NOT EXISTS download_stats (tag TEXT PRIMARY KEY, count INTEGER NOT NULL DEFAULT 0, updated_at TEXT NOT NULL)"
    )
    .run();
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (url.pathname === "/api/health" && request.method === "GET") {
      let dbReady = false;
      if (env.DB) {
        try {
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

    if (url.pathname === "/api/downloads") {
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
      if (assetResponse.status !== 404 || request.method !== "GET" || url.pathname.startsWith("/api/")) {
        return assetResponse;
      }
      return env.ASSETS.fetch(new Request(new URL("/", request.url), request));
    }

    return new Response("Thư Viện APK Portal is running.", {
      status: 200,
      headers: { "Content-Type": "text/plain; charset=utf-8" },
    });
  },
};
