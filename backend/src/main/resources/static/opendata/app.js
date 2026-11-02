// Naloga 3: podatki se pridobijo z REST API-ja ob nalaganju strani in ob vsaki spremembi filtra.
const API = '/api/opendata/sport-activity';
const BARVE = { modra: '#2563eb', svetloModra: '#93c5fd', zelena: '#16a34a', siva: '#9aa5b1' };

const el = id => document.getElementById(id);
let grafPogostost;
let grafStarost;

document.addEventListener('DOMContentLoaded', async () => {
	Chart.defaults.font.family = getComputedStyle(document.body).fontFamily;
	Chart.defaults.color = '#616e7c';
	ustvariGrafa();
	['leto', 'spol', 'starost', 'primerjava'].forEach(id => el(id).addEventListener('change', osvezi));
	await osvezi();
});

async function pridobi(pot, parametri) {
	const url = `${API}${pot}?${new URLSearchParams(parametri)}`;
	const odgovor = await fetch(url);
	const telo = await odgovor.json();
	if (!odgovor.ok) {
		throw new Error(telo.napaka || `HTTP ${odgovor.status}`);
	}
	return telo;
}

/** Ob prvem nalaganju so selecti prazni, zato streznik vrne privzete vrednosti. */
function izbraniFiltri() {
	return { leto: el('leto').value, spol: el('spol').value, starost: el('starost').value };
}

async function osvezi() {
	el('napaka').textContent = '';
	const filtri = izbraniFiltri();
	const primerjaj = el('primerjava').checked;
	el('leto').disabled = primerjaj;
	try {
		const glavni = primerjaj
			? pridobi('', { primerjava: 'leti', spol: filtri.spol, starost: filtri.starost })
			: pridobi('', filtri);
		const poStarosti = pridobi('/po-starosti', { leto: filtri.leto, spol: filtri.spol });
		const [podatki, starost] = await Promise.all([glavni, poStarosti]);

		napolniFiltre(podatki.filtri, podatki.izbrano, starost.izbrano);
		prikaziVir(podatki.vir);
		if (primerjaj) {
			prikaziPrimerjavo(podatki);
		} else {
			prikaziPorazdelitev(podatki);
		}
		prikaziStarost(starost);
	} catch (napaka) {
		el('napaka').textContent = `Napaka pri nalaganju podatkov: ${napaka.message}`;
	}
}

function napolniFiltre(filtri, izbrano, izbranoStarost) {
	// pri primerjavi let glavni odgovor nima izbranega leta, zato ga vzamemo iz grafa po starosti
	napolniSelect('leto', filtri.leto, (izbrano.leto || izbranoStarost.leto).koda);
	napolniSelect('spol', filtri.spol, izbrano.spol.koda);
	napolniSelect('starost', filtri.starost, izbrano.starostnaSkupina.koda);
}

function napolniSelect(id, kategorije, izbranaKoda) {
	const select = el(id);
	if (select.options.length === 0) {
		kategorije.forEach(k => select.add(new Option(k.oznaka, k.koda)));
	}
	select.value = izbranaKoda;
}

function prikaziVir(vir) {
	el('naslovVira').textContent = vir.naslov;
	const povezava = document.createElement('a');
	povezava.href = vir.url;
	povezava.textContent = vir.izvor;
	povezava.target = '_blank';
	povezava.rel = 'noopener';
	const vrstica = document.createElement('p');
	vrstica.append('Vir: ', povezava, ` · licenca ${vir.licenca} · posodobljeno ${vir.posodobljeno ?? 'neznano'}`
		+ ` · naloženo: ${vir.nalozeno} · format PC-Axis (.px)`);
	el('noga').replaceChildren(vrstica);
}

function prikaziPorazdelitev(podatki) {
	const { leto, spol, starostnaSkupina } = podatki.izbrano;
	el('naslovGlavni').textContent =
		`Pogostost športne aktivnosti – ${leto.oznaka}, spol: ${spol.oznaka}, starost: ${starostnaSkupina.oznaka}`;
	nastaviKpi([[odstotek(podatki.aktivniVsajEnkratTedensko), 'aktivnih vsaj 1-krat tedensko']]);

	grafPogostost.data.labels = podatki.podatki.map(p => p.pogostost);
	grafPogostost.data.datasets = [{
		label: `Delež oseb (%) – ${leto.oznaka}`,
		data: podatki.podatki.map(p => p.delez),
		backgroundColor: podatki.podatki.map(p => (p.pogostost === 'Nikoli' ? BARVE.siva : BARVE.modra)),
		borderRadius: 4,
	}];
	grafPogostost.options.plugins.tooltip.callbacks.afterLabel = () => '';
	grafPogostost.update();
}

function prikaziPrimerjavo(podatki) {
	const { spol, starostnaSkupina } = podatki.izbrano;
	el('naslovGlavni').textContent =
		`Primerjava ${podatki.letoOd} : ${podatki.letoDo} – spol: ${spol.oznaka}, starost: ${starostnaSkupina.oznaka}`;
	const razlikaAktivnih = podatki.aktivniOd === null || podatki.aktivniDo === null
		? null : podatki.aktivniDo - podatki.aktivniOd;
	nastaviKpi([
		[odstotek(podatki.aktivniOd), `aktivnih vsaj 1-krat tedensko (${podatki.letoOd})`],
		[odstotek(podatki.aktivniDo), `aktivnih vsaj 1-krat tedensko (${podatki.letoDo})`],
		[tocke(razlikaAktivnih), 'sprememba v odstotnih točkah', razlikaAktivnih],
	]);

	grafPogostost.data.labels = podatki.podatki.map(p => p.pogostost);
	grafPogostost.data.datasets = [
		{ label: podatki.letoOd, data: podatki.podatki.map(p => p.delezOd), backgroundColor: BARVE.svetloModra, borderRadius: 4 },
		{ label: podatki.letoDo, data: podatki.podatki.map(p => p.delezDo), backgroundColor: BARVE.modra, borderRadius: 4 },
	];
	grafPogostost.options.plugins.tooltip.callbacks.afterLabel = kontekst =>
		(kontekst.datasetIndex === 1 ? `Razlika: ${tocke(podatki.podatki[kontekst.dataIndex].razlika)}` : '');
	grafPogostost.update();
}

function prikaziStarost(podatki) {
	const { leto, spol } = podatki.izbrano;
	el('naslovStarost').textContent =
		`Aktivni vsaj enkrat tedensko in neaktivni po starostnih skupinah – ${leto.oznaka}, spol: ${spol.oznaka}`;
	grafStarost.data.labels = podatki.podatki.map(p => p.starostnaSkupina);
	grafStarost.data.datasets = [
		{ label: 'Aktivni vsaj 1-krat tedensko', data: podatki.podatki.map(p => p.aktivniVsajEnkratTedensko), backgroundColor: BARVE.zelena, borderRadius: 4 },
		{ label: 'Nikoli', data: podatki.podatki.map(p => p.nikoli), backgroundColor: BARVE.siva, borderRadius: 4 },
	];
	grafStarost.update();
}

function nastaviKpi(vrednosti) {
	el('kpi').replaceChildren(...vrednosti.map(([vrednost, opis, predznak]) => {
		const stevilo = document.createElement('strong');
		stevilo.textContent = vrednost;
		if (predznak) {
			stevilo.className = predznak > 0 ? 'plus' : 'minus';
		}
		const besedilo = document.createElement('span');
		besedilo.textContent = opis;
		const div = document.createElement('div');
		div.append(stevilo, besedilo);
		return div;
	}));
}

function ustvariGrafa() {
	const moznosti = max => ({
		responsive: true,
		maintainAspectRatio: false,
		scales: {
			y: { beginAtZero: true, max, title: { display: true, text: 'Delež oseb (%)' }, grid: { color: '#eef1f4' } },
			x: { grid: { display: false } },
		},
		plugins: {
			legend: { position: 'bottom' },
			tooltip: { callbacks: { label: k => `${k.dataset.label}: ${odstotek(k.parsed.y)}` } },
		},
	});
	grafPogostost = new Chart(el('grafPogostost'), { type: 'bar', data: { labels: [], datasets: [] }, options: moznosti() });
	grafStarost = new Chart(el('grafStarost'), { type: 'bar', data: { labels: [], datasets: [] }, options: moznosti(100) });
}

const odstotek = v => (v === null || v === undefined ? 'ni podatka' : `${v.toLocaleString('sl-SI')} %`);
const tocke = v => (v === null || v === undefined ? 'ni podatka' : `${v > 0 ? '+' : ''}${v.toLocaleString('sl-SI')} o. t.`);
