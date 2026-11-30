// Naloga 7: stran govori z REST mostom /api/pipe, ta pa prek poimenovane cevi s C# streznikom.
// Stanje streznika se preverja periodicno; ce zahtevek zaradi izpada ne uspe, se ponovi samodejno,
// ko se streznik spet odzove.
const API = '/api/pipe';
const el = id => document.getElementById(id);
const OSVEZI_STANJE_MS = 3000;

let povezan = null;          // null = se ne vemo
let cakajoce = null;         // funkcija, ki jo ponovimo, ko streznik spet tece
let izbranaEkipa = null;
let tekmovanja = [];

document.addEventListener('DOMContentLoaded', async () => {
	el('izracunaj').addEventListener('click', () => naloziLestvico());
	el('tekmovanje').addEventListener('change', () => naloziLestvico());
	await naloziTekmovanja();
	preveriStanje();
	setInterval(preveriStanje, OSVEZI_STANJE_MS);
});

class NapakaApi extends Error {
	constructor(sporocilo, status) { super(sporocilo); this.status = status; }
	get izpad() { return this.status === 503 || this.status === 504; }
}

async function pridobi(pot, parametri) {
	const url = parametri ? `${API}${pot}?${new URLSearchParams(parametri)}` : `${API}${pot}`;
	let odgovor;
	try {
		odgovor = await fetch(url);
	} catch {
		throw new NapakaApi('Spletni strežnik SportSync ni dosegljiv.', 0);
	}
	const telo = await odgovor.json().catch(() => ({}));
	if (!odgovor.ok) throw new NapakaApi(telo.napaka || `HTTP ${odgovor.status}`, odgovor.status);
	return telo;
}

// ---------- stanje povezave ----------

async function preveriStanje() {
	let s;
	try {
		s = await pridobi('/stanje');
	} catch (e) {
		s = { povezan: false, napaka: e.message };
	}
	const prej = povezan;
	povezan = s.povezan;
	const okvir = el('povezava');
	okvir.classList.toggle('da', povezan);
	okvir.classList.toggle('ne', !povezan);
	if (povezan) {
		el('povezavaNaslov').textContent = `Povezan na ${s.cev}`;
		el('povezavaPodrobno').textContent =
			`${s.streznik.streznik} · PID ${s.streznik.proces} · .NET ${s.streznik.runtime} · ` +
			`${s.streznik.obdelanihZahtevkov} zahtevkov · ping ${s.latencaMs} ms`;
	} else {
		el('povezavaNaslov').textContent = 'Strežnik ni na voljo';
		el('povezavaPodrobno').textContent = `Preverjam znova vsake ${OSVEZI_STANJE_MS / 1000} s … (${s.napaka || ''})`;
	}
	// streznik je spet tu: ponovi zahtevek, ki je prej padel zaradi izpada
	if (povezan && prej === false && cakajoce) {
		const f = cakajoce;
		cakajoce = null;
		f();
	}
}

// ---------- tekmovanja in lestvica ----------

async function naloziTekmovanja() {
	try {
		tekmovanja = await pridobi('/tekmovanja');
		el('tekmovanje').replaceChildren(...tekmovanja.map(t =>
			new Option(`${t.ime} (${t.odigranih}/${t.tekem} odigranih)`, t.ime)));
	} catch (e) {
		el('napaka').textContent = e.message;
	}
}

function nastaviNalaganje(da, besedilo = '') {
	el('izracunaj').disabled = da;
	el('stanje').textContent = besedilo;
}

async function naloziLestvico() {
	const ime = el('tekmovanje').value;
	if (!ime) return;
	el('napaka').textContent = '';
	el('opozorilo').textContent = '';
	nastaviNalaganje(true, 'Pošiljam tekme strežniku prek cevi …');
	try {
		const r = await pridobi('/lestvica', { tekmovanje: ime });
		prikaziLestvico(r.podatki);
		nastaviNalaganje(false, meritve(r));
		// najprej pocisti, nato opozoriloPredpomnilnik ob zadnjem znanem rezultatu nastavi ponovitev
		cakajoce = null;
		opozoriloPredpomnilnik(r);
		if (izbranaEkipa && r.podatki.vrstice.some(v => v.ekipa.id === izbranaEkipa)) naloziEkipo(izbranaEkipa);
		else el('ekipaKartica').hidden = true;
	} catch (e) {
		nastaviNalaganje(false);
		obravnavajNapako(e, () => naloziLestvico());
	}
}

function obravnavajNapako(e, ponovi) {
	if (e.izpad) {
		el('napaka').textContent = `${e.message} Ko se strežnik zažene, se podatki naložijo samodejno.`;
		cakajoce = ponovi;
		povezan = false;
	} else {
		el('napaka').textContent = e.message;
	}
}

function opozoriloPredpomnilnik(r, cilj = 'opozorilo') {
	el(cilj).textContent = r.izPredpomnilnika
		? `Strežnik trenutno ni na voljo – prikazan je zadnji znani rezultat (izračunan ob ${cas(r.izracunano)}). ${r.opozorilo}`
		: '';
	if (r.izPredpomnilnika && !cakajoce) cakajoce = () => naloziLestvico();
}

function meritve(r) {
	const m = r.meritve;
	return `Izračunano ob ${cas(r.izracunano)} · skupaj ${m.trajanjeSkupajMs} ms (strežnik ${m.trajanjeStreznikaMs} ms) · ` +
		`poskusov povezave: ${m.poskusov} · poslano ${kb(m.poslanihB)}, prejeto ${kb(m.prejetihB)}`;
}

function prikaziLestvico(l) {
	const kosarka = l.sport === 'BASKETBALL';
	el('lestvicaKartica').hidden = false;
	el('lestvicaNaslov').innerHTML = `${esc(l.tekmovanje)} <small>razvrstitev: ${esc(l.kriterij)}</small>`;
	el('lestvicaGlava').innerHTML = `<tr><th>#</th><th>Ekipa</th><th title="odigrane tekme">OT</th><th>Z</th>` +
		(kosarka ? '' : '<th>R</th>') + `<th>P</th><th>${kosarka ? 'Koši' : 'Goli'}</th><th>+/−</th>` +
		`<th>${kosarka ? '% zmag' : 'Točke'}</th><th>Forma</th></tr>`;
	el('lestvica').replaceChildren(...l.vrstice.map(v => {
		const tr = document.createElement('tr');
		tr.dataset.id = v.ekipa.id;
		tr.classList.toggle('izbran', v.ekipa.id === izbranaEkipa);
		tr.innerHTML = `<td>${v.mesto}</td><td>${esc(v.ekipa.ime)}</td><td>${v.odigrane}</td><td>${v.zmage}</td>` +
			(kosarka ? '' : `<td>${v.remiji}</td>`) + `<td>${v.porazi}</td><td>${v.dani}:${v.prejeti}</td>` +
			`<td>${predznak(v.razlika)}</td><td class="tocke">${kosarka ? v.odstotekZmag.toFixed(1) : v.tocke}</td>` +
			`<td>${forma(v.forma)}</td>`;
		tr.addEventListener('click', () => naloziEkipo(v.ekipa.id));
		return tr;
	}));

	const p = l.povzetek;
	const enota = kosarka ? 'košev' : 'golov';
	el('povzetek').innerHTML = [
		stevilka(p.odigraneTekme, 'odigranih tekem'),
		stevilka(p.povprecjeNaTekmo.toFixed(2), `${enota} na tekmo`),
		stevilka(`${p.odstotekZmagDomacih} %`, 'zmag domačih'),
		kosarka ? '' : stevilka(`${p.odstotekRemijev} %`, 'remijev'),
		stevilka(`${p.odstotekZmagGostov} %`, 'zmag gostov'),
		p.najvecjaZmaga ? stevilka(esc(p.najvecjaZmaga.opis), `najvišja zmaga (${esc(p.najvecjaZmaga.datum)})`) : '',
		p.najvecTock ? stevilka(esc(p.najvecTock.opis), `največ ${enota} (${p.najvecTock.vrednost})`) : '',
	].join('');
	el('izpuscene').textContent = l.izpuscene.length
		? `Neupoštevane tekme (${l.izpuscene.length}): ` + l.izpuscene.map(i => `${i.id} – ${i.razlog}`).join(', ')
		: '';
}

// ---------- statistika ekipe ----------

async function naloziEkipo(id) {
	izbranaEkipa = id;
	document.querySelectorAll('#lestvica tr').forEach(tr => tr.classList.toggle('izbran', tr.dataset.id === id));
	el('ekipaKartica').hidden = false;
	el('ekipaStanje').textContent = 'Računam statistiko ekipe …';
	try {
		const r = await pridobi(`/ekipe/${encodeURIComponent(id)}`);
		prikaziEkipo(r.podatki);
		el('ekipaStanje').textContent = meritve(r) + (r.izPredpomnilnika ? ' · zadnji znani rezultat (strežnik ni na voljo)' : '');
	} catch (e) {
		el('ekipaStanje').textContent = '';
		obravnavajNapako(e, () => naloziEkipo(id));
	}
}

function prikaziEkipo(s) {
	const kosarka = s.sport === 'BASKETBALL';
	el('ekipaNaslov').textContent = `${s.ekipa.ime} – statistika vseh tekmovanj`;
	const niz = s.trenutniNiz ? `${s.trenutniNiz.dolzina}× ${{ Z: 'zmaga', R: 'remi', P: 'poraz' }[s.trenutniNiz.izid]}` : '–';
	el('ekipaStevilke').innerHTML = [
		stevilka(`${s.skupaj.zmage}-${kosarka ? '' : s.skupaj.remiji + '-'}${s.skupaj.porazi}`, kosarka ? 'zmage-porazi' : 'zmage-remiji-porazi'),
		stevilka(`${s.skupaj.odstotekZmag} %`, 'zmag'),
		stevilka(`${s.skupaj.dani}:${s.skupaj.prejeti}`, kosarka ? 'koši' : 'goli'),
		stevilka(niz, 'trenutni niz'),
		stevilka(s.najdaljsiNizZmag, 'najdaljši niz zmag'),
		s.brezPrejetegaZadetka == null ? '' : stevilka(s.brezPrejetegaZadetka, 'tekem brez prejetega gola'),
		s.najboljsaTekma ? stevilka(esc(s.najboljsaTekma.rezultat), `najboljša: ${esc(s.najboljsaTekma.nasprotnik)}`) : '',
		stevilka(s.naslednjaTekma ? esc(s.naslednjaTekma.nasprotnik) : '–',
			s.naslednjaTekma ? `naslednja ${s.naslednjaTekma.doma ? 'doma' : 'v gosteh'}, ${esc(s.naslednjaTekma.datum)}` : 'ni naslednje tekme'),
	].join('');
	el('ekipaZadnje').innerHTML = s.zadnjeTekme.length
		? s.zadnjeTekme.map(t => `<li>${forma([t.izid])}<span>${t.doma ? 'vs' : '@'} ${esc(t.nasprotnik)}</span>` +
			`<b>${esc(t.rezultat)}</b><small>${esc(t.datum)}</small></li>`).join('')
		: '<li class="prazno">Ekipa še ni odigrala tekme.</li>';
	el('ekipaDomaGosti').innerHTML = [['Doma', s.doma], ['V gosteh', s.gosti], ['Skupaj', s.skupaj]].map(([kje, d]) =>
		`<tr><td></td><td>${kje}</td><td>${d.odigrane}</td><td>${d.zmage}</td><td>${d.remiji}</td><td>${d.porazi}</td>` +
		`<td>${d.dani}:${d.prejeti}</td><td>${d.odstotekZmag}</td></tr>`).join('');
}

// ---------- pomocniki ----------

const forma = izidi => izidi.length
	? `<span class="forma">${izidi.map(i => `<span class="izid ${esc(i)}" title="${{ Z: 'zmaga', R: 'remi', P: 'poraz' }[i]}">${esc(i)}</span>`).join('')}</span>`
	: '<span class="prazno">–</span>';
const stevilka = (vrednost, opis) => `<div class="stevilka"><b>${vrednost}</b><span>${opis}</span></div>`;
const predznak = n => (n > 0 ? '+' : '') + n;
const kb = b => b >= 1024 ? `${(b / 1024).toFixed(1)} kB` : `${b} B`;
const cas = iso => new Date(iso).toLocaleTimeString('sl-SI');
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
