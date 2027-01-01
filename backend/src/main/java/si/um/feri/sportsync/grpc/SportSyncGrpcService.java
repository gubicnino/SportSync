package si.um.feri.sportsync.grpc;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

import io.grpc.Status;
import io.grpc.stub.ServerCallStreamObserver;
import io.grpc.stub.StreamObserver;
import si.um.feri.sportsync.grpc.proto.Dogodek;
import si.um.feri.sportsync.grpc.proto.DogodekZahtevek;
import si.um.feri.sportsync.grpc.proto.DogodkiOdgovor;
import si.um.feri.sportsync.grpc.proto.DogodkiZahtevek;
import si.um.feri.sportsync.grpc.proto.Ekipa;
import si.um.feri.sportsync.grpc.proto.EkipeOdgovor;
import si.um.feri.sportsync.grpc.proto.EkipeZahtevek;
import si.um.feri.sportsync.grpc.proto.PretokZahtevek;
import si.um.feri.sportsync.grpc.proto.Sport;
import si.um.feri.sportsync.grpc.proto.SportSyncStoritevGrpc;
import si.um.feri.sportsync.grpc.proto.Spremljano;
import si.um.feri.sportsync.sport.DogodkiService;
import si.um.feri.sportsync.xmljson.povezava.PovezanDogodek;
import si.um.feri.sportsync.xmljson.povezava.PovezaniPodatki;

/**
 * Streznisi del storitve {@code SportSyncStoritev} iz {@code sportsync.proto}. Podatki so dogodki
 * in ekipe iz nalog 1–2 ({@code data/*.xml}) ali, v profilu {@code web}, iz baze. Vir se vprasa ob
 * vsakem klicu, zato odjemalec vedno dobi trenutno stanje.
 */
public class SportSyncGrpcService extends SportSyncStoritevGrpc.SportSyncStoritevImplBase {

	static final int PRIVZETI_ZAMIK_MS = 600;
	private static final int NAJVECJI_ZAMIK_MS = 5000;

	private final Supplier<PovezaniPodatki> vir;

	public SportSyncGrpcService(PovezaniPodatki podatki) {
		this(() -> podatki);
	}

	public SportSyncGrpcService(Supplier<PovezaniPodatki> vir) {
		this.vir = vir;
	}

	private List<PovezanDogodek> dogodki() {
		return vir.get().dogodki().stream()
				.sorted(Comparator.comparing(PovezanDogodek::datum, Comparator.nullsLast(Comparator.naturalOrder()))
						.thenComparing(PovezanDogodek::ura, Comparator.nullsLast(Comparator.naturalOrder())))
				.toList();
	}

	@Override
	public void seznamEkip(EkipeZahtevek zahtevek, StreamObserver<EkipeOdgovor> odgovor) {
		if (!veljavenSport(zahtevek.getSport(), odgovor)) {
			return;
		}
		EkipeOdgovor.Builder rezultat = EkipeOdgovor.newBuilder();
		vir.get().ekipe().values().stream()
				.filter(e -> ustrezaSportu(zahtevek.getSport(), e.sport()))
				.map(ProtoMapper::ekipa)
				.forEach(rezultat::addEkipe);
		odgovor.onNext(rezultat.build());
		odgovor.onCompleted();
	}

	@Override
	public void isciDogodke(DogodkiZahtevek zahtevek, StreamObserver<DogodkiOdgovor> odgovor) {
		if (!veljavenSport(zahtevek.getSport(), odgovor)) {
			return;
		}
		List<Dogodek> najdeni = filtriraj(zahtevek);
		odgovor.onNext(DogodkiOdgovor.newBuilder().addAllDogodki(najdeni).setSkupaj(najdeni.size()).build());
		odgovor.onCompleted();
	}

	@Override
	public void podrobnostiDogodka(DogodekZahtevek zahtevek, StreamObserver<Dogodek> odgovor) {
		dogodki().stream()
				.filter(d -> d.id().equals(zahtevek.getId()))
				.findFirst()
				.map(ProtoMapper::dogodek)
				.ifPresentOrElse(d -> {
					odgovor.onNext(d);
					odgovor.onCompleted();
				}, () -> odgovor.onError(Status.NOT_FOUND
						.withDescription("Dogodek '" + zahtevek.getId() + "' ne obstaja.")
						.asRuntimeException()));
	}

	/** Server-side streaming: vsak dogodek je svoje sporocilo, med njimi je kratek premor. */
	@Override
	public void pretokDogodkov(PretokZahtevek zahtevek, StreamObserver<Dogodek> odgovor) {
		if (!veljavenSport(zahtevek.getSport(), odgovor)) {
			return;
		}
		int zamik = zahtevek.getZamikMs() <= 0 ? PRIVZETI_ZAMIK_MS : Math.min(zahtevek.getZamikMs(), NAJVECJI_ZAMIK_MS);
		ServerCallStreamObserver<Dogodek> tok = (ServerCallStreamObserver<Dogodek>) odgovor;
		DogodkiZahtevek.Builder filter = DogodkiZahtevek.newBuilder()
				.setSport(zahtevek.getSport()).setEkipaId(zahtevek.getEkipaId())
				.setOdDatuma(zahtevek.getOdDatuma()).setDoDatuma(zahtevek.getDoDatuma())
				.setStatus(zahtevek.getStatus()).setIskanje(zahtevek.getIskanje());
		if (zahtevek.hasSpremljano()) {
			filter.setSpremljano(zahtevek.getSpremljano());
		}
		try {
			for (Dogodek dogodek : filtriraj(filter.build())) {
				if (tok.isCancelled()) {
					return; // odjemalec je prekinil
				}
				tok.onNext(dogodek);
				Thread.sleep(zamik);
			}
			tok.onCompleted();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			tok.onError(Status.CANCELLED.withDescription("Tok prekinjen.").asRuntimeException());
		}
	}

	private List<Dogodek> filtriraj(DogodkiZahtevek z) {
		Predicate<PovezanDogodek> pogoj = d -> ustrezaSportu(z.getSport(), d.sport());
		if (!z.getEkipaId().isBlank()) {
			pogoj = pogoj.and(d -> d.nastopaEkipa(z.getEkipaId()));
		}
		// datumi so v obliki YYYY-MM-DD, zato jih lahko primerjamo kot besedilo
		if (!z.getOdDatuma().isBlank()) {
			pogoj = pogoj.and(d -> d.datum() != null && d.datum().toString().compareTo(z.getOdDatuma()) >= 0);
		}
		if (!z.getDoDatuma().isBlank()) {
			pogoj = pogoj.and(d -> d.datum() != null && d.datum().toString().compareTo(z.getDoDatuma()) <= 0);
		}
		if (!z.getStatus().isBlank()) {
			pogoj = pogoj.and(d -> d.status() != null && d.status().name().equals(z.getStatus()));
		}
		if (!z.getIskanje().isBlank()) {
			String iskano = z.getIskanje().strip().toLowerCase(Locale.ROOT);
			pogoj = pogoj.and(d -> (d.naslov() + " " + d.tekmovanje() + " " + d.prizorisce())
					.toLowerCase(Locale.ROOT).contains(iskano));
		}
		Spremljano s = z.getSpremljano();
		if (!z.hasSpremljano()) {
			pogoj = pogoj.and(d -> !DogodkiService.jeRocni(d.id())); // brez uporabnika ni zasebnih dogodkov
		} else {
			Set<String> ekipe = Set.copyOf(s.getEkipeList());
			String moji = DogodkiService.predpona(s.getUporabnikId());
			pogoj = pogoj.and(d -> DogodkiService.jeRocni(d.id()) ? d.id().startsWith(moji)
					: s.getCeliSportiList().contains(ProtoMapper.sport(d.sport()))
					|| d.domaci() != null && ekipe.contains(d.domaci().id())
					|| d.gostje() != null && ekipe.contains(d.gostje().id()));
		}
		return dogodki().stream().filter(pogoj).map(ProtoMapper::dogodek).toList();
	}

	private static boolean ustrezaSportu(Sport zahtevan, si.um.feri.sportsync.xmljson.model.Sport dejanski) {
		return zahtevan == Sport.SPORT_NEDOLOCEN || Objects.equals(ProtoMapper.sport(dejanski), zahtevan);
	}

	private static boolean veljavenSport(Sport sport, StreamObserver<?> odgovor) {
		if (sport == Sport.UNRECOGNIZED) {
			odgovor.onError(Status.INVALID_ARGUMENT.withDescription("Neznan sport.").asRuntimeException());
			return false;
		}
		return true;
	}
}
