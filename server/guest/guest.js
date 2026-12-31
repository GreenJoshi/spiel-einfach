"use strict";

// Der Schlüssel steht hinter dem # und geht nur als Kopfzeile an den Familienserver.
const key = location.hash.slice(1);
const byId = id => document.getElementById(id);
const filters = {players: byId("players"), minutes: byId("minutes"), age: byId("age")};
const wishes = new Map(); // Kategorie → true = gewünscht, false = ausgeschlossen
const FIGURE = "M45 37.9a9 9 0 0 1 18 0a9 9 0 0 1-18 0ZM46.6 46.9C51.2 49.4 56.8 49.4 61.4 46.9C62.7 48.1 62.4 49.7 "
    + "60.8 50.6C62.1 59.3 65.5 66.7 69.5 72.9C71.7 76.3 70.1 79.1 66.4 79.1L41.6 79.1C37.9 79.1 36.3 76.3 38.5 "
    + "72.9C42.5 66.7 45.9 59.3 47.2 50.6C45.6 49.7 45.3 48.1 46.6 46.9Z";
const photos = new Map();
let games = [];

const ask = path => fetch(path, {headers: {Authorization: "Bearer " + key}, cache: "no-store"});

function element(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text) node.textContent = text; // Nie innerHTML: Die Texte sind ungeprüft.
    return node;
}

function range(min, max) {
    if (min === undefined || max === undefined || min === max) return String(min ?? max ?? "");
    return min + "–" + max;
}

/* ---------- Bilder ---------- */

const visible = new IntersectionObserver(entries => entries.filter(entry => entry.isIntersecting).forEach(entry => {
    visible.unobserve(entry.target);
    loadPhoto(entry.target);
}), {rootMargin: "300px"});

/** Eigene Fotos brauchen den Schlüssel, ein gewöhnliches Bild kann ihn nicht mitschicken. */
async function loadPhoto(image) {
    const id = image.dataset.photo;
    if (!photos.has(id)) {
        photos.set(id, ask("/v1/guest/photo?id=" + id).then(async answer => {
            if (!answer.ok) throw new Error(String(answer.status));
            return URL.createObjectURL(await answer.blob());
        }));
    }
    try {
        image.src = await photos.get(id);
    } catch {
        photos.delete(id);
        image.remove();
    }
}

function fillCover(box, game) {
    box.style.setProperty("--hue", parseInt(game.id.slice(0, 6), 16) % 360);
    const figure = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    figure.setAttribute("viewBox", "0 0 108 108");
    figure.setAttribute("aria-hidden", "true");
    const path = document.createElementNS("http://www.w3.org/2000/svg", "path");
    path.setAttribute("d", FIGURE);
    figure.append(path);
    box.replaceChildren(figure);
    if (!game.cover && !game.photo) return;
    const image = element("img");
    image.alt = "";
    image.addEventListener("load", () => figure.remove());
    image.addEventListener("error", () => image.remove());
    if (game.photo) {
        image.dataset.photo = game.id;
        visible.observe(image);
    } else {
        image.loading = "lazy";
        image.referrerPolicy = "no-referrer";
        image.src = game.cover;
    }
    box.append(image);
}

/* ---------- Liste ---------- */

function tile(game) {
    const button = element("button", "game");
    button.type = "button";
    const cover = element("span", "cover");
    fillCover(cover, game);
    if (game.lent) cover.append(element("span", "badge", "Verliehen"));
    const info = element("span", "info");
    info.append(element("span", "title", game.title));
    if (game.categories) info.append(element("span", "categories", game.categories.join(" · ")));
    const players = range(game.minPlayers, game.maxPlayers), minutes = range(game.minMinutes, game.maxMinutes);
    const summary = [players && players + " Pers.", minutes && minutes + " Min.", game.minAge && "ab " + game.minAge];
    if (summary.some(Boolean)) info.append(element("span", "summary", 
        summary.filter(Boolean).map(part => part.replaceAll(" ", "\u00A0")).join(" · ")));
    button.append(cover, info);
    button.addEventListener("click", () => showDetails(game));
    return button;
}

/** true, false oder null, wenn das Spiel dazu keine Angabe hat. */
const matches = {
    players: (game, wanted) => game.minPlayers === undefined && game.maxPlayers === undefined ? null
        : wanted >= (game.minPlayers ?? 1) && wanted <= (game.maxPlayers ?? Infinity),
    minutes: (game, wanted) => game.minMinutes === undefined && game.maxMinutes === undefined ? null
        : (game.maxMinutes ?? game.minMinutes) <= wanted,
    age: (game, wanted) => game.minAge === undefined ? null : game.minAge <= wanted
};

/** Wie bei den Vorschlägen in der App: Eine gewünschte Kategorie reicht, eine ausgeschlossene hat Vorrang. */
function matchesCategories(game) {
    const categories = game.categories ?? [];
    if (categories.some(name => wishes.get(name) === false)) return false;
    if (![...wishes.values()].includes(true)) return true;
    return categories.length ? categories.some(name => wishes.get(name)) : null;
}

const simplify = text => text.toLocaleLowerCase("de").normalize("NFD").replace(/\p{M}/gu, "");
let shown = [];

function update() {
    const search = simplify(byId("search").value.trim());
    const active = Object.keys(filters).filter(name => filters[name].value);
    let unknown = 0;
    shown = games.filter(game => {
        if (!simplify(game.title).includes(search)) return false;
        const answers = active.map(name => matches[name](game, Number(filters[name].value)));
        answers.push(matchesCategories(game));
        if (answers.includes(false)) return false;
        if (answers.includes(null)) unknown++;
        return !answers.includes(null);
    });
    byId("games").replaceChildren(...shown.map(tile));
    const count = shown.length === 1 ? "1 Spiel" : shown.length + " Spiele";
    byId("count").textContent = count + (unknown ? `, dazu ${unknown} ohne passende Angabe` : "");
    byId("reset").hidden = !search && !active.length && !wishes.size;
    byId("random").disabled = !shown.some(game => !game.lent);
}

/* ---------- Kategorien ---------- */

function showWishes() {
    for (const chip of byId("categories").children) {
        const name = chip.textContent, wish = wishes.get(name);
        chip.className = "chip" + (wish === undefined ? "" : wish ? " wanted" : " excluded");
        chip.setAttribute("aria-pressed", String(wish === true));
        if (wish === false) chip.setAttribute("aria-label", name + ", ausgeschlossen");
        else chip.removeAttribute("aria-label");
    }
    byId("category-summary").textContent = [...wishes].map(([name, wanted]) => wanted ? name : "ohne " + name).join(", ");
}

function addCategories() {
    const names = [...new Set(games.flatMap(game => game.categories ?? []))].sort((a, b) => a.localeCompare(b, "de"));
    byId("category-box").hidden = !names.length;
    byId("categories").replaceChildren(...names.map(name => {
        const chip = element("button", "chip", name);
        chip.type = "button";
        chip.addEventListener("click", () => {
            if (!wishes.has(name)) wishes.set(name, true);
            else if (wishes.get(name)) wishes.set(name, false);
            else wishes.delete(name);
            showWishes();
            update();
        });
        return chip;
    }));
    showWishes();
}

/* ---------- Einzelnes Spiel ---------- */

function showDetails(game) {
    fillCover(byId("details-cover"), game);
    byId("details-title").textContent = game.title;
    byId("details-categories").textContent = (game.categories ?? []).join(" · ");
    byId("details-lent").hidden = !game.lent;
    const players = range(game.minPlayers, game.maxPlayers), minutes = range(game.minMinutes, game.maxMinutes);
    const facts = [
        players && [players, "Personen" + (game.bestPlayers ? ", ideal " + game.bestPlayers : "")],
        minutes && [minutes, "Minuten"], game.minAge && ["ab " + game.minAge, "Jahre"],
        game.complexity && [game.complexity.toLocaleString("de", {maximumFractionDigits: 1}) + " von 5", "Anspruch"],
        game.cooperative && ["Kooperativ", "Alle gemeinsam"]];
    byId("facts").replaceChildren(...facts.filter(Boolean).map(([value, label]) => {
        const fact = element("div");
        fact.append(element("dt", "", label), element("dd", "", value));
        return fact;
    }));
    const description = byId("description");
    description.textContent = game.description ?? "";
    description.lang = game.english ? "en" : "de";
    const links = [game.bgg && [game.bgg, game.english ? "Beschreibung von BoardGameGeek" : "Bei BoardGameGeek ansehen"],
        game.wikipedia && [game.wikipedia, "Beschreibung aus der Wikipedia (CC BY-SA)"]];
    byId("source").replaceChildren(...links.filter(Boolean).flatMap(([address, text], index) => {
        const link = element("a", "", text);
        link.href = address;
        link.target = "_blank";
        link.rel = "noopener noreferrer";
        return index ? [" · ", link] : [link];
    }));
    const dialog = byId("details");
    dialog.showModal();
    dialog.scrollTop = 0;
}

/* ---------- Start ---------- */

function fill(select, options) {
    select.replaceChildren(new Option("Egal", ""), ...options.map(([value, text]) => new Option(text, value)));
}

function setUp() {
    fill(filters.players, [1, 2, 3, 4, 5, 6, 7, 8, 10].map(count => [count, count === 1 ? "1 Person" : count + " Personen"]));
    fill(filters.minutes, [15, 30, 45, 60, 90, 120].map(minutes => [minutes, minutes + " Minuten"]));
    fill(filters.age, [3, 4, 5, 6, 7, 8, 10, 12, 14, 16].map(age => [age, age + " Jahre"]));
    addCategories();
    byId("filters").addEventListener("input", update);
    byId("filters").addEventListener("submit", event => event.preventDefault());
    byId("filters").addEventListener("reset", () => {
        wishes.clear();
        showWishes();
        setTimeout(update); // Erst danach sind die Felder leer.
    });
    byId("random").addEventListener("click", () => {
        const available = shown.filter(game => !game.lent);
        showDetails(available[Math.floor(Math.random() * available.length)]);
    });
    byId("close").addEventListener("click", () => byId("details").close());
    byId("details").addEventListener("click", event => {
        if (event.target === byId("details")) byId("details").close();
    });
    byId("filters").hidden = false;
    byId("credit").hidden = !games.some(game => game.bgg);
    update();
}

async function start() {
    const status = byId("count");
    if (!key) {
        status.textContent = "Dieser Link ist unvollständig. Bitte noch einmal ganz kopieren oder den QR-Code scannen.";
        return;
    }
    try {
        const answer = await ask("/v1/guest/games");
        if (!answer.ok) {
            status.textContent = answer.status === 401 ? "Dieser Link gilt nicht mehr. Bitte fragt nach einem neuen."
                : answer.status === 429 ? "Zu viele Versuche. Bitte in zehn Minuten noch einmal probieren."
                : "Das hat gerade nicht geklappt. Bitte später noch einmal probieren.";
            return;
        }
        games = (await answer.json()).games.sort((a, b) => a.title.localeCompare(b.title, "de", {numeric: true}));
        setUp();
    } catch {
        status.textContent = "Keine Verbindung. Seid ihr online?";
    }
}

window.addEventListener("hashchange", () => location.reload());
start();
