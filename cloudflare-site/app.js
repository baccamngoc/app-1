(() => {
  const DEFAULT_REPO = "baccamngoc/app-1";
  const REPO_PATTERN = /^[A-Za-z0-9._-]+\/[A-Za-z0-9._-]+$/;
  const STORAGE_THEME_KEY = "thu_vien_web_theme";
  const STORAGE_UID_KEY = "thu_vien_active_uid";
  const STORAGE_REM_SEC_KEY = "thu_vien_read_rem_seconds";
  const STORAGE_COMPLETED_KEY = "thu_vien_completed_stories";
  const STORAGE_READER_FONT_KEY = "thu_vien_reader_font_px";
  const STORAGE_READER_SURFACE_KEY = "thu_vien_reader_surface";

  const params = new URLSearchParams(window.location.search);
  const rawRepo = (params.get("repo") || "").trim();
  const repo = REPO_PATTERN.test(rawRepo) ? rawRepo : DEFAULT_REPO;
  const releasesUrl = `https://github.com/${repo}/releases`;
  const latestReleasePage = `https://github.com/${repo}/releases/latest`;
  const repoUrl = `https://github.com/${repo}`;

  // DOM References
  const brandHomeLink = document.getElementById("brand-home-link");
  const navTabs = document.querySelectorAll(".nav-tab");
  const panels = {
    stories: document.getElementById("panel-stories"),
    rank: document.getElementById("panel-rank"),
    apk: document.getElementById("panel-apk"),
  };

  const storiesCountPill = document.getElementById("stories-count-pill");
  const storySearchInput = document.getElementById("story-search-input");
  const storyFormatChips = document.getElementById("story-format-chips");
  const refreshStoriesBtn = document.getElementById("refresh-stories-btn");
  const storiesStatusEl = document.getElementById("stories-status");
  const storiesGridEl = document.getElementById("stories-grid");
  const jumpApkBtn = document.getElementById("jump-apk-btn");
  const jumpRankBtn = document.getElementById("jump-rank-btn");
  const openLocalBookBtn = document.getElementById("open-local-book-btn");
  const localBookInput = document.getElementById("local-book-input");

  const statTotalStories = document.getElementById("stat-total-stories");
  const statTotalViews = document.getElementById("stat-total-views");
  const statTotalMinutes = document.getElementById("stat-total-minutes");
  const statTotalBooks = document.getElementById("stat-total-books");
  const statTotalDownloads = document.getElementById("stat-total-downloads");

  const subtabStoriesBtn = document.getElementById("subtab-stories-btn");
  const subtabReadersBtn = document.getElementById("subtab-readers-btn");
  const rankPeriodChips = document.getElementById("rank-period-chips");
  const refreshRankBtn = document.getElementById("refresh-rank-btn");
  const rankStatusEl = document.getElementById("rank-status");
  const rankStoriesListEl = document.getElementById("rank-stories-list");
  const rankReadersListEl = document.getElementById("rank-readers-list");

  const profileChipBtn = document.getElementById("profile-chip-btn");
  const activeUidLabel = document.getElementById("active-uid-label");
  const profileModal = document.getElementById("profile-modal");
  const profileCloseBtn = document.getElementById("profile-close-btn");
  const profileStatsCard = document.getElementById("profile-stats-card");
  const profileLiveName = document.getElementById("profile-live-name");
  const profileLiveUid = document.getElementById("profile-live-uid");
  const profileLivePoints = document.getElementById("profile-live-points");
  const profileLiveMinutes = document.getElementById("profile-live-minutes");
  const profileLiveBooks = document.getElementById("profile-live-books");
  const profileNameInput = document.getElementById("profile-name-input");
  const profileEmailInput = document.getElementById("profile-email-input");
  const profileUidInput = document.getElementById("profile-uid-input");
  const profileFeedback = document.getElementById("profile-feedback");
  const profileSaveBtn = document.getElementById("profile-save-btn");
  const profileClearBtn = document.getElementById("profile-clear-btn");

  const readerModal = document.getElementById("reader-modal");
  const readerModalSheet = document.getElementById("reader-modal-sheet");
  const readerFormatPill = document.getElementById("reader-format-pill");
  const readerModalTitle = document.getElementById("reader-modal-title");
  const readerModalAuthor = document.getElementById("reader-modal-author");
  const readerTimerPill = document.getElementById("reader-timer-pill");
  const readerCompleteBtn = document.getElementById("reader-complete-btn");
  const readerCloseBtn = document.getElementById("reader-close-btn");
  const readerChapterNav = document.getElementById("reader-chapter-nav");
  const readerPrevChBtn = document.getElementById("reader-prev-ch-btn");
  const readerChapterSelect = document.getElementById("reader-chapter-select");
  const readerNextChBtn = document.getElementById("reader-next-ch-btn");
  const readerFontDec = document.getElementById("reader-font-dec");
  const readerFontInc = document.getElementById("reader-font-inc");
  const readerFontLabel = document.getElementById("reader-font-label");
  const readerProgressFill = document.getElementById("reader-progress-fill");
  const readerBody = document.getElementById("reader-body");
  const readerSyncStatus = document.getElementById("reader-sync-status");
  const readerDownloadFileLink = document.getElementById("reader-download-file-link");

  const versionPill = document.getElementById("version-pill");
  const repoPill = document.getElementById("repo-pill");
  const apkDownloadsPill = document.getElementById("apk-downloads-pill");
  const apkFilenameEl = document.getElementById("apk-filename");
  const apkSizeEl = document.getElementById("apk-size");
  const apkDateEl = document.getElementById("apk-date");
  const statusEl = document.getElementById("release-status");
  const downloadBtn = document.getElementById("download-apk-btn");
  const downloadLabel = document.getElementById("download-btn-label");
  const copyBtn = document.getElementById("copy-link-btn");
  const copyLabel = document.getElementById("copy-btn-label");
  const releasesPageLink = document.getElementById("releases-page-link");
  const footerRepoLink = document.getElementById("footer-repo-link");
  const notesCard = document.getElementById("release-notes-card");
  const notesBody = document.getElementById("release-notes-body");
  const refreshReleaseBtn = document.getElementById("refresh-release-btn");

  const themeToggleBtn = document.getElementById("theme-toggle");
  const moonIcon = document.getElementById("theme-icon-moon");
  const sunIcon = document.getElementById("theme-icon-sun");
  const metaThemeColor = document.getElementById("meta-theme-color");

  let activeTab = "stories";
  let activeFormatFilter = "ALL";
  let activeRankSubtab = "stories";
  let activeRankPeriod = "week";
  let cachedNewStories = [];
  let cachedStoryRank = [];
  let cachedUserRank = [];
  let cachedProfile = null;
  let activeDownloadUrl = "";
  let activeReleaseTag = "latest";

  let activeReaderStory = null;
  let activeBlobUrl = null;
  let readerChapters = [];
  let readerChapterIndex = 0;
  let readerSessionStartMs = 0;
  let readerTimerHandle = null;
  let readerMarkedCompleteThisOpen = false;
  let readerFontPx = Math.min(26, Math.max(14, parseInt(readStorage(STORAGE_READER_FONT_KEY, "18"), 10) || 18));

  // --- Utilities ---
  function readStorage(key, fallback = "") {
    try {
      return localStorage.getItem(key) ?? fallback;
    } catch {
      return fallback;
    }
  }

  function writeStorage(key, value) {
    try {
      if (value === null || value === undefined || value === "") {
        localStorage.removeItem(key);
      } else {
        localStorage.setItem(key, String(value));
      }
    } catch {
      // ignore storage unavailability
    }
  }

  function isSafeHttpUrl(url) {
    if (typeof url !== "string") return false;
    try {
      const parsed = new URL(url.trim());
      return parsed.protocol === "https:" || parsed.protocol === "http:";
    } catch {
      return false;
    }
  }

  function isSafeGithubAssetUrl(url) {
    if (!isSafeHttpUrl(url)) return false;
    try {
      const parsed = new URL(url);
      return (
        parsed.protocol === "https:" &&
        (parsed.hostname === "github.com" || parsed.hostname.endsWith(".githubusercontent.com"))
      );
    } catch {
      return false;
    }
  }

  function detectFormatLabel(fileUrl) {
    if (typeof fileUrl !== "string") return "EBOOK";
    const clean = fileUrl.trim().split("?")[0].split("#")[0];
    const ext = (clean.split(".").pop() || "").toUpperCase();
    const supported = new Set(["EPUB", "MOBI", "AZW3", "PDF", "DOCX", "DOC", "TXT", "MD", "HTML", "HTM", "ZIP", "CBZ", "7Z", "RAR"]);
    return supported.has(ext) ? (ext === "HTM" ? "HTML" : ext) : "EBOOK";
  }

  function formatReadDuration(totalMinutes) {
    const mins = Math.max(0, Number(totalMinutes) || 0);
    if (mins < 60) return `${mins} phút`;
    const hours = Math.floor(mins / 60);
    const rem = mins % 60;
    return rem === 0 ? `${hours} giờ` : `${hours}g ${rem}p`;
  }

  function formatBytes(bytes) {
    if (!Number.isFinite(bytes) || bytes <= 0) return "—";
    if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }

  function formatDate(isoString) {
    if (!isoString) return "—";
    const parsed = new Date(isoString);
    if (Number.isNaN(parsed.getTime())) return "—";
    return parsed.toLocaleDateString("vi-VN", {
      day: "2-digit",
      month: "2-digit",
      year: "numeric",
    });
  }

  function getActiveUid() {
    return readStorage(STORAGE_UID_KEY, "").trim();
  }

  function updateProfileChip() {
    const uid = getActiveUid();
    if (uid) {
      const matched =
        (cachedProfile && cachedProfile.uid === uid ? cachedProfile : null) ||
        cachedUserRank.find((u) => u.uid === uid);
      const ptsSuffix = matched ? ` • ${Number(matched.points) || 0}đ` : "";
      activeUidLabel.textContent = `${matched?.display_name || `UID: ${uid.slice(0, 8)}…`}${ptsSuffix}`;
      profileChipBtn.classList.add("is-linked");
    } else {
      activeUidLabel.textContent = "Chế độ khách";
      profileChipBtn.classList.remove("is-linked");
    }
  }

  function getCompletedStoriesSet() {
    try {
      const raw = readStorage(STORAGE_COMPLETED_KEY, "[]");
      const arr = JSON.parse(raw);
      return new Set(Array.isArray(arr) ? arr.map(String) : []);
    } catch {
      return new Set();
    }
  }

  function markStoryCompletedLocally(storyKey) {
    const set = getCompletedStoriesSet();
    set.add(String(storyKey));
    writeStorage(STORAGE_COMPLETED_KEY, JSON.stringify([...set]));
  }

  // --- Theme & Reader Appearance ---
  function applyTheme(theme) {
    const isDark = theme === "dark";
    document.documentElement.setAttribute("data-theme", isDark ? "dark" : "light");
    moonIcon.classList.toggle("hidden", isDark);
    sunIcon.classList.toggle("hidden", !isDark);
    if (metaThemeColor) {
      metaThemeColor.setAttribute("content", isDark ? "#141210" : "#FBF6EC");
    }
  }

  const savedTheme = readStorage(STORAGE_THEME_KEY, "");
  if (savedTheme === "dark" || savedTheme === "light") {
    applyTheme(savedTheme);
  } else if (window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches) {
    applyTheme("dark");
  }

  themeToggleBtn.addEventListener("click", () => {
    const current = document.documentElement.getAttribute("data-theme") === "dark" ? "dark" : "light";
    const next = current === "dark" ? "light" : "dark";
    applyTheme(next);
    writeStorage(STORAGE_THEME_KEY, next);
  });

  function applyReaderAppearance(surface = null) {
    const chosenSurface =
      surface ||
      readStorage(STORAGE_READER_SURFACE_KEY, "") ||
      (document.documentElement.getAttribute("data-theme") === "dark" ? "night" : "paper");
    readerModalSheet.setAttribute("data-reader-surface", chosenSurface);
    document.querySelectorAll(".surface-dot").forEach((btn) => {
      btn.classList.toggle("is-active", btn.getAttribute("data-surface") === chosenSurface);
    });
    readerBody.style.fontSize = `${readerFontPx}px`;
    readerFontLabel.textContent = `${readerFontPx}px`;
  }

  document.querySelectorAll(".surface-dot").forEach((btn) => {
    btn.addEventListener("click", () => {
      const surface = btn.getAttribute("data-surface") || "paper";
      writeStorage(STORAGE_READER_SURFACE_KEY, surface);
      applyReaderAppearance(surface);
    });
  });

  readerFontDec.addEventListener("click", () => {
    readerFontPx = Math.max(14, readerFontPx - 2);
    writeStorage(STORAGE_READER_FONT_KEY, String(readerFontPx));
    applyReaderAppearance();
  });

  readerFontInc.addEventListener("click", () => {
    readerFontPx = Math.min(26, readerFontPx + 2);
    writeStorage(STORAGE_READER_FONT_KEY, String(readerFontPx));
    applyReaderAppearance();
  });

  // --- SPA Route & Tabs ---
  function tabFromPath(pathname) {
    const p = (pathname || "/").toLowerCase();
    if (p.includes("rank")) return "rank";
    if (p.includes("apk") || p.includes("tai")) return "apk";
    return "stories";
  }

  function pathForTab(tab) {
    if (tab === "rank") return "/dua-rank";
    if (tab === "apk") return "/tai-apk";
    return "/";
  }

  function switchTab(tab, updateUrl = true) {
    activeTab = tab;
    navTabs.forEach((btn) => {
      btn.classList.toggle("is-active", btn.getAttribute("data-tab") === tab);
    });
    Object.entries(panels).forEach(([name, el]) => {
      if (el) el.classList.toggle("hidden", name !== tab);
    });

    if (updateUrl && window.history && window.location.pathname !== pathForTab(tab)) {
      window.history.pushState({ tab }, "", pathForTab(tab) + window.location.search);
    }

    if (tab === "stories" && cachedNewStories.length === 0) {
      loadNewStories();
    } else if (tab === "rank") {
      loadStoryRank(activeRankPeriod);
      loadUserRank();
    } else if (tab === "apk" && !activeDownloadUrl) {
      fetchLatestRelease();
      fetchApkDownloadStats();
    }
  }

  navTabs.forEach((btn) => {
    btn.addEventListener("click", () => switchTab(btn.getAttribute("data-tab") || "stories"));
  });

  if (brandHomeLink) {
    brandHomeLink.addEventListener("click", (e) => {
      e.preventDefault();
      switchTab("stories");
    });
  }
  if (jumpApkBtn) jumpApkBtn.addEventListener("click", () => switchTab("apk"));
  if (jumpRankBtn) jumpRankBtn.addEventListener("click", () => switchTab("rank"));

  window.addEventListener("popstate", () => {
    switchTab(tabFromPath(window.location.pathname), false);
  });

  // --- Summary & Profile API ---
  async function loadSummaryStats() {
    try {
      const resp = await fetch("/api/stats/summary");
      const data = await resp.json();
      if (!resp.ok || !data.success || !data.data) return;
      const d = data.data;
      statTotalStories.textContent = String(d.total_stories || 0);
      statTotalViews.textContent = String(d.total_views || 0);
      statTotalMinutes.textContent = formatReadDuration(d.total_read_minutes || 0);
      statTotalBooks.textContent = String(d.total_books_read || 0);
      statTotalDownloads.textContent = String(d.total_downloads || 0);
    } catch {
      // ignore optional summary errors
    }
  }

  async function loadActiveProfile() {
    const uid = getActiveUid();
    if (!uid) {
      cachedProfile = null;
      updateProfileChip();
      renderProfileCard();
      return;
    }
    try {
      const resp = await fetch(`/api/users/me?uid=${encodeURIComponent(uid)}`);
      const data = await resp.json();
      if (resp.ok && data.success) {
        cachedProfile = data.data || null;
        updateProfileChip();
        renderProfileCard();
      }
    } catch {
      // ignore network error
    }
  }

  function renderProfileCard() {
    const uid = getActiveUid();
    if (!uid || !cachedProfile) {
      profileStatsCard.classList.add("hidden");
      return;
    }
    profileStatsCard.classList.remove("hidden");
    profileLiveName.textContent = cachedProfile.display_name || "Độc giả";
    profileLiveUid.textContent = `UID: ${cachedProfile.uid.slice(0, 14)}`;
    profileLivePoints.textContent = `${Number(cachedProfile.points) || 0} điểm`;
    profileLiveMinutes.textContent = formatReadDuration(cachedProfile.read_minutes || 0);
    profileLiveBooks.textContent = `${Number(cachedProfile.books_read) || 0} cuốn`;
  }

  // --- Story & Rank Rendering (safe DOM builders, zero innerHTML) ---
  function createStoryCoverElement(story, formatLabel) {
    if (isSafeHttpUrl(story.cover_url)) {
      const img = document.createElement("img");
      img.className = "story-cover";
      img.src = story.cover_url.trim();
      img.alt = story.title || "Bìa truyện";
      img.loading = "lazy";
      img.addEventListener("error", () => {
        img.replaceWith(createFallbackSpineElement(story.title, formatLabel));
      });
      return img;
    }
    return createFallbackSpineElement(story.title, formatLabel);
  }

  function createFallbackSpineElement(title, formatLabel) {
    const box = document.createElement("div");
    box.className = "story-cover-fallback";
    const fmt = document.createElement("span");
    fmt.className = "spine-fmt";
    fmt.textContent = formatLabel;
    const ttl = document.createElement("span");
    ttl.className = "spine-title";
    ttl.textContent = title || "Truyện";
    box.append(fmt, ttl);
    return box;
  }

  function buildStoryCard(story, rankPosition = null, viewsText = null) {
    const card = document.createElement("article");
    card.className = rankPosition ? "rank-card" : "story-card";

    if (rankPosition !== null) {
      const rankBadge = document.createElement("span");
      rankBadge.className = `rank-badge ${rankPosition <= 3 ? `top-${rankPosition}` : ""}`;
      rankBadge.textContent = `#${rankPosition}`;
      card.appendChild(rankBadge);
    }

    const fmtLabel = detectFormatLabel(story.file_url);
    card.appendChild(createStoryCoverElement(story, fmtLabel));

    const info = document.createElement("div");
    info.className = "story-info";

    const metaTop = document.createElement("div");
    metaTop.className = "story-meta-top";

    const fmtPill = document.createElement("span");
    fmtPill.className = "pill pill-accent";
    fmtPill.textContent = fmtLabel;

    const viewsSpan = document.createElement("span");
    viewsSpan.className = "story-views";
    viewsSpan.textContent = viewsText || `${Number(story.total_views) || 0} lượt đọc`;

    metaTop.append(fmtPill, viewsSpan);

    const titleEl = document.createElement("h3");
    titleEl.className = "story-title";
    titleEl.textContent = story.title || "Chưa có tiêu đề";

    const authorEl = document.createElement("p");
    authorEl.className = "story-author";
    authorEl.textContent = story.author || "Chưa rõ tác giả";

    info.append(metaTop, titleEl, authorEl);

    const readBtn = document.createElement("button");
    readBtn.type = "button";
    readBtn.className = "btn btn-primary";
    readBtn.textContent = "Đọc ngay";
    readBtn.addEventListener("click", () => openStoryReader(story));

    card.append(info, readBtn);
    return card;
  }

  function matchesFormatFilter(story) {
    if (activeFormatFilter === "ALL") return true;
    const fmt = detectFormatLabel(story.file_url);
    if (activeFormatFilter === "TEXT") return fmt === "TXT" || fmt === "HTML" || fmt === "MD";
    return fmt === activeFormatFilter;
  }

  function renderNewStories() {
    const q = (storySearchInput.value || "").trim().toLowerCase();
    const list = cachedNewStories.filter((s) => {
      const matchesQuery =
        !q ||
        (s.title || "").toLowerCase().includes(q) ||
        (s.author || "").toLowerCase().includes(q);
      return matchesQuery && matchesFormatFilter(s);
    });

    storiesGridEl.replaceChildren();
    storiesCountPill.textContent = `${cachedNewStories.length} đầu sách trên D1`;

    if (list.length === 0) {
      storiesStatusEl.replaceChildren();
      storiesStatusEl.classList.remove("hidden");
      const msg = document.createElement("span");
      msg.textContent =
        q || activeFormatFilter !== "ALL"
          ? "Không tìm thấy truyện phù hợp với bộ lọc hiện tại."
          : "Kho D1 chưa có đầu sách nào. Bạn có thể mở đọc trực tiếp tệp EPUB, TXT, HTML hoặc PDF từ máy của mình ngay bây giờ.";
      storiesStatusEl.appendChild(msg);
      if (!q && activeFormatFilter === "ALL") {
        const tryBtn = document.createElement("button");
        tryBtn.type = "button";
        tryBtn.className = "btn btn-primary";
        tryBtn.textContent = "Mở sách từ máy để đọc thử";
        tryBtn.addEventListener("click", () => localBookInput.click());
        storiesStatusEl.appendChild(tryBtn);
      }
      return;
    }

    storiesStatusEl.classList.add("hidden");
    list.forEach((story) => {
      storiesGridEl.appendChild(buildStoryCard(story));
    });
  }

  async function loadNewStories() {
    storiesStatusEl.classList.remove("hidden");
    storiesStatusEl.textContent = "Đang tải danh sách truyện từ D1…";
    storiesGridEl.replaceChildren();

    try {
      const resp = await fetch("/api/stories/new?limit=30");
      const data = await resp.json();
      if (!resp.ok || !data.success) {
        throw new Error(data.error || "API error");
      }
      cachedNewStories = Array.isArray(data.data) ? data.data : [];
      renderNewStories();
    } catch {
      storiesCountPill.textContent = "Chưa kết nối D1";
      storiesStatusEl.replaceChildren();
      storiesStatusEl.classList.remove("hidden");
      const msg = document.createElement("span");
      msg.textContent =
        "Chưa lấy được danh sách truyện từ Worker D1 (bạn vẫn có thể đọc tệp sách từ máy hoặc tải APK).";
      const tryBtn = document.createElement("button");
      tryBtn.type = "button";
      tryBtn.className = "btn btn-primary";
      tryBtn.textContent = "Mở sách từ máy (.EPUB, .TXT, .HTML, .PDF)";
      tryBtn.addEventListener("click", () => localBookInput.click());
      storiesStatusEl.append(msg, tryBtn);
    }
  }

  async function loadStoryRank(period) {
    activeRankPeriod = period;
    if (activeRankSubtab === "stories") {
      rankStatusEl.classList.remove("hidden");
      rankStatusEl.textContent = "Đang tải bảng xếp hạng truyện…";
    }
    try {
      const resp = await fetch(`/api/stories/rank?type=${encodeURIComponent(period)}`);
      const data = await resp.json();
      if (!resp.ok || !data.success) {
        throw new Error(data.error || "API error");
      }
      cachedStoryRank = Array.isArray(data.data) ? data.data : [];
      renderRankTab();
    } catch {
      cachedStoryRank = [];
      renderRankTab("Không thể tải bảng xếp hạng truyện từ D1.");
    }
  }

  async function loadUserRank() {
    if (activeRankSubtab === "readers") {
      rankStatusEl.classList.remove("hidden");
      rankStatusEl.textContent = "Đang tải bảng xếp hạng độc giả…";
    }
    try {
      const resp = await fetch("/api/users/rank");
      const data = await resp.json();
      if (!resp.ok || !data.success) {
        throw new Error(data.error || "API error");
      }
      cachedUserRank = Array.isArray(data.data) ? data.data : [];
      updateProfileChip();
      renderRankTab();
    } catch {
      cachedUserRank = [];
      renderRankTab("Không thể tải bảng xếp hạng độc giả từ D1.");
    }
  }

  function renderRankTab(errorMessage = "") {
    const isStories = activeRankSubtab === "stories";
    rankPeriodChips.classList.toggle("hidden", !isStories);
    rankStoriesListEl.classList.toggle("hidden", !isStories);
    rankReadersListEl.classList.toggle("hidden", isStories);

    if (errorMessage) {
      rankStatusEl.classList.remove("hidden");
      rankStatusEl.textContent = errorMessage;
      return;
    }

    if (isStories) {
      rankStoriesListEl.replaceChildren();
      if (cachedStoryRank.length === 0) {
        rankStatusEl.classList.remove("hidden");
        rankStatusEl.textContent = "Chưa có lượt đọc truyện trong khoảng thời gian này.";
        return;
      }
      rankStatusEl.classList.add("hidden");
      cachedStoryRank.forEach((story, idx) => {
        const periodViews = Number(story.period_views) || 0;
        const totalViews = Number(story.total_views) || 0;
        const viewsText =
          activeRankPeriod === "all"
            ? `${totalViews} lượt đọc`
            : `${periodViews} lượt kỳ này • ${totalViews} tổng`;
        rankStoriesListEl.appendChild(buildStoryCard(story, idx + 1, viewsText));
      });
    } else {
      rankReadersListEl.replaceChildren();
      if (cachedUserRank.length === 0) {
        rankStatusEl.classList.remove("hidden");
        rankStatusEl.textContent = "Chưa có độc giả nào trong bảng xếp hạng.";
        return;
      }
      rankStatusEl.classList.add("hidden");
      const currentUid = getActiveUid();

      cachedUserRank.forEach((user, idx) => {
        const rankPos = idx + 1;
        const card = document.createElement("article");
        card.className = `rank-card ${currentUid && currentUid === user.uid ? "is-current-user" : ""}`;

        const badge = document.createElement("span");
        badge.className = `rank-badge ${rankPos <= 3 ? `top-${rankPos}` : ""}`;
        badge.textContent = `#${rankPos}`;
        card.appendChild(badge);

        const displayName = (user.display_name || "").trim() || "Độc giả ẩn danh";
        if (isSafeHttpUrl(user.avatar_url)) {
          const avatar = document.createElement("img");
          avatar.className = "reader-avatar";
          avatar.src = user.avatar_url.trim();
          avatar.alt = displayName;
          avatar.loading = "lazy";
          card.appendChild(avatar);
        } else {
          const avatar = document.createElement("div");
          avatar.className = "reader-avatar";
          avatar.textContent = displayName.charAt(0).toUpperCase();
          card.appendChild(avatar);
        }

        const info = document.createElement("div");
        info.className = "story-info";

        const nameEl = document.createElement("h3");
        nameEl.className = "story-title";
        nameEl.textContent = currentUid === user.uid ? `${displayName} (Bạn)` : displayName;

        const statsRow = document.createElement("div");
        statsRow.className = "reader-stats-row";

        const ptsPill = document.createElement("span");
        ptsPill.className = "pill pill-accent";
        ptsPill.textContent = `${Number(user.points) || 0} điểm`;

        const minPill = document.createElement("span");
        minPill.className = "pill pill-neutral";
        minPill.textContent = formatReadDuration(user.read_minutes);

        const booksPill = document.createElement("span");
        booksPill.className = "pill pill-success";
        booksPill.textContent = `${Number(user.books_read) || 0} sách đã đọc`;

        statsRow.append(ptsPill, minPill, booksPill);
        info.append(nameEl, statsRow);
        card.appendChild(info);

        const selectBtn = document.createElement("button");
        selectBtn.type = "button";
        selectBtn.className = "btn btn-secondary";
        selectBtn.textContent = currentUid === user.uid ? "Đang chọn" : "Đọc bằng tài khoản này";
        selectBtn.addEventListener("click", () => {
          writeStorage(STORAGE_UID_KEY, user.uid);
          cachedProfile = user;
          updateProfileChip();
          renderRankTab();
        });
        card.appendChild(selectBtn);

        rankReadersListEl.appendChild(card);
      });
    }
  }

  subtabStoriesBtn.addEventListener("click", () => {
    activeRankSubtab = "stories";
    subtabStoriesBtn.classList.add("is-active");
    subtabReadersBtn.classList.remove("is-active");
    subtabStoriesBtn.setAttribute("aria-selected", "true");
    subtabReadersBtn.setAttribute("aria-selected", "false");
    renderRankTab();
  });

  subtabReadersBtn.addEventListener("click", () => {
    activeRankSubtab = "readers";
    subtabReadersBtn.classList.add("is-active");
    subtabStoriesBtn.classList.remove("is-active");
    subtabReadersBtn.setAttribute("aria-selected", "true");
    subtabStoriesBtn.setAttribute("aria-selected", "false");
    renderRankTab();
  });

  rankPeriodChips.querySelectorAll(".chip-btn").forEach((chip) => {
    chip.addEventListener("click", () => {
      rankPeriodChips.querySelectorAll(".chip-btn").forEach((c) => c.classList.remove("is-active"));
      chip.classList.add("is-active");
      loadStoryRank(chip.getAttribute("data-period") || "week");
    });
  });

  if (storyFormatChips) {
    storyFormatChips.querySelectorAll(".chip-btn").forEach((chip) => {
      chip.addEventListener("click", () => {
        storyFormatChips.querySelectorAll(".chip-btn").forEach((c) => c.classList.remove("is-active"));
        chip.classList.add("is-active");
        activeFormatFilter = chip.getAttribute("data-format") || "ALL";
        renderNewStories();
      });
    });
  }

  refreshStoriesBtn.addEventListener("click", () => {
    loadNewStories();
    loadSummaryStats();
  });
  storySearchInput.addEventListener("input", renderNewStories);
  refreshRankBtn.addEventListener("click", () => {
    loadStoryRank(activeRankPeriod);
    loadUserRank();
  });

  // --- Profile Sync Modal ---
  profileChipBtn.addEventListener("click", () => {
    profileUidInput.value = getActiveUid();
    profileFeedback.classList.add("hidden");
    renderProfileCard();
    profileModal.classList.remove("hidden");
  });

  profileCloseBtn.addEventListener("click", () => profileModal.classList.add("hidden"));

  async function deriveWebUid(email) {
    const clean = email.trim().toLowerCase();
    if (window.crypto && window.crypto.subtle) {
      const buf = await window.crypto.subtle.digest("SHA-256", new TextEncoder().encode(clean));
      const hex = Array.from(new Uint8Array(buf))
        .slice(0, 10)
        .map((b) => b.toString(16).padStart(2, "0"))
        .join("");
      return `web_${hex}`;
    }
    return `web_${clean.replace(/[^a-z0-9]/g, "").slice(0, 24)}`;
  }

  profileSaveBtn.addEventListener("click", async () => {
    const manualUid = (profileUidInput.value || "").trim().slice(0, 128);
    const displayName = (profileNameInput.value || "").trim().slice(0, 120);
    const email = (profileEmailInput.value || "").trim().slice(0, 255);

    if (!manualUid && !email) {
      profileFeedback.textContent = "Vui lòng nhập Email (để tạo hồ sơ) hoặc dán UID có sẵn.";
      profileFeedback.classList.remove("hidden");
      return;
    }

    const targetUid = manualUid || (await deriveWebUid(email));
    if (email) {
      profileSaveBtn.disabled = true;
      try {
        const resp = await fetch("/api/users/sync", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            uid: targetUid,
            email,
            display_name: displayName || email.split("@")[0],
            avatar_url: null,
          }),
        });
        const data = await resp.json();
        if (!resp.ok || !data.success) {
          throw new Error(data.error || "Sync failed");
        }
        cachedProfile = data.data;
      } catch {
        profileFeedback.textContent = "Không thể đồng bộ hồ sơ lên D1 lúc này.";
        profileFeedback.classList.remove("hidden");
        profileSaveBtn.disabled = false;
        return;
      }
      profileSaveBtn.disabled = false;
    }

    writeStorage(STORAGE_UID_KEY, targetUid);
    await loadActiveProfile();
    loadSummaryStats();
    if (activeTab === "rank") renderRankTab();
    profileModal.classList.add("hidden");
  });

  profileClearBtn.addEventListener("click", () => {
    writeStorage(STORAGE_UID_KEY, "");
    cachedProfile = null;
    updateProfileChip();
    renderProfileCard();
    profileModal.classList.add("hidden");
    if (activeTab === "rank") renderRankTab();
  });

  // --- Built-in Safe Pure-JS ZIP & EPUB Parser ---
  function findEocdOffset(bytes) {
    const minOffset = Math.max(0, bytes.length - 65557);
    for (let i = bytes.length - 22; i >= minOffset; i -= 1) {
      if (
        bytes[i] === 0x50 &&
        bytes[i + 1] === 0x4b &&
        bytes[i + 2] === 0x05 &&
        bytes[i + 3] === 0x06
      ) {
        return i;
      }
    }
    return -1;
  }

  async function unzipEntries(arrayBuffer) {
    const bytes = new Uint8Array(arrayBuffer);
    const view = new DataView(arrayBuffer);
    const eocdOffset = findEocdOffset(bytes);
    if (eocdOffset < 0) throw new Error("NOT_A_ZIP");

    const totalEntries = view.getUint16(eocdOffset + 10, true);
    const cdOffset = view.getUint32(eocdOffset + 16, true);
    const decoder = new TextDecoder("utf-8");
    const entries = new Map();

    let ptr = cdOffset;
    for (let i = 0; i < totalEntries && ptr + 46 <= bytes.length; i += 1) {
      if (view.getUint32(ptr, true) !== 0x02014b50) break;
      const method = view.getUint16(ptr + 10, true);
      const compSize = view.getUint32(ptr + 20, true);
      const nameLen = view.getUint16(ptr + 28, true);
      const extraLen = view.getUint16(ptr + 30, true);
      const commentLen = view.getUint16(ptr + 32, true);
      const localOffset = view.getUint32(ptr + 42, true);
      const name = decoder.decode(bytes.subarray(ptr + 46, ptr + 46 + nameLen));
      ptr += 46 + nameLen + extraLen + commentLen;

      if (name.endsWith("/") || localOffset + 30 > bytes.length) continue;
      if (view.getUint32(localOffset, true) !== 0x04034b50) continue;
      const lfNameLen = view.getUint16(localOffset + 26, true);
      const lfExtraLen = view.getUint16(localOffset + 28, true);
      const dataStart = localOffset + 30 + lfNameLen + lfExtraLen;
      if (dataStart + compSize > bytes.length) continue;

      entries.set(name, {
        method,
        slice: bytes.subarray(dataStart, dataStart + compSize),
      });
    }
    return entries;
  }

  async function readZipTextEntry(entries, entryPath) {
    const entry = entries.get(entryPath);
    if (!entry) return null;
    let rawBytes = entry.slice;
    if (entry.method === 8) {
      if (typeof DecompressionStream === "undefined") {
        throw new Error("NO_DEFLATE_SUPPORT");
      }
      const stream = new Blob([entry.slice]).stream().pipeThrough(new DecompressionStream("deflate-raw"));
      rawBytes = new Uint8Array(await new Response(stream).arrayBuffer());
    } else if (entry.method !== 0) {
      return null;
    }
    return new TextDecoder("utf-8").decode(rawBytes);
  }

  function resolveEpubHref(baseDir, href) {
    const cleanHref = decodeURIComponent((href || "").split("#")[0].split("?")[0]);
    try {
      return new URL(cleanHref, `https://epub.local/${baseDir}`).pathname.replace(/^\/+/, "");
    } catch {
      return cleanHref;
    }
  }

  function extractReadableBlocksFromHtml(htmlText, fallbackTitle) {
    const doc = new DOMParser().parseFromString(htmlText, "text/html");
    doc.querySelectorAll("script, style, iframe, object, embed, svg, noscript").forEach((el) => el.remove());

    const headingEl = doc.querySelector("h1, h2, h3, title");
    const title = (headingEl?.textContent || "").trim() || fallbackTitle;
    const paragraphs = [];
    const blockNodes = doc.body
      ? doc.body.querySelectorAll("h1, h2, h3, h4, p, li, blockquote, pre")
      : [];

    blockNodes.forEach((node) => {
      const txt = (node.textContent || "").replace(/\s+/g, " ").trim();
      if (txt) paragraphs.push(txt);
    });

    if (paragraphs.length === 0 && doc.body) {
      const whole = (doc.body.textContent || "").trim();
      whole
        .split(/\n{2,}/)
        .map((line) => line.trim())
        .filter(Boolean)
        .forEach((p) => paragraphs.push(p));
    }

    return { title, paragraphs };
  }

  async function parseEpubBuffer(arrayBuffer, fallbackTitle) {
    const entries = await unzipEntries(arrayBuffer);
    const containerXml = await readZipTextEntry(entries, "META-INF/container.xml");
    if (!containerXml) throw new Error("INVALID_EPUB");

    const containerDoc = new DOMParser().parseFromString(containerXml, "application/xml");
    const rootFileEl = containerDoc.querySelector("rootfile");
    const opfPath = rootFileEl?.getAttribute("full-path") || "";
    const opfXml = await readZipTextEntry(entries, opfPath);
    if (!opfXml) throw new Error("INVALID_OPF");

    const opfDir = opfPath.includes("/") ? opfPath.slice(0, opfPath.lastIndexOf("/") + 1) : "";
    const opfDoc = new DOMParser().parseFromString(opfXml, "application/xml");
    const bookTitle = (opfDoc.querySelector("title")?.textContent || "").trim() || fallbackTitle;
    const bookAuthor = (opfDoc.querySelector("creator")?.textContent || "").trim();

    const manifest = new Map();
    opfDoc.querySelectorAll("manifest > item").forEach((item) => {
      const id = item.getAttribute("id");
      const href = item.getAttribute("href");
      const mediaType = item.getAttribute("media-type") || "";
      if (id && href) manifest.set(id, { href, mediaType });
    });

    const chapters = [];
    const spineItems = Array.from(opfDoc.querySelectorAll("spine > itemref")).slice(0, 180);
    for (let idx = 0; idx < spineItems.length; idx += 1) {
      const idref = spineItems[idx].getAttribute("idref");
      const mItem = idref ? manifest.get(idref) : null;
      if (!mItem) continue;
      if (!mItem.mediaType.includes("html") && !/\.(x?html?|xml)$/i.test(mItem.href)) continue;

      const resolvedPath = resolveEpubHref(opfDir, mItem.href);
      const htmlText = await readZipTextEntry(entries, resolvedPath);
      if (!htmlText) continue;

      const parsed = extractReadableBlocksFromHtml(htmlText, `Chương ${chapters.length + 1}`);
      if (parsed.paragraphs.length > 0) {
        chapters.push(parsed);
      }
    }

    if (chapters.length === 0) throw new Error("EMPTY_EPUB");
    return { bookTitle, bookAuthor, chapters };
  }

  function renderChapterAtIndex(index) {
    if (readerChapters.length === 0) return;
    readerChapterIndex = Math.min(readerChapters.length - 1, Math.max(0, index));
    const chapter = readerChapters[readerChapterIndex];

    readerChapterSelect.value = String(readerChapterIndex);
    readerPrevChBtn.disabled = readerChapterIndex <= 0;
    readerNextChBtn.disabled = readerChapterIndex >= readerChapters.length - 1;

    const wrap = document.createElement("article");
    wrap.className = "reader-chapter";
    const h2 = document.createElement("h2");
    h2.textContent = chapter.title;
    wrap.appendChild(h2);

    chapter.paragraphs.forEach((pText) => {
      const p = document.createElement("p");
      p.textContent = pText;
      wrap.appendChild(p);
    });

    readerBody.replaceChildren(wrap);
    readerBody.scrollTop = 0;

    const pct = Math.round(((readerChapterIndex + 1) / readerChapters.length) * 100);
    readerProgressFill.style.width = `${pct}%`;

    if (readerChapterIndex === readerChapters.length - 1 && !readerMarkedCompleteThisOpen) {
      markCurrentBookCompleted();
    }
  }

  readerPrevChBtn.addEventListener("click", () => renderChapterAtIndex(readerChapterIndex - 1));
  readerNextChBtn.addEventListener("click", () => renderChapterAtIndex(readerChapterIndex + 1));
  readerChapterSelect.addEventListener("change", () => {
    renderChapterAtIndex(parseInt(readerChapterSelect.value, 10) || 0);
  });

  // --- Web Reader Modal + Reading Stats Sync ---
  function markCurrentBookCompleted() {
    readerCompleteBtn.disabled = true;
    readerCompleteBtn.textContent = "Đã hoàn thành sách này";
    flushWebReadingStats(true);
  }

  async function flushWebReadingStats(forceBookCompletion = false) {
    const uid = getActiveUid();
    const story = activeReaderStory;
    if (!story) return;

    const nowMs = Date.now();
    const elapsedSec =
      readerSessionStartMs > 0 ? Math.max(0, Math.round((nowMs - readerSessionStartMs) / 1000)) : 0;
    readerSessionStartMs = nowMs;

    const prevRemSec = Math.max(0, parseInt(readStorage(STORAGE_REM_SEC_KEY, "0"), 10) || 0);
    const totalSec = prevRemSec + elapsedSec;
    const minutesDelta = Math.floor(totalSec / 60);
    const nextRemSec = totalSec % 60;
    writeStorage(STORAGE_REM_SEC_KEY, String(nextRemSec));

    let booksDelta = 0;
    if (forceBookCompletion && !readerMarkedCompleteThisOpen) {
      const completed = getCompletedStoriesSet();
      if (!completed.has(String(story.id))) {
        booksDelta = 1;
        readerMarkedCompleteThisOpen = true;
        markStoryCompletedLocally(story.id);
      }
    }

    if (!uid || (minutesDelta === 0 && booksDelta === 0)) {
      if (forceBookCompletion && !uid) {
        readerSyncStatus.textContent = "Hãy gắn hồ sơ D1 để đồng bộ phút đọc & sách đã hoàn thành.";
      }
      return;
    }

    try {
      const resp = await fetch("/api/users/reading-stats", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          uid,
          read_minutes_delta: minutesDelta,
          books_read_delta: booksDelta,
        }),
      });
      if (resp.ok) {
        readerSyncStatus.textContent =
          booksDelta > 0
            ? `Đã đồng bộ +${minutesDelta} phút & +1 sách hoàn thành vào D1.`
            : `Đã đồng bộ +${minutesDelta} phút đọc vào D1.`;
        loadActiveProfile();
        loadSummaryStats();
        if (activeTab === "rank") loadUserRank();
      }
    } catch {
      // Keep quiet if offline
    }
  }

  function setupReaderModalShell(story, fmtLabel, isLocalFile = false) {
    activeReaderStory = story;
    readerChapters = [];
    readerChapterIndex = 0;
    readerChapterNav.classList.add("hidden");
    readerChapterSelect.replaceChildren();
    readerProgressFill.style.width = "0%";

    readerMarkedCompleteThisOpen = getCompletedStoriesSet().has(String(story.id));
    readerSessionStartMs = Date.now();

    readerFormatPill.textContent = fmtLabel;
    readerModalTitle.textContent = story.title || "Đang mở truyện";
    readerModalAuthor.textContent = story.author || (isLocalFile ? "Tệp mở từ máy" : "Chưa rõ tác giả");
    readerTimerPill.textContent = "0 phút phiên này";
    readerCompleteBtn.disabled = readerMarkedCompleteThisOpen;
    readerCompleteBtn.textContent = readerMarkedCompleteThisOpen
      ? "Đã hoàn thành sách này"
      : "Hoàn thành (+1 sách)";

    if (!isLocalFile && isSafeHttpUrl(story.file_url)) {
      readerDownloadFileLink.href = story.file_url.trim();
      readerDownloadFileLink.classList.remove("hidden");
    } else {
      readerDownloadFileLink.href = "#";
      readerDownloadFileLink.classList.add("hidden");
    }

    const uid = getActiveUid() || null;
    readerSyncStatus.textContent = uid
      ? "Đang đồng bộ lượt đọc & phút đọc cho hồ sơ D1 của bạn."
      : "Chế độ khách: gắn hoặc tạo hồ sơ ở góc trên để tích điểm, phút đọc & số sách.";

    applyReaderAppearance();
    readerModal.classList.remove("hidden");

    if (readerTimerHandle) clearInterval(readerTimerHandle);
    readerTimerHandle = window.setInterval(() => {
      const mins = Math.floor((Date.now() - readerSessionStartMs) / 60000);
      readerTimerPill.textContent = `${mins} phút phiên này`;
    }, 5000);
  }

  function mountParsedChapters(chapters, bookTitleOverride = "", bookAuthorOverride = "") {
    if (bookTitleOverride) readerModalTitle.textContent = bookTitleOverride;
    if (bookAuthorOverride) readerModalAuthor.textContent = bookAuthorOverride;
    readerChapters = chapters;
    readerChapterSelect.replaceChildren();
    chapters.forEach((ch, idx) => {
      const opt = document.createElement("option");
      opt.value = String(idx);
      opt.textContent = `${idx + 1}. ${ch.title}`;
      readerChapterSelect.appendChild(opt);
    });
    readerChapterNav.classList.remove("hidden");
    renderChapterAtIndex(0);
  }

  async function openStoryReader(story) {
    const fmt = detectFormatLabel(story.file_url);
    setupReaderModalShell(story, fmt, false);

    const uid = getActiveUid() || null;
    fetch("/api/stories/view", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ story_id: story.id, uid }),
    })
      .then((res) => {
        if (res.ok) {
          story.total_views = (Number(story.total_views) || 0) + 1;
          renderNewStories();
          loadSummaryStats();
        }
      })
      .catch(() => {});

    readerBody.replaceChildren();
    if (!isSafeHttpUrl(story.file_url)) {
      const msg = document.createElement("p");
      msg.className = "reader-notice";
      msg.textContent = "Đường dẫn tệp truyện chưa hợp lệ.";
      readerBody.appendChild(msg);
      return;
    }

    if (fmt === "PDF") {
      const iframe = document.createElement("iframe");
      iframe.className = "reader-frame";
      iframe.src = story.file_url.trim();
      iframe.title = story.title || "Trình xem PDF";
      readerBody.appendChild(iframe);
      return;
    }

    const loading = document.createElement("p");
    loading.className = "reader-notice";
    loading.textContent = "Đang tải nội dung truyện…";
    readerBody.appendChild(loading);

    if (fmt === "EPUB") {
      try {
        const res = await fetch(story.file_url.trim());
        if (!res.ok) throw new Error("FETCH_FAILED");
        const parsed = await parseEpubBuffer(await res.arrayBuffer(), story.title);
        mountParsedChapters(parsed.chapters, parsed.bookTitle, parsed.bookAuthor || story.author);
        return;
      } catch {
        // Fallback when remote host disallows CORS
      }
    }

    if (fmt === "TXT" || fmt === "MD" || fmt === "HTML") {
      try {
        const res = await fetch(story.file_url.trim());
        if (!res.ok) throw new Error("FETCH_FAILED");
        const rawText = await res.text();
        if (fmt === "HTML") {
          const parsedHtml = extractReadableBlocksFromHtml(rawText, story.title);
          mountParsedChapters([parsedHtml]);
        } else {
          const pre = document.createElement("div");
          pre.className = "reader-text";
          pre.textContent = rawText;
          readerBody.replaceChildren(pre);
        }
        return;
      } catch {
        // Fallback notice below
      }
    }

    const fallbackBox = document.createElement("div");
    fallbackBox.className = "reader-notice";
    const p1 = document.createElement("p");
    p1.textContent =
      `Máy chủ lưu tệp ${fmt} này không cho phép đọc trực tiếp qua CORS hoặc là định dạng chuyên dụng cho app Android.`;
    const p2 = document.createElement("p");
    p2.textContent =
      "Bạn có thể nhấn 'Tải tệp gốc mở bằng App' để đọc trong ứng dụng Thư Viện, hoặc dùng 'Mở sách từ máy' để đọc tệp đã tải về ngay trên trình duyệt.";
    fallbackBox.append(p1, p2);
    readerBody.replaceChildren(fallbackBox);
  }

  async function openLocalBookFile(file) {
    if (!file) return;
    const fmt = detectFormatLabel(file.name);
    const title = file.name.replace(/\.[^.]+$/, "");
    setupReaderModalShell({ id: `local_${file.name}_${file.size}`, title, file_url: file.name }, fmt, true);

    readerBody.replaceChildren();
    if (fmt === "PDF") {
      if (activeBlobUrl) URL.revokeObjectURL(activeBlobUrl);
      activeBlobUrl = URL.createObjectURL(file);
      const iframe = document.createElement("iframe");
      iframe.className = "reader-frame";
      iframe.src = activeBlobUrl;
      iframe.title = title;
      readerBody.appendChild(iframe);
      return;
    }

    if (fmt === "EPUB") {
      try {
        const parsed = await parseEpubBuffer(await file.arrayBuffer(), title);
        mountParsedChapters(parsed.chapters, parsed.bookTitle, parsed.bookAuthor || "Tệp EPUB từ máy");
      } catch {
        const err = document.createElement("p");
        err.className = "reader-notice";
        err.textContent = "Không thể phân tích tệp EPUB này trên trình duyệt. Hãy thử mở bằng ứng dụng Android Thư Viện.";
        readerBody.replaceChildren(err);
      }
      return;
    }

    const text = await file.text();
    if (fmt === "HTML") {
      const parsedHtml = extractReadableBlocksFromHtml(text, title);
      mountParsedChapters([parsedHtml]);
    } else {
      const pre = document.createElement("div");
      pre.className = "reader-text";
      pre.textContent = text;
      readerBody.replaceChildren(pre);
    }
  }

  if (openLocalBookBtn && localBookInput) {
    openLocalBookBtn.addEventListener("click", () => localBookInput.click());
    localBookInput.addEventListener("change", () => {
      const file = localBookInput.files && localBookInput.files[0];
      if (file) openLocalBookFile(file);
      localBookInput.value = "";
    });
  }

  readerBody.addEventListener("scroll", () => {
    if (!activeReaderStory) return;
    const maxScroll = readerBody.scrollHeight - readerBody.clientHeight;
    if (maxScroll > 0) {
      const scrollRatio = readerBody.scrollTop / maxScroll;
      if (readerChapters.length <= 1) {
        readerProgressFill.style.width = `${Math.round(scrollRatio * 100)}%`;
      }
      if (!readerMarkedCompleteThisOpen && maxScroll > 200 && scrollRatio >= 0.95) {
        if (readerChapters.length <= 1 || readerChapterIndex === readerChapters.length - 1) {
          markCurrentBookCompleted();
        }
      }
    }
  });

  readerCompleteBtn.addEventListener("click", markCurrentBookCompleted);

  function closeStoryReader() {
    if (readerTimerHandle) {
      clearInterval(readerTimerHandle);
      readerTimerHandle = null;
    }
    flushWebReadingStats(false);
    activeReaderStory = null;
    if (activeBlobUrl) {
      URL.revokeObjectURL(activeBlobUrl);
      activeBlobUrl = null;
    }
    readerModal.classList.add("hidden");
  }

  readerCloseBtn.addEventListener("click", closeStoryReader);

  // --- GitHub Releases APK Fetcher ---
  function selectApkAsset(assets) {
    if (!Array.isArray(assets)) return null;
    const apks = assets.filter(
      (a) => a && typeof a.name === "string" && a.name.toLowerCase().endsWith(".apk")
    );
    if (apks.length === 0) return null;
    return (
      apks.find((a) => a.name.toLowerCase().includes("thuvien")) ||
      apks.find((a) => a.name.toLowerCase().includes("release")) ||
      apks[0]
    );
  }

  async function fetchApkDownloadStats() {
    try {
      const resp = await fetch("/api/downloads");
      const data = await resp.json();
      if (resp.ok && Number.isFinite(Number(data.totalDownloads))) {
        apkDownloadsPill.textContent = `${data.totalDownloads} lượt tải`;
        apkDownloadsPill.classList.remove("hidden");
      }
    } catch {
      // Optional counter
    }
  }

  async function fetchLatestRelease() {
    versionPill.textContent = "Đang kiểm tra bản mới…";
    statusEl.textContent = "Đang tự động lấy bản phát hành mới nhất từ GitHub Releases…";

    try {
      let response = await fetch(`https://api.github.com/repos/${repo}/releases/latest`, {
        headers: { Accept: "application/vnd.github+json" },
      });

      let release = null;
      if (response.ok) {
        release = await response.json();
      } else {
        const listResp = await fetch(`https://api.github.com/repos/${repo}/releases?per_page=3`, {
          headers: { Accept: "application/vnd.github+json" },
        });
        if (listResp.ok) {
          const list = await listResp.json();
          if (Array.isArray(list) && list.length > 0) release = list[0];
        }
      }

      if (!release) throw new Error("NO_RELEASE");

      const apkAsset = selectApkAsset(release.assets);
      const tag = typeof release.tag_name === "string" && release.tag_name ? release.tag_name : "latest";
      activeReleaseTag = tag;
      const pageHref = isSafeGithubAssetUrl(release.html_url) ? release.html_url : latestReleasePage;

      versionPill.textContent = `Phiên bản ${tag}`;
      apkDateEl.textContent = formatDate(release.published_at);
      releasesPageLink.href = releasesUrl;

      if (apkAsset && isSafeGithubAssetUrl(apkAsset.browser_download_url)) {
        activeDownloadUrl = apkAsset.browser_download_url;
        apkFilenameEl.textContent = apkAsset.name;
        apkSizeEl.textContent = formatBytes(apkAsset.size);
        downloadBtn.href = activeDownloadUrl;
        downloadBtn.setAttribute("download", apkAsset.name);
        downloadLabel.textContent = `Tải ${apkAsset.name}`;
        copyBtn.disabled = false;
        statusEl.textContent = "Sẵn sàng tải tệp cài đặt Android trực tiếp từ GitHub Releases.";
      } else {
        activeDownloadUrl = pageHref;
        apkFilenameEl.textContent = "Xem trong GitHub Releases";
        apkSizeEl.textContent = "—";
        downloadBtn.href = pageHref;
        downloadBtn.removeAttribute("download");
        downloadLabel.textContent = "Mở trang tải trên GitHub";
        copyBtn.disabled = false;
        statusEl.textContent = "Đã tìm thấy bản phát hành mới trên GitHub Releases.";
      }

      const bodyText = typeof release.body === "string" ? release.body.trim() : "";
      if (bodyText) {
        notesBody.textContent = bodyText;
        notesCard.classList.remove("hidden");
      } else {
        notesCard.classList.add("hidden");
      }
    } catch {
      activeDownloadUrl = releasesUrl;
      versionPill.textContent = "GitHub Releases";
      apkFilenameEl.textContent = "Xem trên GitHub Releases";
      downloadBtn.href = releasesUrl;
      downloadBtn.removeAttribute("download");
      downloadLabel.textContent = "Mở trang GitHub Releases";
      copyBtn.disabled = false;
      notesCard.classList.add("hidden");
      statusEl.textContent = "Mở GitHub Releases để tải phiên bản APK mới nhất.";
    }
  }

  downloadBtn.addEventListener("click", () => {
    fetch("/api/downloads", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ tag: activeReleaseTag }),
    })
      .then(() => {
        fetchApkDownloadStats();
        loadSummaryStats();
      })
      .catch(() => {});
  });

  copyBtn.addEventListener("click", async () => {
    if (!activeDownloadUrl) return;
    try {
      await navigator.clipboard.writeText(activeDownloadUrl);
      copyLabel.textContent = "Đã sao chép link!";
      window.setTimeout(() => {
        copyLabel.textContent = "Sao chép link tải";
      }, 2200);
    } catch {
      copyLabel.textContent = "Không thể tự sao chép";
    }
  });

  refreshReleaseBtn.addEventListener("click", fetchLatestRelease);

  // Init
  if (repoPill) repoPill.textContent = repo;
  if (releasesPageLink) releasesPageLink.href = releasesUrl;
  if (footerRepoLink) footerRepoLink.href = repoUrl;
  updateProfileChip();
  loadSummaryStats();
  loadActiveProfile();
  switchTab(tabFromPath(window.location.pathname), false);
})();
