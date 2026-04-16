let movies = [];
let selectedTitles = [];

const movieSelect = document.getElementById("movieSelect");
const movieFilter = document.getElementById("movieFilter");
const selectedList = document.getElementById("selectedList");
const recList = document.getElementById("recList");
const statusEl = document.getElementById("status");

function renderSelected() {
  selectedList.innerHTML = "";
  selectedTitles.forEach((t) => {
    const li = document.createElement("li");
    li.textContent = t;

    const btn = document.createElement("button");
    btn.textContent = "Remove";
    btn.className = "mini";
    btn.addEventListener("click", () => {
      selectedTitles = selectedTitles.filter((x) => x !== t);
      renderSelected();
    });

    li.appendChild(btn);
    selectedList.appendChild(li);
  });
}

function setStatus(msg) {
  statusEl.textContent = msg;
}

async function loadMovies() {
  const res = await fetch("/movies");
  movies = await res.json();

  // Populate select with movie titles.
  movieSelect.innerHTML = "";
  movies.forEach((m) => {
    const opt = document.createElement("option");
    opt.value = m.title;
    opt.textContent = m.title;
    movieSelect.appendChild(opt);
  });
}

function applyFilter() {
  const q = (movieFilter.value || "").toLowerCase();
  const options = movieSelect.options;
  for (let i = 0; i < options.length; i++) {
    const text = options[i].text.toLowerCase();
    options[i].hidden = !text.includes(q);
  }
}

async function selectAndRecommend() {
  if (selectedTitles.length === 0) {
    setStatus("Select at least one movie.");
    recList.innerHTML = "";
    return;
  }

  setStatus("Computing recommendations...");
  recList.innerHTML = "";

  // 1) POST /select with user-selected movies.
  const body = { movieTitles: selectedTitles };
  const selRes = await fetch("/select", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });

  if (!selRes.ok) {
    const errText = await selRes.text();
    throw new Error(errText || "Failed to store selection");
  }

  // 2) GET /recommend (no movieTitle) => uses stored selection.
  const recRes = await fetch("/recommend?k=5");
  const recs = await recRes.json();

  setStatus("");
  recs.forEach((r) => {
    const li = document.createElement("li");
    li.textContent = `${r.title} (score: ${r.similarity.toFixed(3)})`;
    recList.appendChild(li);
  });
}

document.getElementById("addBtn").addEventListener("click", () => {
  const title = movieSelect.value;
  if (!title) return;
  if (!selectedTitles.includes(title)) {
    selectedTitles.push(title);
    renderSelected();
  }
});

movieFilter.addEventListener("input", applyFilter);
document.getElementById("recommendBtn").addEventListener("click", async () => {
  try {
    await selectAndRecommend();
  } catch (e) {
    setStatus(`Error: ${e.message || e}`);
  }
});

// Init
loadMovies().then(() => {
  applyFilter();
  renderSelected();
});

