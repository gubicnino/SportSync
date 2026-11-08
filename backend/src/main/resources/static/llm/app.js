// Naloga 4: obrazec -> POST /api/llm/f1/spored -> kartice dogodkov.
// Besedilo modela se vstavlja samo prek textContent (nikoli innerHTML), ker ga ne nadzorujemo.
const API = '/api/llm/f1';
const NAJVECJA_POMEMBNOST = 5;
const STEVILO_NADOMESTNIH_KARTIC = 3;
/** [od sekunde, besedilo] – en zahtevek, zato faze prikazujemo po pretecenem casu. */
const FAZE_NALAGANJA = [
	[0, 'Pridobivam spored in rezultate z Jolpica-F1 …'],
	[2, 'Jezikovni model piše komentarje za vaše dogodke …'],
];
let casovnikNalaganja = null;

const el = id => document.getElementById(id);
const casovniPas = Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC';
let nalozenaSezona = null;

document.addEventListener('DOMContentLoaded', async () => {
	el('datum').value = danes();
	el('pas').textContent = `Časovni pas: ${casovniPas}`;
	el('datum').addEventListener('change', naloziEkipe);
	el('obrazec').addEventListener('submit', poslji);
	await naloziEkipe();
});

function danes() {
	const d = new Date();
	const mesec = String(d.getMonth() + 1).padStart(2, '0');
	const dan = String(d.getDate()).padStart(2, '0');
	return `${d.getFullYear()}-${mesec}-${dan}`;
}

async function zahtevek(pot, moznosti) {
	const odgovor = await fetch(`${API}${pot}`, moznosti);
	const telo = await odgovor.json().catch(() => ({}));
	if (!odgovor.ok) {
		throw new Error(telo.napaka || `HTTP ${odgovor.status}`);
	}
	return telo;
}

/** Ekipe se razlikujejo po sezonah, zato se seznam osvezi, ko se spremeni leto datuma. */
async function naloziEkipe() {
	const sezona = (el('datum').value || danes()).slice(0, 4);
	if (sezona === nalozenaSezona) {
		return;
	}
	const izbor = el('ekipa');
	const prejsnja = izbor.value;
	izbor.disabled = true;
	el('napaka').textContent = '';
	try {
		const ekipe = await zahtevek(`/ekipe?${new URLSearchParams({ sezona })}`);
		izbor.replaceChildren(...ekipe.map(e => new Option(e.ime, e.id)));
		if (ekipe.length === 0) {
			izbor.replaceChildren(new Option(`Ni ekip za sezono ${sezona}`, ''));
		} else if (ekipe.some(e => e.id === prejsnja)) {
			izbor.value = prejsnja;
		}
		nalozenaSezona = sezona;
	} catch (napaka) {
		izbor.replaceChildren(new Option('Napaka pri nalaganju', ''));
		el('napaka').textContent = `Ekip ni bilo mogoče naložiti: ${napaka.message}`;
	} finally {
		izbor.disabled = false;
	}
}

async function poslji(dogodek) {
	dogodek.preventDefault();
	const telo = {
		ekipaId: el('ekipa').value,
		datum: el('datum').value,
		okno: Number(el('okno').value),
		casovniPas,
		seje: [...document.querySelectorAll('input[name="seja"]:checked')].map(c => c.value),
		opomba: el('opomba').value,
	};
	if (telo.seje.length === 0) {
		el('napaka').textContent = 'Izberite vsaj eno vrsto seje.';
		return;
	}
	nastaviNalaganje(true);
	try {
		const odgovor = await zahtevek('/spored', {
			method: 'POST',
			headers: { 'Content-Type': 'application/json' },
			body: JSON.stringify(telo),
		});
		prikazi(odgovor);
	} catch (napaka) {
		el('dogodki').replaceChildren();
		el('napaka').textContent = napaka.message;
	} finally {
		nastaviNalaganje(false);
	}
}

/** Takoj po kliku: zaklenjen obrazec, vrtavka v gumbu, okvir s fazo in stevcem sekund, nadomestne kartice. */
function nastaviNalaganje(nalaga) {
	const gumb = el('gumb');
	gumb.disabled = nalaga;
	gumb.classList.toggle('nalaga', nalaga);
	gumb.setAttribute('aria-busy', String(nalaga));
	el('gumbBesedilo').textContent = nalaga ? 'Nalagam …' : 'Pokaži spored';
	el('obrazec').querySelectorAll('input, select').forEach(polje => { polje.disabled = nalaga; });
	el('nalaganje').hidden = !nalaga;
	clearInterval(casovnikNalaganja);
	if (!nalaga) {
		return;
	}
	el('napaka').textContent = '';
	el('pregled').hidden = true;
	el('dogodki').replaceChildren(...Array.from({ length: STEVILO_NADOMESTNIH_KARTIC }, nadomestnaKartica));
	const zacetek = Date.now();
	const osvezi = () => {
		const sekunde = Math.floor((Date.now() - zacetek) / 1000);
		el('nalaganjeBesedilo').textContent = FAZE_NALAGANJA.filter(([od]) => sekunde >= od).pop()[1];
		el('nalaganjeCas').textContent = `${sekunde} s`;
	};
	osvezi();
	casovnikNalaganja = setInterval(osvezi, 1000);
	el('nalaganje').scrollIntoView({ block: 'nearest', behavior: 'smooth' });
}

function nadomestnaKartica() {
	const k = ustvari('div', 'kartica skelet');
	k.setAttribute('aria-hidden', 'true');
	['crta naslov', 'crta kratka', 'crta', 'crta'].forEach(razred => k.append(ustvari('div', razred)));
	return k;
}

function prikazi(o) {
	el('pregled').hidden = false;
	el('naslov').textContent = `${o.ekipa} · ${datumSl(o.odDatuma)} – ${datumSl(o.doDatuma)}`;
	el('dirkaci').textContent = o.dirkaci.length ? `Dirkači: ${o.dirkaci.join(', ')}` : '';
	el('povzetek').textContent = o.povzetek;
	el('dogodki').replaceChildren(...o.dogodki.map(kartica));
}

function kartica(d) {
	const k = ustvari('article', 'kartica dogodek');
	const glava = ustvari('div', 'glava');
	glava.append(ustvari('h3', '', `${d.dirka} · ${d.seja}`));
	const znacke = ustvari('div', 'znacke');
	if (d.pomembnost) {
		const zvezdice = ustvari('span', 'zvezdice',
			'★'.repeat(d.pomembnost) + '☆'.repeat(NAJVECJA_POMEMBNOST - d.pomembnost));
		zvezdice.title = `Pomembnost ${d.pomembnost}/${NAJVECJA_POMEMBNOST}`;
		zvezdice.setAttribute('aria-label', zvezdice.title);
		znacke.append(zvezdice);
	}
	znacke.append(ustvari('span', `status ${d.status}`, d.status === 'KONCANO' ? 'KONČANO' : 'PRIHAJA'));
	glava.append(znacke);

	k.append(glava, ustvari('p', 'cas', `${d.zacetekLokalno} (vaš čas) · ${d.proga}, ${d.drzava}`));
	if (d.rezultat) {
		k.append(ustvari('p', 'rezultat', d.rezultat));
	}
	if (d.komentar) {
		k.append(ustvari('p', 'komentar', d.komentar));
		if (d.nasvet) {
			k.append(ustvari('p', 'nasvet', `💡 ${d.nasvet}`));
		}
	} else {
		k.append(ustvari('p', 'brez', 'Model za ta dogodek ni vrnil komentarja.'));
	}
	return k;
}

function ustvari(oznaka, razred, besedilo) {
	const e = document.createElement(oznaka);
	if (razred) {
		e.className = razred;
	}
	if (besedilo !== undefined) {
		e.textContent = besedilo;
	}
	return e;
}

function datumSl(iso) {
	const [leto, mesec, dan] = iso.split('-').map(Number);
	return `${dan}. ${mesec}. ${leto}`;
}
