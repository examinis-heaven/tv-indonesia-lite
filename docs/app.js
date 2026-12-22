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
    ? "AUTO • 720p (Smart)"
    : "AUTO • 480p–720p";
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
const gridEl = document.getElementById("channelGrid");
const countEl = document.getElementById("channelCountBadge");
const searchEl = document.getElementById("channelSearch");

function renderGrid(filter = "") {
  const q = filter.trim().toLowerCase();
  const items = q
    ? allChannels.filter(
        (c) =>
          c.name.toLowerCase().includes(q) || String(c.number).includes(q)
      )
    : allChannels.slice(0, 28);

  if (!gridEl) return;
  gridEl.innerHTML = items
    .map(
      (c) =>
        `<div class="ch-item"><span class="ch-num">${String(c.number).padStart(
          2,
          "0"
        )}</span><span>${escapeHtml(c.name)}</span></div>`
    )
    .join("");

  if (countEl) {
    countEl.textContent = q
      ? `Menampilkan ${items.length} hasil dari ${allChannels.length} saluran`
      : `Menampilkan ${items.length} dari ${allChannels.length} saluran aktif`;
  }
}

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
