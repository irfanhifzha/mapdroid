import { getJSON } from "croot/api";
import { toastError } from "croot/toast";

const REPO = "irfanhifzha/mapdroid";
const RELEASE_API = `https://api.github.com/repos/${REPO}/releases/latest`;
const ASSET_NAME = "mapdroid-latest.apk";
const FALLBACK_INFO = "Unduhan selalu mengarah ke rilis terbaru di GitHub.";

const heroInfo = document.getElementById("release-info");
const panelInfo = document.getElementById("release-info-panel");

function formatBytes(bytes) {
  if (typeof bytes !== "number" || bytes <= 0) return "";
  const mb = bytes / (1024 * 1024);
  return `${mb.toFixed(mb >= 10 ? 0 : 1)} MB`;
}

function formatDate(iso) {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "";
  return new Intl.DateTimeFormat("id-ID", {
    day: "numeric",
    month: "long",
    year: "numeric",
  }).format(date);
}

async function loadLatestRelease() {
  try {
    const result = await getJSON(RELEASE_API);
    if (!result || result.status !== 200 || !result.data) {
      throw new Error(`GitHub API merespons ${result ? result.status : "tanpa data"}`);
    }

    const release = result.data;
    const assets = Array.isArray(release.assets) ? release.assets : [];
    const apk =
      assets.find((asset) => asset.name === ASSET_NAME) ||
      assets.find((asset) => typeof asset.name === "string" && asset.name.endsWith(".apk"));

    if (apk && apk.browser_download_url) {
      document.querySelectorAll("[data-download]").forEach((link) => {
        link.href = apk.browser_download_url;
      });
    }

    const parts = [];
    if (release.tag_name) parts.push(`Versi ${release.tag_name}`);
    if (apk) parts.push(formatBytes(apk.size));
    if (release.published_at) parts.push(`dirilis ${formatDate(release.published_at)}`);
    const text = parts.filter(Boolean).join(" · ");

    if (heroInfo) heroInfo.textContent = text || FALLBACK_INFO;
    if (panelInfo) {
      panelInfo.textContent = text
        ? `${text} · APK siap diunduh.`
        : FALLBACK_INFO;
    }
  } catch (error) {
    console.warn("Gagal memuat info rilis:", error);
    if (panelInfo) {
      panelInfo.textContent =
        "Info rilis tidak dapat dimuat saat ini. Tombol unduh tetap mengarah ke rilis terbaru.";
    }
    toastError("Info rilis tidak tersedia — unduhan tetap memakai rilis terbaru.");
  }
}

const year = document.getElementById("year");
if (year) year.textContent = String(new Date().getFullYear());

loadLatestRelease();
