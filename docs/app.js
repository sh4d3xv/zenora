const REPO_URL = "https://github.com/sh4d3xv/zenora";
const STATUS_URL = "data/status.json";

const stateLabels = {
  done: "Selesai",
  active: "Berjalan",
  pending: "Menunggu",
  success: "success",
  failure: "failure",
  running: "running",
  unknown: "unknown",
};

function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text != null) node.textContent = text;
  return node;
}

function formatDate(value) {
  if (!value) return "—";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return new Intl.DateTimeFormat("id-ID", {
    dateStyle: "medium",
    timeStyle: "short",
  }).format(date);
}

function setBadge(node, status) {
  node.dataset.status = status || "unknown";
  node.textContent = stateLabels[status] || status || "unknown";
}

function renderPhases(phases) {
  const list = document.getElementById("phaseList");
  list.textContent = "";
  (phases || []).forEach((phase) => {
    const item = el("li", "phase");
    item.dataset.status = phase.status || "pending";
    const title = el("h3", null, phase.name || `Fase ${phase.id}`);
    item.append(title);
    item.append(el("p", null, phase.detail || ""));
    item.append(el("span", "state", stateLabels[phase.status] || phase.status || "menunggu"));
    list.append(item);
  });
}

function renderFeatures(features) {
  const grid = document.getElementById("featureGrid");
  grid.textContent = "";
  (features || []).forEach((feature) => {
    const item = el("div", "feature");
    item.dataset.status = feature.status || "pending";
    item.append(el("i"));
    item.append(el("span", null, feature.name));
    grid.append(item);
  });
}

function renderActivity(activity) {
  const list = document.getElementById("activityList");
  list.textContent = "";
  (activity || []).forEach((entry) => {
    const item = el("li");
    const time = el("time", null, entry.at || "");
    if (entry.at) time.dateTime = entry.at;
    item.append(time);
    item.append(el("p", null, entry.text || ""));
    list.append(item);
  });
}

function renderStatusCards(data) {
  const build = data.build || {};
  const tests = data.tests || {};

  setBadge(document.querySelector("#buildCard .badge"), build.status);
  document.getElementById("buildDetail").textContent = build.detail || "Belum ada build.";
  document.getElementById("buildCommit").textContent = build.commit || "—";
  document.getElementById("buildTime").textContent = formatDate(build.at);

  setBadge(document.querySelector("#testCard .badge"), tests.status);
  document.getElementById("testDetail").textContent = tests.detail || "Belum ada test.";
  document.getElementById("testCount").textContent = tests.count != null ? String(tests.count) : "—";
  document.getElementById("testTime").textContent = formatDate(tests.at);
}

function animateRing(percent) {
  const ring = document.getElementById("progressRing");
  const label = document.getElementById("overallPercent");
  const target = Math.max(0, Math.min(100, Number(percent) || 0));
  let current = 0;
  const step = Math.max(1, Math.round(target / 34));
  const timer = setInterval(() => {
    current = Math.min(target, current + step);
    ring.style.setProperty("--value", String(current));
    label.textContent = `${current}%`;
    if (current >= target) clearInterval(timer);
  }, 18);
}

function render(data) {
  document.getElementById("versionChip").textContent = `v${data.version || "1.3.0-dev"}`;
  document.getElementById("licenseChip").textContent = data.license || "GPL-3.0";
  document.getElementById("updatedChip").textContent = `Update ${formatDate(data.updatedAt)}`;
  document.getElementById("repoLink").href = REPO_URL;
  document.title = `${data.project || "ZENORA"} — Integration Dashboard`;

  renderPhases(data.phases);
  renderFeatures(data.features);
  renderActivity(data.activity);
  renderStatusCards(data);

  const percent = Number(data.overallPercent) || 0;
  document.getElementById("progressRing").style.setProperty("--value", "0");
  document.getElementById("overallPercent").textContent = "0%";
  requestAnimationFrame(() => animateRing(percent));
}

async function load() {
  try {
    const response = await fetch(`${STATUS_URL}?v=${Date.now()}`, { cache: "no-store" });
    if (!response.ok) throw new Error(`HTTP ${response.status}`);
    render(await response.json());
  } catch (error) {
    console.warn("Status dashboard tidak dapat dimuat:", error);
    render(window.ZENORA_FALLBACK_STATUS || {});
  }
}

load();
