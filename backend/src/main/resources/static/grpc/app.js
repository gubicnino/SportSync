// Naloga 5: vsak gumb sproži gRPC klic prek REST mostu /api/grpc (brskalnik ne zna gRPC neposredno).
const API = '/api/grpc';
const el = id => document.getElementById(id);
let tok = null;

document.addEventListener('DOMContentLoaded', () => {
	el('sport').addEventListener('change', naloziEkipe);
	el('isci').addEventListener('click', isci);
	el('pretok').addEventListener('click', zacniPretok);
	el('ustavi').addEventListener('click', () => ustaviPretok('Pretok ustavljen.'));
	naloziEkipe();
});

async function pridobi(pot, parametri = {}) {
	const odgovor = await fetch(`${API}${pot}?${new URLSearchParams(parametri)}`);
	const telo = await odgovor.json();
	if (!odgovor.ok) throw new Error(telo.napaka || `HTTP ${odgovor.status}`);
	return telo;
}

const filtri = () => ({ sport: el('sport').value, ekipa: el('ekipa').value });

function napaka(sporocilo) { el('napaka').textContent = sporocilo || ''; }

/** RPC SeznamEkip */
async function naloziEkipe() {
	napaka();
	try {
		const ekipe = await pridobi('/ekipe', { sport: el('sport').value });
		el('ekipa').replaceChildren(new Option('Vse ekipe', ''), ...ekipe.map(e => new Option(e.ime, e.id)));
		el('ekipa').disabled = ekipe.length === 0;
	} catch (e) {
		napaka(e.message);
	}
}

/** RPC IsciDogodke – vsi dogodki naenkrat */
async function isci() {
	ustaviPretok();
	napaka();
	el('dogodki').replaceChildren();
	try {
		const odgovor = await pridobi('/dogodki', filtri());
		odgovor.dogodki.forEach(dodajKartico);
		el('stanje').textContent =
			`IsciDogodke: ${odgovor.skupaj} dogodkov, ${odgovor.velikostProtobufB} B protobuf, gRPC klic ${(odgovor.trajanjeUs / 1000).toFixed(1)} ms`;
	} catch (e) {
		napaka(e.message);
	}
}

/** RPC PretokDogodkov – strežnik pošilja dogodke enega za drugim (SSE iz mostu) */
function zacniPretok() {
	ustaviPretok();
	napaka();
	el('dogodki').replaceChildren();
	el('stanje').textContent = 'PretokDogodkov: čakam na prvi dogodek …';
	el('pretok').disabled = true;
	el('ustavi').disabled = false;

	tok = new EventSource(`${API}/pretok?${new URLSearchParams(filtri())}`);
	let prejeti = 0;
	tok.addEventListener('dogodek', e => {
		dodajKartico(JSON.parse(e.data));
		el('stanje').textContent = `PretokDogodkov: prejetih ${++prejeti} …`;
	});
	tok.addEventListener('konec', e => ustaviPretok(`PretokDogodkov končan: ${JSON.parse(e.data).skupaj} dogodkov.`));
	tok.addEventListener('napaka', e => {
		napaka(JSON.parse(e.data).napaka);
		ustaviPretok();
	});
	tok.onerror = () => { if (tok) ustaviPretok('Povezava s tokom prekinjena.'); };
}

function ustaviPretok(sporocilo) {
	if (tok) {
		tok.close();
		tok = null;
	}
	el('pretok').disabled = false;
	el('ustavi').disabled = true;
	if (sporocilo) el('stanje').textContent = sporocilo;
}

function dodajKartico(d) {
	const gumb = document.createElement('button');
	gumb.type = 'button';
	gumb.className = 'dogodek';
	const naslov = document.createElement('strong');
	naslov.textContent = d.naslov;
	const kdaj = document.createElement('small');
	kdaj.textContent = `${d.datum} ${d.ura} UTC · ${d.tekmovanje}`;
	const rezultat = document.createElement('small');
	rezultat.textContent = `Rezultat: ${d.rezultat}`;
	const status = document.createElement('span');
	status.className = `oznaka ${d.status}`;
	status.textContent = d.status;
	gumb.append(naslov, kdaj, rezultat, status);
	gumb.addEventListener('click', () => podrobnosti(d.id, gumb));
	el('dogodki').append(gumb);
}

/** RPC PodrobnostiDogodka */
async function podrobnosti(id, gumb) {
	napaka();
	document.querySelectorAll('.dogodek.izbran').forEach(g => g.classList.remove('izbran'));
	gumb.classList.add('izbran');
	try {
		const d = await pridobi(`/dogodki/${encodeURIComponent(id)}`);
		const vrstice = [
			['ID', d.id], ['Šport', d.sport], ['Tip', d.tip], ['Tekmovanje', d.tekmovanje],
			['Naslov', d.naslov], ['Datum in ura', `${d.datum} ${d.ura} UTC`], ['Prizorišče', d.prizorisce],
			['Status', d.status], ['Rezultat', d.rezultat],
		];
		if (d.domaci) vrstice.push(['Domači', `${d.domaci.ime} (${d.domaci.mesto})`]);
		if (d.gostje) vrstice.push(['Gostje', `${d.gostje.ime} (${d.gostje.mesto})`]);
		el('podrobnosti').replaceChildren(...vrstice.filter(([, v]) => v).flatMap(([k, v]) => {
			const dt = document.createElement('dt');
			dt.textContent = k;
			const dd = document.createElement('dd');
			dd.textContent = v;
			return [dt, dd];
		}));
		el('podrobnostiKartica').hidden = false;
	} catch (e) {
		napaka(e.message);
	}
}
