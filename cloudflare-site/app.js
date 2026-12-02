(() => {
  const DEFAULT_REPO = "baccamngoc/app-1";
  const REPO_PATTERN = /^[A-Za-z0-9._-]+\/[A-Za-z0-9._-]+$/;

  const params = new URLSearchParams(window.location.search);
  const rawRepo = (params.get("repo") || "").trim();
  const repo = REPO_PATTERN.test(rawRepo) ? rawRepo : DEFAULT_REPO;

  const releasesUrl = `https://github.com/${repo}/releases`;
  const latestReleasePage = `https://github.com/${repo}/releases/latest`;
  const repoUrl = `https://github.com/${repo}`;

  const versionPill = document.getElementById("version-pill");
  const repoPill = document.getElementById("repo-pill");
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
  const refreshBtn = document.getElementById("refresh-release-btn");

  const themeToggleBtn = document.getElementById("theme-toggle");
  const moonIcon = document.getElementById("theme-icon-moon");
  const sunIcon = document.getElementById("theme-icon-sun");
  const metaThemeColor = document.getElementById("meta-theme-color");

  let activeDownloadUrl = "";

  function applyTheme(theme) {
    const isDark = theme === "dark";
    document.documentElement.setAttribute("data-theme", isDark ? "dark" : "light");
    if (moonIcon && sunIcon) {
      moonIcon.classList.toggle("hidden", isDark);
      sunIcon.classList.toggle("hidden", !isDark);
    }
    if (metaThemeColor) {
      metaThemeColor.setAttribute("content", isDark ? "#141210" : "#FBF6EC");
    }
  }

  const savedTheme = (() => {
    try {
      return localStorage.getItem("thu_vien_web_theme");
    } catch {
      return null;
    }
  })();

  if (savedTheme === "dark" || savedTheme === "light") {
    applyTheme(savedTheme);
  } else if (window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches) {
    applyTheme("dark");
  }

  if (themeToggleBtn) {
    themeToggleBtn.addEventListener("click", () => {
      const current = document.documentElement.getAttribute("data-theme") === "dark" ? "dark" : "light";
      const next = current === "dark" ? "light" : "dark";
      applyTheme(next);
      try {
        localStorage.setItem("thu_vien_web_theme", next);
      } catch {
        // ignore storage errors
      }
    });
  }

  function isSafeGithubAssetUrl(url) {
    try {
      const parsed = new URL(url);
      if (parsed.protocol !== "https:") return false;
      return (
        parsed.hostname === "github.com" ||
        parsed.hostname.endsWith(".githubusercontent.com")
      );
    } catch {
      return false;
    }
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
          if (Array.isArray(list) && list.length > 0) {
            release = list[0];
          }
        }
      }

      if (!release) {
        throw new Error("NO_RELEASE");
      }

      const apkAsset = selectApkAsset(release.assets);
      const tag = typeof release.tag_name === "string" && release.tag_name ? release.tag_name : "Mới nhất";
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
        statusEl.textContent =
          "Đã tìm thấy bản phát hành mới nhưng chưa thấy tệp .apk đính kèm. Vui lòng mở trang GitHub Releases để kiểm tra.";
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
      versionPill.textContent = "Chưa có bản phát hành hoặc đang bận";
      apkFilenameEl.textContent = "Xem trên GitHub Releases";
      apkSizeEl.textContent = "—";
      apkDateEl.textContent = "—";
      downloadBtn.href = releasesUrl;
      downloadBtn.removeAttribute("download");
      downloadLabel.textContent = "Mở trang GitHub Releases";
      copyBtn.disabled = false;
      notesCard.classList.add("hidden");
      statusEl.textContent =
        "Chưa lấy được thông tin tự động từ GitHub API (hoặc GitHub Actions đang build APK). Bạn vẫn có thể bấm nút để mở thẳng trang Releases.";
    }
  }

  if (repoPill) repoPill.textContent = repo;
  if (releasesPageLink) releasesPageLink.href = releasesUrl;
  if (footerRepoLink) footerRepoLink.href = repoUrl;
  if (downloadBtn) downloadBtn.href = latestReleasePage;

  if (copyBtn) {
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
        window.setTimeout(() => {
          copyLabel.textContent = "Sao chép link tải";
        }, 2200);
      }
    });
  }

  if (refreshBtn) {
    refreshBtn.addEventListener("click", () => {
      fetchLatestRelease();
    });
  }

  fetchLatestRelease();
})();
