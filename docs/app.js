const NATIONAL_FALLBACK = [
  { number: 1, name: "TVRI Nasional" },
  { number: 2, name: "TVRI World" },
  { number: 3, name: "TVRI Sport HD" },
  { number: 4, name: "RCTI" },
  { number: 5, name: "MNCTV" },
  { number: 6, name: "iNews" },
  { number: 7, name: "SCTV HD" },
  { number: 8, name: "Indosiar HD" },
  { number: 9, name: "Moji" },
  { number: 10, name: "Trans TV" },
  { number: 11, name: "Trans7" },
  { number: 12, name: "ANTV HD" },
  { number: 13, name: "tvOne HD" },
  { number: 14, name: "Kompas TV" },
  { number: 15, name: "RTV" },
  { number: 16, name: "MDTV" },
  { number: 17, name: "NET TV" },
  { number: 18, name: "BTV" },
  { number: 19, name: "CNN Indonesia" },
  { number: 20, name: "CNBC Indonesia" },
  { number: 21, name: "BN Channel" },
  { number: 22, name: "Nusantara TV" },
  { number: 23, name: "DAAI TV" }
];

const CHANNELS_JSON_URL =
  "https://github.com/examinis-heaven/tv-indonesia-lite/releases/latest/download/channels.json";

// Interactive Retro TV OSD preview
let previewIdx = 0;
const osdNum = document.getElementById("osdNum");
const osdName = document.getElementById("osdName");
const osdRes = document.getElementById("osdRes");
const centerName = document.getElementById("centerName");
const btnPrev = document.getElementById("btnChDown");
const btnNext = document.getElementById("btnChUp");

let previewList = NATIONAL_FALLBACK.slice(0, 23);

function renderPreview() {
  const ch = previewList[previewIdx];
  if (!ch) return;
  const numStr = String(ch.number).padStart(2, "0");
  osdNum.textContent = `CH ${numStr}`;
  osdName.textContent = ch.name;
  centerName.textContent = ch.name;
  osdRes.textContent = ch.name.includes("HD")
    ? "OTOMATIS • 720p (Pintar)"
    : "OTOMATIS • 480p–720p";
}

btnNext?.addEventListener("click", () => {
  previewIdx = (previewIdx + 1) % previewList.length;
  renderPreview();
});

btnPrev?.addEventListener("click", () => {
  previewIdx = (previewIdx - 1 + previewList.length) % previewList.length;
  renderPreview();
});

// Live channel directory
let allChannels = [...NATIONAL_FALLBACK];
let activeCat = "all";
const gridEl = document.getElementById("channelGrid");
const countEl = document.getElementById("channelCountBadge");
const searchEl = document.getElementById("channelSearch");
const filterWrap = document.getElementById("channelFilters");

function matchesCategory(ch, cat) {
  if (cat === "all") return true;
  if (cat === "nasional") return ch.number <= 23;
  if (cat === "tvri") return ch.name.toLowerCase().includes("tvri");
  if (cat === "lokal") return ch.number > 23 && !ch.name.toLowerCase().includes("tvri");
  return true;
}

function renderGrid(filter = "") {
  const q = filter.trim().toLowerCase();
  let items = allChannels.filter((c) => matchesCategory(c, activeCat));
  if (q) {
    items = items.filter(
      (c) =>
        c.name.toLowerCase().includes(q) || String(c.number).includes(q)
    );
  } else if (activeCat === "all") {
    items = items.slice(0, 32);
  }

  if (!gridEl) return;
  if (items.length === 0) {
    gridEl.innerHTML = `<div class="ch-empty">Saluran tidak ditemukan. Coba kata kunci lain.</div>`;
  } else {
    gridEl.innerHTML = items
      .map((c) => {
        const isNat = c.number <= 23;
        return `<div class="ch-item${isNat ? " ch-nat" : ""}">
          <span class="ch-num">${String(c.number).padStart(2, "0")}</span>
          <span class="ch-name">${escapeHtml(c.name)}</span>
          <span class="ch-live" title="Aktif"></span>
        </div>`;
      })
      .join("");
  }

  if (countEl) {
    countEl.textContent = q
      ? `Menampilkan ${items.length} hasil pencarian`
      : `Menampilkan ${items.length} dari ${allChannels.length} saluran aktif`;
  }
}

filterWrap?.addEventListener("click", (e) => {
  const btn = e.target.closest(".filter-pill");
  if (!btn) return;
  activeCat = btn.dataset.cat || "all";
  filterWrap.querySelectorAll(".filter-pill").forEach((b) => b.classList.toggle("active", b === btn));
  renderGrid(searchEl?.value || "");
});

function escapeHtml(str) {
  return String(str).replace(/[&<>"']/g, (m) => {
    return {
      "&": "&amp;",
      "<": "&lt;",
      ">": "&gt;",
      '"': "&quot;",
      "'": "&#39;"
    }[m];
  });
}

searchEl?.addEventListener("input", (e) => renderGrid(e.target.value));

renderPreview();
renderGrid();

// Auto-fetch latest APK release from GitHub API (zero manual web updates needed!)
const LATEST_RELEASE_API =
  "https://api.github.com/repos/examinis-heaven/tv-indonesia-lite/releases/latest";

fetch(LATEST_RELEASE_API)
  .then((r) => (r.ok ? r.json() : null))
  .then((rel) => {
    if (!rel || !rel.tag_name) return;
    const tag = rel.tag_name;
    const apkAsset = (rel.assets || []).find((a) =>
      String(a.name || "").toLowerCase().endsWith(".apk")
    );
    const apkUrl = apkAsset ? apkAsset.browser_download_url : null;
    const apkName = apkAsset ? apkAsset.name : `TVKu-${tag}.apk`;
    const sizeMb = apkAsset && apkAsset.size
      ? (apkAsset.size / (1024 * 1024)).toFixed(2).replace(".", ",")
      : null;

    // Update all version badges
    document.querySelectorAll(".brand-tag, .js-latest-ver").forEach((el) => {
      el.textContent = tag;
    });

    // Update all APK download links & labels
    if (apkUrl) {
      document.querySelectorAll('a[href$=".apk"]').forEach((a) => {
        a.setAttribute("href", apkUrl);
      });
    }
    const dlMain = document.getElementById("btnDownloadMain");
    if (dlMain) dlMain.textContent = `⬇ Unduh ${apkName}`;
    const dlHero = document.getElementById("btnDownloadHero");
    if (dlHero) {
      dlHero.textContent = sizeMb
        ? `⬇ Unduh TVKu Gratis (${sizeMb} MB)`
        : "⬇ Unduh TVKu Gratis";
    }
    const dlMeta = document.getElementById("downloadMeta");
    if (dlMeta && sizeMb) {
      dlMeta.innerHTML = `${tag} • <code>id.tvku.app</code> • Android 5.0–15+ (API 21–35) • ${sizeMb} MB`;
    }
    const adbBox = document.getElementById("adbCodeBox");
    if (adbBox) {
      adbBox.innerHTML = `adb connect IP_TV_BOX:5555<br />adb install -r ${escapeHtml(apkName)}`;
    }
  })
  .catch(() => {
    // Fallback v0.1.1 remains active cleanly
  });

// Fetch latest channels.json from GitHub Release
fetch(CHANNELS_JSON_URL)
  .then((r) => (r.ok ? r.json() : null))
  .then((data) => {
    if (data && Array.isArray(data.channels) && data.channels.length > 0) {
      allChannels = data.channels;
      previewList = data.channels.slice(0, 23);
      renderGrid(searchEl?.value || "");
      const statTotal = document.getElementById("statChannels");
      if (statTotal) statTotal.textContent = `${data.channels.length}+`;
    }
  })
  .catch(() => {
    // Fallback list remains active cleanly
  });
