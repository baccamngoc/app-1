(() => {
  const DEFAULT_REPO = "baccamngoc/app-1";
  const REPO_PATTERN = /^[A-Za-z0-9._-]+\/[A-Za-z0-9._-]+$/;
  const STORAGE_THEME_KEY = "thu_vien_web_theme";
  const STORAGE_UID_KEY = "thu_vien_active_uid";
  const STORAGE_REM_SEC_KEY = "thu_vien_read_rem_seconds";
  const STORAGE_COMPLETED_KEY = "thu_vien_completed_stories";

  const params = new URLSearchParams(window.location.search);
  const rawRepo = (params.get("repo") || "").trim();
  const repo = REPO_PATTERN.test(rawRepo) ? rawRepo : DEFAULT_REPO;
  const releasesUrl = `https://github.com/${repo}/releases`;
  const latestReleasePage = `https://github.com/${repo}/releases/latest`;
  const repoUrl = `https://github.com/${repo}`;

  // DOM References
  const navTabs = document.querySelectorAll(".nav-tab");
  const panels = {
    stories: document.getElementById("panel-stories"),
    rank: document.getElementById("panel-rank"),
    apk: document.getElementById("panel-apk"),
  };

  const storiesCountPill = document.getElementById("stories-count-pill");
  const storySearchInput = document.getElementById("story-search-input");
  const refreshStoriesBtn = document.getElementById("refresh-stories-btn");
  const storiesStatusEl = document.getElementById("stories-status");
  const storiesGridEl = document.getElementById("stories-grid");
  const jumpApkBtn = document.getElementById("jump-apk-btn");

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
  const profileUidInput = document.getElementById("profile-uid-input");
  const profileSaveBtn = document.getElementById("profile-save-btn");
  const profileClearBtn = document.getElementById("profile-clear-btn");

  const readerModal = document.getElementById("reader-modal");
  const readerFormatPill = document.getElementById("reader-format-pill");
  const readerModalTitle = document.getElementById("reader-modal-title");
  const readerModalAuthor = document.getElementById("reader-modal-author");
  const readerTimerPill = document.getElementById("reader-timer-pill");
  const readerCompleteBtn = document.getElementById("reader-complete-btn");
  const readerCloseBtn = document.getElementById("reader-close-btn");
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
  let activeRankSubtab = "stories";
  let activeRankPeriod = "week";
  let cachedNewStories = [];
  let cachedStoryRank = [];
  let cachedUserRank = [];
  let activeDownloadUrl = "";
  let activeReleaseTag = "latest";

  let activeReaderStory = null;
  let readerSessionStartMs = 0;
  let readerTimerHandle = null;
  let readerMarkedCompleteThisOpen = false;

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
    const supported = new Set(["EPUB", "MOBI", "AZW3", "PDF", "DOCX", "DOC", "TXT", "HTML", "ZIP", "CBZ", "7Z", "RAR"]);
    return supported.has(ext) ? ext : "EBOOK";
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
      const matched = cachedUserRank.find((u) => u.uid === uid);
      activeUidLabel.textContent = matched?.display_name || `UID: ${uid.slice(0, 10)}…`;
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

  function markStoryCompletedLocally(storyId) {
    const set = getCompletedStoriesSet();
    set.add(String(storyId));
    writeStorage(STORAGE_COMPLETED_KEY, JSON.stringify([...set]));
  }

  // --- Theme ---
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

  // --- Tabs ---
  function switchTab(tab) {
    activeTab = tab;
    navTabs.forEach((btn) => {
      btn.classList.toggle("is-active", btn.getAttribute("data-tab") === tab);
    });
    Object.entries(panels).forEach(([name, el]) => {
      if (el) el.classList.toggle("hidden", name !== tab);
    });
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
    btn.addEventListener("click", () => {
      switchTab(btn.getAttribute("data-tab") || "stories");
    });
  });

  if (jumpApkBtn) {
    jumpApkBtn.addEventListener("click", () => switchTab("apk"));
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

  function renderNewStories() {
    const q = (storySearchInput.value || "").trim().toLowerCase();
    const list = q
      ? cachedNewStories.filter(
          (s) =>
            (s.title || "").toLowerCase().includes(q) ||
            (s.author || "").toLowerCase().includes(q)
        )
      : cachedNewStories;

    storiesGridEl.replaceChildren();
    storiesCountPill.textContent = `${cachedNewStories.length} đầu sách trên D1`;

    if (list.length === 0) {
      storiesStatusEl.classList.remove("hidden");
      storiesStatusEl.textContent = q
        ? "Không tìm thấy truyện phù hợp với từ khóa."
        : "Chưa có truyện nào trong bảng stories trên D1.";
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
      storiesStatusEl.classList.remove("hidden");
      storiesStatusEl.textContent =
        "Chưa lấy được danh sách truyện từ Worker D1 (kiểm tra binding DB hoặc dữ liệu bảng stories).";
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

  refreshStoriesBtn.addEventListener("click", loadNewStories);
  storySearchInput.addEventListener("input", renderNewStories);
  refreshRankBtn.addEventListener("click", () => {
    loadStoryRank(activeRankPeriod);
    loadUserRank();
  });

  // --- Profile UID Modal ---
  profileChipBtn.addEventListener("click", () => {
    profileUidInput.value = getActiveUid();
    profileModal.classList.remove("hidden");
  });

  profileCloseBtn.addEventListener("click", () => profileModal.classList.add("hidden"));

  profileSaveBtn.addEventListener("click", () => {
    const val = (profileUidInput.value || "").trim().slice(0, 128);
    writeStorage(STORAGE_UID_KEY, val);
    updateProfileChip();
    profileModal.classList.add("hidden");
    if (activeTab === "rank") renderRankTab();
  });

  profileClearBtn.addEventListener("click", () => {
    writeStorage(STORAGE_UID_KEY, "");
    updateProfileChip();
    profileModal.classList.add("hidden");
    if (activeTab === "rank") renderRankTab();
  });

  // --- Web Reader Modal + Reading Stats Sync ---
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
        readerSyncStatus.textContent = "Hãy gắn UID tài khoản để đồng bộ phút đọc & sách đã hoàn thành lên D1.";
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
        loadUserRank();
      }
    } catch {
      // Keep quiet if offline
    }
  }

  async function openStoryReader(story) {
    activeReaderStory = story;
    readerMarkedCompleteThisOpen = getCompletedStoriesSet().has(String(story.id));
    readerSessionStartMs = Date.now();

    const fmt = detectFormatLabel(story.file_url);
    readerFormatPill.textContent = fmt;
    readerModalTitle.textContent = story.title || "Đang mở truyện";
    readerModalAuthor.textContent = story.author || "Chưa rõ tác giả";
    readerTimerPill.textContent = "0 phút phiên này";
    readerCompleteBtn.disabled = readerMarkedCompleteThisOpen;
    readerCompleteBtn.textContent = readerMarkedCompleteThisOpen
      ? "Đã hoàn thành sách này"
      : "Hoàn thành (+1 sách)";

    if (isSafeHttpUrl(story.file_url)) {
      readerDownloadFileLink.href = story.file_url.trim();
      readerDownloadFileLink.classList.remove("hidden");
    } else {
      readerDownloadFileLink.href = "#";
      readerDownloadFileLink.classList.add("hidden");
    }

    const uid = getActiveUid() || null;
    readerSyncStatus.textContent = uid
      ? "Đang đồng bộ lượt đọc & phút đọc cho tài khoản của bạn."
      : "Chế độ khách: gắn UID ở góc trên để tích điểm, phút đọc & sách hoàn thành.";

    readerModal.classList.remove("hidden");

    if (readerTimerHandle) clearInterval(readerTimerHandle);
    readerTimerHandle = window.setInterval(() => {
      const mins = Math.floor((Date.now() - readerSessionStartMs) / 60000);
      readerTimerPill.textContent = `${mins} phút phiên này`;
    }, 5000);

    // Record view in D1
    fetch("/api/stories/view", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ story_id: story.id, uid }),
    })
      .then((res) => {
        if (res.ok) {
          story.total_views = (Number(story.total_views) || 0) + 1;
          renderNewStories();
        }
      })
      .catch(() => {});

    // Render story preview cleanly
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

    if (fmt === "TXT" || fmt === "HTML") {
      const loading = document.createElement("p");
      loading.className = "reader-notice";
      loading.textContent = "Đang tải nội dung văn bản…";
      readerBody.appendChild(loading);
      try {
        const res = await fetch(story.file_url.trim());
        if (!res.ok) throw new Error("FETCH_FAILED");
        const rawText = await res.text();
        const pre = document.createElement("div");
        pre.className = "reader-text";
        if (fmt === "HTML") {
          const doc = new DOMParser().parseFromString(rawText, "text/html");
          pre.textContent = (doc.body?.textContent || "").trim() || rawText;
        } else {
          pre.textContent = rawText;
        }
        readerBody.replaceChildren(pre);
        return;
      } catch {
        // Fallback notice below
      }
    }

    const fallbackBox = document.createElement("div");
    fallbackBox.className = "reader-notice";
    const p1 = document.createElement("p");
    p1.textContent =
      `Định dạng ${fmt} (hoặc tệp lưu trữ đám mây) được đọc tối ưu nhất bằng ứng dụng Thư Viện Android không cần giải nén.`;
    const p2 = document.createElement("p");
    p2.textContent =
      "Bạn có thể nhấn nút 'Tải tệp gốc mở bằng App' bên dưới, hoặc dùng 'Hoàn thành (+1 sách)' khi đã đọc xong.";
    fallbackBox.append(p1, p2);
    readerBody.replaceChildren(fallbackBox);
  }

  readerBody.addEventListener("scroll", () => {
    if (!activeReaderStory || readerMarkedCompleteThisOpen) return;
    const maxScroll = readerBody.scrollHeight - readerBody.clientHeight;
    if (maxScroll > 200 && readerBody.scrollTop / maxScroll >= 0.95) {
      readerCompleteBtn.disabled = true;
      readerCompleteBtn.textContent = "Đã hoàn thành sách này";
      flushWebReadingStats(true);
    }
  });

  readerCompleteBtn.addEventListener("click", () => {
    readerCompleteBtn.disabled = true;
    readerCompleteBtn.textContent = "Đã hoàn thành sách này";
    flushWebReadingStats(true);
  });

  function closeStoryReader() {
    if (readerTimerHandle) {
      clearInterval(readerTimerHandle);
      readerTimerHandle = null;
    }
    flushWebReadingStats(false);
    activeReaderStory = null;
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
      .then(() => fetchApkDownloadStats())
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
  loadNewStories();
})();
